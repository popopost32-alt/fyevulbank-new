package mine.fyevul;

import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.PaneBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.WallBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/** Огромные печи (доменная и алюминиевая): постройка из блоков и пульт с меню впереди. */
final class Furnace {
    static final int TIME = 80; // тиков на один слиток
    static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    static final BooleanProperty LIT = Properties.LIT;

    /** fuel — нужен ли уголь. */
    enum Kind {
        BLAST("furnace", "Доменная печь", "Руда", "Слиток", true),
        ALU("alu_furnace", "Алюминиевая печь", "Боксит", "Слиток", true),
        SHEET("sheet_mill", "Листопрокатный стан", "Слиток", "Лист", false),
        ROD("rod_mill", "Прутковый стан", "Слиток", "Прутки", false);

        final String id, title, in, out;
        final boolean fuel;

        Kind(String id, String title, String in, String out, boolean fuel) {
            this.id = id;
            this.title = title;
            this.in = in;
            this.out = out;
            this.fuel = fuel;
        }
    }

    /** u — вбок, h — высота над землёй, v — вглубь от пульта. */
    record Cell(int u, int h, int v) {
        BlockPos at(BlockPos ground, Direction forward) {
            Direction side = forward.rotateYCounterclockwise();
            return ground.offset(side, u).offset(forward, v).up(h);
        }
    }

    static Map<Cell, Block> plan(Core panel) {
        Map<Cell, Block> p = switch (panel.kind) {
            case BLAST -> Plans.blast();
            case ALU -> Plans.potroom();
            case SHEET -> Plans.sheetMill();
            case ROD -> Plans.rodMill();
        };
        p.put(new Cell(-1, 1, 0), Blocks.POLISHED_BLACKSTONE);
        p.put(new Cell(1, 1, 0), Blocks.POLISHED_BLACKSTONE);
        p.put(new Cell(0, 1, 0), panel);
        return p;
    }

