package mine.fyevul;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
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

/** Огромная доменная печь: постройка из блоков и пульт с меню впереди. */
final class Furnace {
    static final int TIME = 80; // тиков на один слиток
    static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    static final BooleanProperty LIT = Properties.LIT;

    /** u — вбок, h — высота над землёй, v — вглубь от пульта. */
    record Cell(int u, int h, int v) {
        BlockPos at(BlockPos ground, Direction forward) {
            Direction side = forward.rotateYCounterclockwise();
            return ground.offset(side, u).offset(forward, v).up(h);
        }
    }

    private static void disc(Map<Cell, Block> plan, int cu, int cv, double r, int h0, int h1, Block block) {
        int n = (int) Math.ceil(r);
        for (int u = -n; u <= n; u++) {
            for (int v = -n; v <= n; v++) {
                if (Math.hypot(u, v) <= r) {
                    for (int h = h0; h <= h1; h++) plan.put(new Cell(cu + u, h, cv + v), block);
                }
            }
        }
    }

    static Map<Cell, Block> plan() {
        Map<Cell, Block> p = new LinkedHashMap<>();
        for (int u = -7; u <= 7; u++) {
            for (int v = 0; v <= 13; v++) p.put(new Cell(u, 0, v), Blocks.POLISHED_DEEPSLATE);
        }
        disc(p, 0, 6, 4.4, 1, 6, Blocks.BRICKS);
        disc(p, 0, 6, 4.4, 7, 7, Blocks.IRON_BLOCK);
        disc(p, 0, 6, 3.4, 8, 15, Blocks.GRAY_CONCRETE);
        disc(p, 0, 6, 3.8, 11, 11, Blocks.IRON_BLOCK);
        disc(p, 0, 6, 4.4, 16, 16, Blocks.POLISHED_ANDESITE); // колошниковая площадка
        disc(p, 0, 6, 2.4, 17, 20, Blocks.LIGHT_GRAY_CONCRETE);
        disc(p, 0, 6, 1.5, 21, 21, Blocks.IRON_BLOCK);
        for (int u : new int[] {-5, 5}) { // воздухонагреватели
            disc(p, u, 11, 1.5, 1, 13, Blocks.LIGHT_GRAY_CONCRETE);
            disc(p, u, 11, 1.5, 5, 5, Blocks.IRON_BLOCK);
            disc(p, u, 11, 1.5, 10, 10, Blocks.IRON_BLOCK);
            disc(p, u, 11, 1, 14, 14, Blocks.IRON_BLOCK);
            for (int i = 2; i < 5; i++) p.put(new Cell(u < 0 ? -i : i, 9, 9), Blocks.CUT_COPPER);
        }
        for (int h = 1; h <= 24; h++) { // труба с дымом
            disc(p, 6, 3, 1, h, h, (h / 3) % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
        }
        p.put(new Cell(6, 25, 3), Blocks.HAY_BLOCK);
        p.put(new Cell(6, 26, 3), Blocks.CAMPFIRE);
        for (int i = 0; i <= 15; i++) { // наклонный подъёмник сырья
            int u = -7 + i / 3, h = 1 + i;
            p.put(new Cell(u, h, 4), Blocks.POLISHED_BLACKSTONE);
            p.put(new Cell(u, h, 5), Blocks.POLISHED_BLACKSTONE);
        }
        for (int u = -2; u <= 2; u++) { // горн: арка и жар
            for (int h = 1; h <= 4; h++) {
                p.put(new Cell(u, h, 1), Math.abs(u) == 2 || h == 4 ? Blocks.POLISHED_BLACKSTONE_BRICKS
                    : Blocks.MAGMA_BLOCK);
            }
        }
        p.put(new Cell(-1, 1, 0), Blocks.POLISHED_BLACKSTONE);
        p.put(new Cell(1, 1, 0), Blocks.POLISHED_BLACKSTONE);
        p.put(new Cell(0, 1, 0), Mine.FURNACE);
        return p;
    }

    /** false — мешают блоки. */
    static boolean build(World world, BlockPos ground, Direction forward) {
        Map<Cell, Block> plan = plan();
        for (Cell cell : plan.keySet()) {
            BlockPos at = cell.at(ground, forward);
            if (cell.h > 0 ? !world.getBlockState(at).isReplaceable() : world.getBlockEntity(at) != null) return false;
        }
        plan.forEach((cell, block) -> {
            BlockState state = block.getDefaultState();
            if (block == Mine.FURNACE) state = state.with(FACING, forward.getOpposite());
            world.setBlockState(cell.at(ground, forward), state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        });
        return true;
    }

    static final class Core extends Block implements BlockEntityProvider {
        Core(Settings settings) {
            super(settings);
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
                plan().forEach((cell, block) -> {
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
            if (!state.get(LIT)) return;
            Direction front = state.get(FACING);
            for (int i = 0; i < 6; i++) {
                world.addParticle(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE,
                    pos.getX() + 0.5 + front.getOffsetX() * 0.6 + (random.nextDouble() - 0.5),
                    pos.getY() + 0.3 + random.nextDouble(),
                    pos.getZ() + 0.5 + front.getOffsetZ() * 0.6 + (random.nextDouble() - 0.5), 0, 0.02, 0);
            }
        }
    }

    static ItemStack result(ItemStack ore) {
        if (ore.isOf(Items.RAW_IRON) || ore.isOf(Items.IRON_INGOT)) return new ItemStack(Mine.STEEL);
        if (ore.isOf(Mine.RAW_BAUXITE)) return new ItemStack(Mine.ALUMINIUM);
        return ItemStack.EMPTY;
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

        Entity(BlockPos pos, BlockState state) { super(Mine.FURNACE_ENTITY, pos, state); }

        void tick() {
            ItemStack out = result(items.getStack(0)), have = items.getStack(2);
            boolean work = !out.isEmpty() && isFuel(items.getStack(1))
                && (have.isEmpty() || have.isOf(out.getItem()) && have.getCount() < have.getMaxCount());
            progress = work ? progress + 1 : 0;
            if (progress >= TIME) {
                progress = 0;
                items.getStack(0).decrement(1);
                items.getStack(1).decrement(1);
                if (have.isEmpty()) items.setStack(2, out);
                else have.increment(1);
                markDirty();
            }
            BlockState state = getCachedState();
            if (state.get(LIT) != work) world.setBlockState(pos, state.with(LIT, work));
        }

        @Override public Text getDisplayName() { return Text.literal("Доменная печь"); }

        @Override public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
            return new Menu(syncId, inventory, items, new PropertyDelegate() {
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

        Menu(int syncId, PlayerInventory inventory) {
            this(syncId, inventory, new SimpleInventory(3), new ArrayPropertyDelegate(1), null);
        }

        Menu(int syncId, PlayerInventory inventory, Inventory items, PropertyDelegate data, BlockPos pos) {
            super(Mine.FURNACE_MENU, syncId);
            this.items = items;
            this.data = data;
            this.pos = pos;
            addSlot(new Slot(items, 0, 44, 22) {
                @Override public boolean canInsert(ItemStack stack) { return !result(stack).isEmpty(); }
            });
            addSlot(new Slot(items, 1, 44, 52) {
                @Override public boolean canInsert(ItemStack stack) { return isFuel(stack); }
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
            } else if (!result(stack).isEmpty()) {
                if (!insertItem(stack, 0, 1, false)) return ItemStack.EMPTY;
            } else if (!isFuel(stack) || !insertItem(stack, 1, 2, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setStack(ItemStack.EMPTY);
            else slot.markDirty();
            return before;
        }

        @Override public boolean canUse(PlayerEntity player) {
            return pos == null || player.getWorld().getBlockState(pos).isOf(Mine.FURNACE)
                && player.squaredDistanceTo(pos.toCenterPos()) < 64;
        }
    }

    static final class FurnaceItem extends net.minecraft.item.Item {
        FurnaceItem(Settings settings) { super(settings); }

        @Override public ActionResult useOnBlock(ItemUsageContext context) {
            PlayerEntity player = context.getPlayer();
            if (player == null || context.getWorld().isClient) return ActionResult.SUCCESS;
            if (!player.isCreative()) {
                player.sendMessage(Text.literal("Печь ставится только в творческом режиме"), false);
            } else if (!build(context.getWorld(), context.getBlockPos(), context.getHorizontalPlayerFacing())) {
                player.sendMessage(Text.literal("Здесь мешают блоки: нужно свободное место 15×14 и 27 в высоту"), false);
            }
            return ActionResult.SUCCESS;
        }
    }
}
