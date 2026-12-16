package cars.fyevul;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PaneBlock;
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
final class Station {
    static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    static final BooleanProperty LIT = Properties.LIT;

    /** Кнопки меню: 0–9 выбор рецепта или модели, 100–109 тип прицепа, 200 завершить сборку. */
    static final int TRAILER_BUTTON = 100, FINISH = 200;

    enum Kind {
        WHEEL("wheel_shop", "Колёсный цех"),
        BODY("body_shop", "Кузовной цех"),
        TRAILER("trailer_shop", "Прицепной цех"),
        ENGINE("engine_shop", "Моторный цех"),
        ASSEMBLY("assembly_hall", "Сборочный цех");

        final String id, title;

        Kind(String id, String title) {
            this.id = id;
            this.title = title;
        }

        boolean assembly() { return this == ASSEMBLY; }

        int slots() { return assembly() || this == ENGINE ? 5 : 3; }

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
            case WHEEL -> Plans.wheel();
            case BODY -> Plans.body();
            case TRAILER -> Plans.trailer();
            case ENGINE -> Plans.engine();
            case ASSEMBLY -> Plans.assembly();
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
        plan.forEach((cell, block) -> { // решётки соединяются с соседями
            if (block instanceof PaneBlock) {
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

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) { return new Entity(pos, state); }

        @SuppressWarnings("unchecked")
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                BlockEntityType<T> type) {
            return world.isClient || type != Cars.STATION_ENTITY || kind.assembly()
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

    /** Хватает ли в сборочном цехе деталей на выбранную модель. */
    static boolean ready(Inventory items, int modelIndex, int trailerIndex) {
        Models.Model model = Models.MODELS.get(Math.max(0, Math.min(modelIndex, Models.MODELS.size() - 1)));
        ItemStack wheels = items.getStack(0), body = items.getStack(1), trailer = items.getStack(2),
            engine = items.getStack(3);
        if (!wheels.isOf(Cars.WHEEL) || wheels.getCount() < model.wheels()
            || Parts.data(wheels).getInt("size") != model.size()) return false;
        if (!engine.isOf(Cars.ENGINE) || Parts.data(engine).getInt("kind") != model.engine()) return false;
        if (!body.isOf(Cars.BODY) || !Parts.data(body).getString("model").equals(model.id())) return false;
        if (!model.truck()) return true;
        Models.Trailer type = Models.TRAILERS.get(Math.max(0, Math.min(trailerIndex, Models.TRAILERS.size() - 1)));
        return trailer.isOf(Cars.TRAILER) && Parts.data(trailer).getString("type").equals(type.id());
    }

    static final class Entity extends BlockEntity implements NamedScreenHandlerFactory {
        final SimpleInventory items = new SimpleInventory(5) {
            @Override public void markDirty() {
                super.markDirty();
                Entity.this.markDirty();
            }
        };
        static final int TANK = 1000;
        int progress, choice, trailer, fuel;

        Entity(BlockPos pos, BlockState state) { super(Cars.STATION_ENTITY, pos, state); }

        Kind kind() { return getCachedState().getBlock() instanceof Core core ? core.kind : Kind.WHEEL; }

        private Models.Variant variant() {
            List<Models.Variant> list = Models.variants(kind());
            return list.get(Math.max(0, Math.min(choice, list.size() - 1)));
        }

        /** Что получится сейчас (пусто, если не хватает материалов). */
        ItemStack product() {
            Kind kind = kind();
            Models.Variant v = variant();
            ItemStack sheets = items.getStack(0), second = items.getStack(1);
            if (!Parts.isSheet(sheets) || sheets.getCount() < v.sheets()) return ItemStack.EMPTY;
            if (v.second() != Models.Second.NONE
                && (!Parts.matches(v.second(), second) || second.getCount() < v.count())) return ItemStack.EMPTY;
            if (kind == Kind.ENGINE) {
                ItemStack coal = items.getStack(2);
                if (!Parts.isCoal(coal) || coal.getCount() < v.coal() || fuel < v.fuel()) return ItemStack.EMPTY;
            }
            String material = Parts.material(sheets);
            return switch (kind) {
                case WHEEL -> Parts.wheel(Math.min(choice, 1), material);
                case BODY -> Parts.body(Models.MODELS.get(Math.min(choice, Models.MODELS.size() - 1)), material);
                case TRAILER -> Parts.trailer(Models.TRAILERS.get(Math.min(choice, Models.TRAILERS.size() - 1)), material);
                case ENGINE -> Parts.engine(Math.min(choice, 1));
                default -> ItemStack.EMPTY;
            };
        }

        /** Топливо из канистры в бак станка. */
        void refuel() {
            ItemStack can = items.getStack(3);
            if (can.isEmpty() || fuel >= TANK) return;
            for (String fluid : new String[] {"FUEL", "DIESEL"}) {
                int moved = Fuels.take(world, can, fluid, TANK - fuel);
                if (moved > 0) {
                    fuel += moved;
                    markDirty();
                    return;
                }
            }
        }

        void tick() {
            Kind kind = kind();
            if (kind == Kind.ENGINE) refuel();
            ItemStack made = product(), have = items.getStack(kind.out());
            boolean work = !made.isEmpty() && (have.isEmpty() || ItemStack.areItemsAndComponentsEqual(have, made)
                && have.getCount() < have.getMaxCount());
            progress = work ? progress + 1 : 0;
            if (work && progress >= variant().time()) {
                progress = 0;
                Models.Variant v = variant();
                items.getStack(0).decrement(v.sheets());
                items.getStack(1).decrement(v.count());
                if (kind == Kind.ENGINE) {
                    items.getStack(2).decrement(v.coal());
                    fuel -= v.fuel();
                }
                if (have.isEmpty()) items.setStack(kind.out(), made);
                else have.increment(1);
                markDirty();
            }
            BlockState state = getCachedState();
            if (state.get(LIT) != work) world.setBlockState(pos, state.with(LIT, work));
        }

        /** Сборка завершена в мини-игре: забрать детали, выдать машину и ключ к ней. */
        boolean finish(PlayerEntity player) {
            if (!kind().assembly() || !ready(items, choice, trailer)) return false;
            Models.Model model = Models.MODELS.get(Math.min(choice, Models.MODELS.size() - 1));
            Models.Trailer type = model.truck() ? Models.TRAILERS.get(Math.min(trailer, Models.TRAILERS.size() - 1)) : null;
            UUID id = UUID.randomUUID();
            ItemStack car = Parts.car(model, type, Parts.data(items.getStack(1)).getString("mat"), id, 0);
            ItemStack key = Parts.key(model, id);
            items.getStack(0).decrement(model.wheels());
            items.setStack(1, ItemStack.EMPTY);
            items.setStack(3, ItemStack.EMPTY);
            if (model.truck()) items.setStack(2, ItemStack.EMPTY);
            if (items.getStack(4).isEmpty()) {
                items.setStack(4, car);
            } else {
                player.getInventory().insertStack(car);
                if (!car.isEmpty()) player.dropItem(car, false);
            }
            player.getInventory().insertStack(key);
            if (!key.isEmpty()) player.dropItem(key, false);
            markDirty();
            return true;
        }

        @Override public Text getDisplayName() { return Text.literal(kind().title); }

        @Override public ScreenHandler createMenu(int syncId, PlayerInventory inventory, PlayerEntity player) {
            return new Menu(syncId, inventory, kind(), items, new PropertyDelegate() {
                @Override public int get(int index) { return index == 0 ? progress : index == 1 ? choice : index == 2 ? trailer : fuel; }
                @Override public void set(int index, int value) {}
                @Override public int size() { return 4; }
            }, this);
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.writeNbt(nbt, registries);
            Inventories.writeNbt(nbt, items.getHeldStacks(), registries);
            nbt.putInt("choice", choice);
            nbt.putInt("trailer", trailer);
            nbt.putInt("fuel", fuel);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.readNbt(nbt, registries);
            Inventories.readNbt(nbt, items.getHeldStacks(), registries);
            choice = nbt.getInt("choice");
            trailer = nbt.getInt("trailer");
            fuel = nbt.getInt("fuel");
        }
    }

    /** Слоты: у цехов 0 листы, 1 прутки, резина или ковры, 2 готовое; у моторного 2 уголь, 3 канистра, 4 готовое; у сборки 0 колёса, 1 кузов, 2 прицеп, 3 двигатель, 4 машина. */
    static final class Menu extends ScreenHandler {
        final Inventory items;
        final PropertyDelegate data;
        final Kind kind;
        private final Entity entity;
        /** Только на клиенте: открыта мини-игра, слоты спрятаны. */
        boolean hidden;

        Menu(int syncId, PlayerInventory inventory, Kind kind) {
            this(syncId, inventory, kind, new SimpleInventory(5), new ArrayPropertyDelegate(4), null);
        }

        Menu(int syncId, PlayerInventory inventory, Kind kind, Inventory items, PropertyDelegate data, Entity entity) {
            super(Cars.MENUS.get(kind), syncId);
            this.kind = kind;
            this.items = items;
            this.data = data;
            this.entity = entity;
            if (kind.assembly()) {
                addSlot(new Part(items, 0, 6, 100, stack -> stack.isOf(Cars.WHEEL)));
                addSlot(new Part(items, 1, 58, 100, stack -> stack.isOf(Cars.BODY)));
                addSlot(new Part(items, 2, 84, 100, stack -> stack.isOf(Cars.TRAILER)));
                addSlot(new Part(items, 3, 32, 100, stack -> stack.isOf(Cars.ENGINE)));
                addSlot(new Part(items, 4, 152, 100, stack -> false));
            } else if (kind == Kind.ENGINE) {
                addSlot(new Part(items, 0, 8, 100, Parts::isSheet));
                addSlot(new Part(items, 1, 32, 100, Parts::isRod));
                addSlot(new Part(items, 2, 56, 100, Parts::isCoal));
                addSlot(new Part(items, 3, 80, 100, stack -> stack.isOf(Parts.item("fyevuloil", "canister"))));
                addSlot(new Part(items, 4, 152, 100, stack -> false));
            } else {
                addSlot(new Part(items, 0, 18, 100, Parts::isSheet));
                addSlot(new Part(items, 1, 60, 100, kind == Kind.WHEEL ? Parts::isRubber
                    : kind == Kind.TRAILER ? stack -> Parts.isRod(stack) || Parts.isCarpet(stack) : stack -> false));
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
            private final int slotNo;

            Part(Inventory inventory, int index, int x, int y, java.util.function.Predicate<ItemStack> fits) {
                super(inventory, index, x, y);
                this.fits = fits;
                this.slotNo = index;
            }

            @Override public boolean canInsert(ItemStack stack) { return fits.test(stack); }

            @Override public boolean isEnabled() { return !hidden && !(kind == Kind.BODY && inventory == items && slotNo == 1); }
        }

        /** В какой слот цеха идёт предмет, или -1. */
        private int target(ItemStack stack) {
            if (kind.assembly()) {
                return stack.isOf(Cars.WHEEL) ? 0 : stack.isOf(Cars.BODY) ? 1 : stack.isOf(Cars.TRAILER) ? 2
                    : stack.isOf(Cars.ENGINE) ? 3 : -1;
            }
            if (Parts.isSheet(stack)) return 0;
            return switch (kind) {
                case WHEEL -> Parts.isRubber(stack) ? 1 : -1;
                case TRAILER -> Parts.isRod(stack) || Parts.isCarpet(stack) ? 1 : -1;
                case ENGINE -> Parts.isRod(stack) ? 1 : Parts.isCoal(stack) ? 2
                    : stack.isOf(Parts.item("fyevuloil", "canister")) ? 3 : -1;
                default -> -1;
            };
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
            if (button < TRAILER_BUTTON) {
                if (button < Models.variants(kind).size() && entity.choice != button) {
                    entity.choice = button;
                    entity.progress = 0;
                    entity.markDirty();
                }
            } else if (button < FINISH) {
                if (kind.assembly() && button - TRAILER_BUTTON < Models.TRAILERS.size()) {
                    entity.trailer = button - TRAILER_BUTTON;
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