    /** false — мешают блоки. */
    static boolean build(World world, BlockPos ground, Direction forward, Core panel) {
        Map<Cell, Block> plan = plan(panel);
        for (Cell cell : plan.keySet()) {
            BlockPos at = cell.at(ground, forward);
            if (cell.h > 0 ? !world.getBlockState(at).isReplaceable() : world.getBlockEntity(at) != null) return false;
        }
        plan.forEach((cell, block) -> {
            BlockState state = block.getDefaultState();
            if (block == panel) state = state.with(FACING, forward.getOpposite());
            if (block instanceof SlabBlock && block != Blocks.SMOOTH_STONE_SLAB) state = state.with(SlabBlock.TYPE, SlabType.TOP);
            if (block == Blocks.CAMPFIRE) state = state.with(CampfireBlock.SIGNAL_FIRE, true);
            if (block == Blocks.POLISHED_BASALT) state = state.with(Properties.AXIS, forward.getAxis()); // валки
            if (block == Blocks.END_ROD) state = state.with(Properties.FACING, forward.rotateYCounterclockwise());
            world.setBlockState(cell.at(ground, forward), state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        });
        plan.forEach((cell, block) -> { // решётки и стенки соединяются с соседями
            if (block instanceof PaneBlock || block instanceof WallBlock) {
                BlockPos at = cell.at(ground, forward);
                BlockState joined = Block.postProcessState(world.getBlockState(at), world, at);
                if (!joined.isAir()) world.setBlockState(at, joined, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            }
        });
        return true;
    }

    static final class Core extends Block implements BlockEntityProvider {
        final Kind kind;

        Core(Kind kind, Settings settings) {
            super(settings);
            this.kind = kind;
            setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(LIT, false));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(FACING, LIT);
        }

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            return new Entity(pos, state);
        }

        @SuppressWarnings("unchecked")
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                BlockEntityType<T> type) {
            return world.isClient || type != Mine.FURNACE_ENTITY ? null : (w, p, s, e) -> ((Entity) e).tick();
        }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                BlockHitResult hit) {
            if (!world.isClient && world.getBlockEntity(pos) instanceof Entity entity) player.openHandledScreen(entity);
            return ActionResult.SUCCESS;
        }

        /** В креативе сломанный пульт убирает всю печь. */
        @Override public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
            if (!world.isClient && player.isCreative()) {
                Direction forward = state.get(FACING).getOpposite();
                BlockPos ground = pos.down();
                plan(this).forEach((cell, block) -> {
                    BlockPos at = cell.at(ground, forward);
                    if (cell.h > 0 && !at.equals(pos) && world.getBlockState(at).isOf(block)) {
                        world.setBlockState(at, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                    }
                });
            }
            return super.onBreak(world, pos, state, player);
        }

        @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState next,
                boolean moved) {
            if (!state.isOf(next.getBlock()) && world.getBlockEntity(pos) instanceof Entity entity) {
                ItemScatterer.spawn(world, pos, entity.items);
            }
            super.onStateReplaced(state, world, pos, next, moved);
        }

        @Override public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
            if (!state.get(LIT) || !kind.fuel) return;
            Direction front = state.get(FACING);
            for (int i = 0; i < 6; i++) {
                world.addParticle(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE,
                    pos.getX() + 0.5 + front.getOffsetX() * 0.6 + (random.nextDouble() - 0.5),
                    pos.getY() + 0.3 + random.nextDouble(),
                    pos.getZ() + 0.5 + front.getOffsetZ() * 0.6 + (random.nextDouble() - 0.5), 0, 0.02, 0);
            }
        }
    }

    static ItemStack result(Kind kind, ItemStack in) {
        boolean steel = in.isOf(Mine.STEEL), alu = in.isOf(Mine.ALUMINIUM);
        return switch (kind) {
            case BLAST -> in.isOf(Items.RAW_IRON) || in.isOf(Items.IRON_INGOT)
                ? new ItemStack(Mine.STEEL) : ItemStack.EMPTY;
            case ALU -> in.isOf(Mine.RAW_BAUXITE) ? new ItemStack(Mine.ALUMINIUM) : ItemStack.EMPTY;
            case SHEET -> steel ? new ItemStack(Mine.STEEL_SHEET)
                : alu ? new ItemStack(Mine.ALUMINIUM_SHEET) : ItemStack.EMPTY;
            case ROD -> steel ? new ItemStack(Mine.STEEL_ROD, 2)
                : alu ? new ItemStack(Mine.ALUMINIUM_ROD, 2) : ItemStack.EMPTY;
        };
    }

    static boolean isFuel(ItemStack stack) { return stack.isOf(Items.COAL) || stack.isOf(Items.CHARCOAL); }

    static final class Entity extends BlockEntity implements NamedScreenHandlerFactory {
        final SimpleInventory items = new SimpleInventory(3) {
            @Override public void markDirty() {
                super.markDirty();
                Entity.this.markDirty();
            }
        };
        int progress;

        private Kind kind() { return getCachedState().getBlock() instanceof Core core ? core.kind : Kind.BLAST; }

        Entity(BlockPos pos, BlockState state) { super(Mine.FURNACE_ENTITY, pos, state); }

        void tick() {
            Kind kind = kind();
            ItemStack out = result(kind, items.getStack(0)), have = items.getStack(2);
            boolean work = !out.isEmpty() && (!kind.fuel || isFuel(items.getStack(1)))
                && (have.isEmpty() || have.isOf(out.getItem()) && have.getCount() + out.getCount() <= have.getMaxCount());
            progress = work ? progress + 1 : 0;
            if (progress >= TIME) {
                progress = 0;
                items.getStack(0).decrement(1);
                if (kind.fuel) items.getStack(1).decrement(1);
                if (have.isEmpty()) items.setStack(2, out);
                else have.increment(out.getCount());
                markDirty();
            }
            BlockState state = getCachedState();
            if (state.get(LIT) != work) world.setBlockState(pos, state.with(LIT, work));
        }

        @Override public Text getDisplayName() { return Text.literal(kind().title); }

        @Override public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
            return new Menu(syncId, inventory, kind(), items, new PropertyDelegate() {
                @Override public int get(int index) { return progress; }
                @Override public void set(int index, int value) {}
                @Override public int size() { return 1; }
            }, pos);
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.writeNbt(nbt, registries);
            Inventories.writeNbt(nbt, items.getHeldStacks(), registries);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.readNbt(nbt, registries);
            Inventories.readNbt(nbt, items.getHeldStacks(), registries);
        }
    }

    /** Слоты: 0 руда, 1 уголь, 2 готовый слиток, дальше инвентарь игрока. */
    static final class Menu extends ScreenHandler {
        private final Inventory items;
        final PropertyDelegate data;
        private final BlockPos pos;
        final Kind kind;

        Menu(int syncId, PlayerInventory inventory, Kind kind) {
            this(syncId, inventory, kind, new SimpleInventory(3), new ArrayPropertyDelegate(1), null);
        }

        Menu(int syncId, PlayerInventory inventory, Kind kind, Inventory items, PropertyDelegate data, BlockPos pos) {
            super(Mine.MENUS.get(kind), syncId);
            this.kind = kind;
            this.items = items;
            this.data = data;
            this.pos = pos;
            addSlot(new Slot(items, 0, 44, kind.fuel ? 22 : 37) {
                @Override public boolean canInsert(ItemStack stack) { return !result(kind, stack).isEmpty(); }
            });
            addSlot(new Slot(items, 1, 44, 52) {
                @Override public boolean canInsert(ItemStack stack) { return kind.fuel && isFuel(stack); }
                @Override public boolean isEnabled() { return kind.fuel; }
            });
            addSlot(new Slot(items, 2, 116, 37) {
                @Override public boolean canInsert(ItemStack stack) { return false; }
            });
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, 142));
            addProperties(data);
        }

        @Override public ItemStack quickMove(PlayerEntity player, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasStack()) return ItemStack.EMPTY;
            ItemStack stack = slot.getStack(), before = stack.copy();
            if (index < 3) {
                if (!insertItem(stack, 3, slots.size(), true)) return ItemStack.EMPTY;
            } else if (!result(kind, stack).isEmpty()) {
                if (!insertItem(stack, 0, 1, false)) return ItemStack.EMPTY;
            } else if (!kind.fuel || !isFuel(stack) || !insertItem(stack, 1, 2, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setStack(ItemStack.EMPTY);
            else slot.markDirty();
            return before;
        }

        @Override public boolean canUse(PlayerEntity player) {
            return pos == null || player.getWorld().getBlockState(pos).getBlock() instanceof Core
                && player.squaredDistanceTo(pos.toCenterPos()) < 64;
        }
    }

    static final class FurnaceItem extends net.minecraft.item.Item {
        private final Core panel;

        FurnaceItem(Core panel, Settings settings) {
            super(settings);
            this.panel = panel;
        }

        @Override public ActionResult useOnBlock(ItemUsageContext context) {
            PlayerEntity player = context.getPlayer();
            if (player == null || context.getWorld().isClient) return ActionResult.SUCCESS;
            if (!player.isCreative()) {
                player.sendMessage(Text.literal("Это ставится только в творческом режиме"), false);
            } else if (!build(context.getWorld(), context.getBlockPos(), context.getHorizontalPlayerFacing(), panel)) {
                player.sendMessage(Text.literal("Здесь мешают блоки: освободи площадку под постройку"), false);
            }
            return ActionResult.SUCCESS;
        }
    }
}
