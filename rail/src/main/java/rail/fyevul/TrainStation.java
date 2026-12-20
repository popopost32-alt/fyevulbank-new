package rail.fyevul;

import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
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
import net.minecraft.world.World;

/** Цеха: постройка из блоков и пульт с меню впереди (как печи в ФьевулШахтах). */
final class TrainStation {
    private TrainStation() {}

    static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    static final BooleanProperty LIT = Properties.LIT;

    /** Кнопки меню: 0–99 выбор рецепта или модели, 200 завершить сборку. */
    static final int FINISH = 200;

    enum Kind {
        BOGIE("bogie_shop", "Тележечный цех"),
        BODY("train_body_shop", "Вагонный цех"),
        POWER("power_shop", "Силовой цех"),
        ASSEMBLY("train_assembly", "Сборочный цех поездов");

        final String id, title;

        Kind(String id, String title) {
            this.id = id;
            this.title = title;
        }

        boolean assembly() { return this == ASSEMBLY; }

        int slots() { return assembly() ? 4 : this == POWER ? 5 : 3; }

        /** Номер слота готовой вещи. */
        int out() { return slots() - 1; }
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
            case BOGIE -> TrainPlans.bogie();
            case BODY -> TrainPlans.body();
            case POWER -> TrainPlans.power();
            case ASSEMBLY -> TrainPlans.assembly();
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
            if (cell.h() > 0 ? !world.getBlockState(at).isReplaceable() : world.getBlockEntity(at) != null) return false;
        }
        plan.forEach((cell, block) -> {
            BlockState state = block.getDefaultState();
            if (block == panel) state = state.with(FACING, forward.getOpposite());
            if (block == Blocks.PISTON) state = state.with(Properties.FACING, Direction.DOWN);
            world.setBlockState(cell.at(ground, forward), state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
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

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) { return new Entity(pos, state); }

        @SuppressWarnings("unchecked")
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                BlockEntityType<T> type) {
            return world.isClient || type != Rail.STATION_ENTITY || kind.assembly()
                ? null : (w, p, s, e) -> ((Entity) e).tick();
        }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                BlockHitResult hit) {
            if (!world.isClient && world.getBlockEntity(pos) instanceof Entity entity) player.openHandledScreen(entity);
            return ActionResult.SUCCESS;
        }

        /** В креативе сломанный пульт убирает весь цех. */
        @Override public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
            if (!world.isClient && player.isCreative()) {
                Direction forward = state.get(FACING).getOpposite();
                BlockPos ground = pos.down();
                plan(this).forEach((cell, block) -> {
                    BlockPos at = cell.at(ground, forward);
                    if (cell.h() > 0 && !at.equals(pos) && world.getBlockState(at).isOf(block)) {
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
    }


    static TrainModels.Model model(int index) {
        return TrainModels.MODELS.get(Math.max(0, Math.min(index, TrainModels.MODELS.size() - 1)));
    }

    /** Хватает ли в сборочном цехе деталей на выбранную модель. */
    static boolean ready(Inventory items, int modelIndex) {
        TrainModels.Model m = model(modelIndex);
        ItemStack bogies = items.getStack(0), body = items.getStack(1), power = items.getStack(2);
        if (!bogies.isOf(Rail.BOGIE) || bogies.getCount() < m.bogies()
            || TrainParts.data(bogies).getInt("kind") != m.bogieKind()) return false;
        if (!body.isOf(Rail.TRAIN_BODY) || !TrainParts.data(body).getString("model").equals(m.id())) return false;
        if (!m.loco()) return true;
        return power.isOf(Rail.POWER_UNIT) && TrainParts.data(power).getString("power").equals(m.power().name());
    }

    static final class Entity extends BlockEntity implements NamedScreenHandlerFactory {
        final SimpleInventory items = new SimpleInventory(5) {
            @Override public void markDirty() {
                super.markDirty();
                Entity.this.markDirty();
            }
        };
        static final int TANK = 2000;
        int progress, choice, fuel;

        Entity(BlockPos pos, BlockState state) { super(Rail.STATION_ENTITY, pos, state); }

        Kind kind() { return getCachedState().getBlock() instanceof Core core ? core.kind : Kind.BOGIE; }

        private TrainModels.Variant variant() {
            List<TrainModels.Variant> list = TrainModels.variants(kind());
            return list.get(Math.max(0, Math.min(choice, list.size() - 1)));
        }

        /** Что получится сейчас (пусто, если не хватает материалов). */
        ItemStack product() {
            Kind kind = kind();
            TrainModels.Variant v = variant();
            ItemStack sheets = items.getStack(0), second = items.getStack(1);
            if (!TrainParts.isSheet(sheets) || sheets.getCount() < v.sheets()) return ItemStack.EMPTY;
            if (v.second() != TrainModels.Second.NONE
                && (!TrainParts.matches(v.second(), second) || second.getCount() < v.count())) return ItemStack.EMPTY;
            if (kind == Kind.POWER) {
                ItemStack third = items.getStack(2);
                if (!TrainParts.matches(v.third(), third) || third.getCount() < v.thirdCount() || fuel < v.fuel()) {
                    return ItemStack.EMPTY;
                }
            }
            String material = TrainParts.material(sheets);
            return switch (kind) {
                case BOGIE -> TrainParts.bogie(Math.min(choice, 1), material);
                case BODY -> TrainParts.body(model(choice), material);
                case POWER -> TrainParts.power(TrainModels.Power.values()[Math.min(choice, 3)]);
                default -> ItemStack.EMPTY;
            };
        }

        /** Топливо из канистры в бак станка (для дизель-генераторов). */
        void refuel() {
            ItemStack can = items.getStack(3);
            if (can.isEmpty() || fuel >= TANK) return;
            for (String fluid : new String[] {"DIESEL", "FUEL"}) {
                int moved = TrainFuels.take(world, can, fluid, TANK - fuel);
                if (moved > 0) {
                    fuel += moved;
                    markDirty();
                    return;
                }
            }
        }

        void tick() {
            Kind kind = kind();
            if (kind == Kind.POWER) refuel();
            ItemStack made = product(), have = items.getStack(kind.out());
            boolean work = !made.isEmpty() && (have.isEmpty() || ItemStack.areItemsAndComponentsEqual(have, made)
                && have.getCount() < have.getMaxCount());
            progress = work ? progress + 1 : 0;
            if (work && progress >= variant().time()) {
                progress = 0;
                TrainModels.Variant v = variant();
                items.getStack(0).decrement(v.sheets());
                items.getStack(1).decrement(v.count());
                if (kind == Kind.POWER) {
                    items.getStack(2).decrement(v.thirdCount());
                    fuel -= v.fuel();
                }
                if (have.isEmpty()) items.setStack(kind.out(), made);
                else have.increment(1);
                markDirty();
            }
            BlockState state = getCachedState();
            if (state.get(LIT) != work) world.setBlockState(pos, state.with(LIT, work));
        }

        /** Сборка завершена в мини-игре: забрать детали и выдать поезд. */
        boolean finish(PlayerEntity player) {
            if (!kind().assembly() || !ready(items, choice)) return false;
            TrainModels.Model m = model(choice);
            ItemStack train = TrainParts.train(m, TrainParts.data(items.getStack(1)).getString("mat"), UUID.randomUUID());
            items.getStack(0).decrement(m.bogies());
            items.setStack(1, ItemStack.EMPTY);
            if (m.loco()) items.setStack(2, ItemStack.EMPTY);
            if (items.getStack(3).isEmpty()) {
                items.setStack(3, train);
            } else {
                player.getInventory().insertStack(train);
                if (!train.isEmpty()) player.dropItem(train, false);
            }
            markDirty();
            return true;
        }

        @Override public Text getDisplayName() { return Text.literal(kind().title); }

        @Override public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
            return new Menu(syncId, inventory, kind(), items, new PropertyDelegate() {
                @Override public int get(int index) { return index == 0 ? progress : index == 1 ? choice : fuel; }
                @Override public void set(int index, int value) {}
                @Override public int size() { return 3; }
            }, this);
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.writeNbt(nbt, registries);
            Inventories.writeNbt(nbt, items.getHeldStacks(), registries);
            nbt.putInt("choice", choice);
            nbt.putInt("fuel", fuel);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.readNbt(nbt, registries);
            Inventories.readNbt(nbt, items.getHeldStacks(), registries);
            choice = nbt.getInt("choice");
            fuel = nbt.getInt("fuel");
        }
    }

    /**
     * Слоты: у тележечного и вагонного 0 листы, 1 прутки или ковры, 2 готовое;
     * у силового 0 листы, 1 прутки, 2 уголь или медь, 3 канистра, 4 готовое;
     * у сборки 0 тележки, 1 кузов, 2 силовой агрегат, 3 поезд.
     */
    static final class Menu extends ScreenHandler {
        final Inventory items;
        final PropertyDelegate data;
        final Kind kind;
        private final Entity entity;
        /** Только на клиенте: открыта мини-игра, слоты спрятаны. */
        boolean hidden;

        Menu(int syncId, PlayerInventory inventory, Kind kind) {
            this(syncId, inventory, kind, new SimpleInventory(5), new ArrayPropertyDelegate(3), null);
        }

        Menu(int syncId, PlayerInventory inventory, Kind kind, Inventory items, PropertyDelegate data, Entity entity) {
            super(Rail.MENUS.get(kind), syncId);
            this.kind = kind;
            this.items = items;
            this.data = data;
            this.entity = entity;
            if (kind.assembly()) {
                addSlot(new Part(items, 0, 8, 100, stack -> stack.isOf(Rail.BOGIE)));
                addSlot(new Part(items, 1, 34, 100, stack -> stack.isOf(Rail.TRAIN_BODY)));
                addSlot(new Part(items, 2, 60, 100, stack -> stack.isOf(Rail.POWER_UNIT)));
                addSlot(new Part(items, 3, 152, 100, stack -> false));
            } else if (kind == Kind.POWER) {
                addSlot(new Part(items, 0, 8, 100, TrainParts::isSheet));
                addSlot(new Part(items, 1, 32, 100, TrainParts::isRod));
                addSlot(new Part(items, 2, 56, 100, stack -> TrainParts.isCoal(stack) || TrainParts.isCopper(stack)));
                addSlot(new Part(items, 3, 80, 100, TrainParts::isCanister));
                addSlot(new Part(items, 4, 152, 100, stack -> false));
            } else {
                addSlot(new Part(items, 0, 18, 100, TrainParts::isSheet));
                addSlot(new Part(items, 1, 60, 100, stack -> TrainParts.isRod(stack) || TrainParts.isCarpet(stack)));
                addSlot(new Part(items, 2, 142, 100, stack -> false));
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Part(inventory, col + row * 9 + 9, 8 + col * 18, 130 + row * 18, stack -> true));
                }
            }
            for (int col = 0; col < 9; col++) addSlot(new Part(inventory, col, 8 + col * 18, 188, stack -> true));
            addProperties(data);
        }

        private final class Part extends Slot {
            private final java.util.function.Predicate<ItemStack> fits;

            Part(Inventory inventory, int index, int x, int y, java.util.function.Predicate<ItemStack> fits) {
                super(inventory, index, x, y);
                this.fits = fits;
            }

            @Override public boolean canInsert(ItemStack stack) { return fits.test(stack); }

            @Override public boolean isEnabled() { return !hidden; }
        }

        /** В какой слот цеха идёт предмет, или -1. */
        private int target(ItemStack stack) {
            if (kind.assembly()) {
                return stack.isOf(Rail.BOGIE) ? 0 : stack.isOf(Rail.TRAIN_BODY) ? 1 : stack.isOf(Rail.POWER_UNIT) ? 2 : -1;
            }
            if (TrainParts.isSheet(stack)) return 0;
            if (kind == Kind.POWER) {
                return TrainParts.isRod(stack) ? 1 : TrainParts.isCoal(stack) || TrainParts.isCopper(stack) ? 2
                    : TrainParts.isCanister(stack) ? 3 : -1;
            }
            return TrainParts.isRod(stack) || TrainParts.isCarpet(stack) ? 1 : -1;
        }

        @Override public ItemStack quickMove(PlayerEntity player, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasStack()) return ItemStack.EMPTY;
            ItemStack stack = slot.getStack(), before = stack.copy();
            if (index < kind.slots()) {
                if (!insertItem(stack, kind.slots(), slots.size(), true)) return ItemStack.EMPTY;
            } else {
                int to = target(stack);
                if (to < 0 || !insertItem(stack, to, to + 1, false)) return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setStack(ItemStack.EMPTY);
            else slot.markDirty();
            return before;
        }

        @Override public boolean onButtonClick(PlayerEntity player, int button) {
            if (entity == null || !canUse(player)) return false;
            if (button < FINISH) {
                if (button < TrainModels.variants(kind).size() && entity.choice != button) {
                    entity.choice = button;
                    entity.progress = 0;
                    entity.markDirty();
                }
            } else if (button == FINISH) {
                entity.finish(player);
            }
            return true;
        }

        @Override public boolean canUse(PlayerEntity player) {
            return entity == null || !entity.isRemoved() && player.squaredDistanceTo(entity.getPos().toCenterPos()) < 64;
        }
    }

    static final class BuildItem extends Item {
        private final Core panel;

        BuildItem(Core panel, Settings settings) {
            super(settings);
            this.panel = panel;
        }

        @Override public ActionResult useOnBlock(ItemUsageContext context) {
            PlayerEntity player = context.getPlayer();
            if (player == null || context.getWorld().isClient) return ActionResult.SUCCESS;
            if (!player.isCreative()) {
                player.sendMessage(Text.literal("Это ставится только в творческом режиме"), false);
            } else if (!build(context.getWorld(), context.getBlockPos(), context.getHorizontalPlayerFacing(), panel)) {
                player.sendMessage(Text.literal("Здесь мешают блоки: освободи площадку под цех"), false);
            }
            return ActionResult.SUCCESS;
        }
    }
}
