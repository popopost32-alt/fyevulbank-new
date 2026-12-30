package oil.fyevul;

import java.util.List;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Бочки с кранами, канистра, топливная колонка, шланг и пистолет колонки. */
final class Fuel {
    private Fuel() {}

    private static NbtCompound data(ItemStack stack) {
        NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
        return data == null ? new NbtCompound() : data.copyNbt();
    }

    private static void say(PlayerEntity player, String text) { player.sendMessage(Text.literal(text), true); }

    private static void gurgle(World world, BlockPos pos) {
        world.playSound(null, pos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1, 1.1f);
    }

    static final class Canister extends Item {
        static final int CAPACITY = 100;

        Canister(Settings settings) { super(settings); }

        static Fluid fluid(ItemStack stack) {
            NbtCompound data = data(stack);
            return data.getInt("liters") > 0 ? Fluid.valueOf(data.getString("fluid")) : Fluid.NONE;
        }

        static int liters(ItemStack stack) { return data(stack).getInt("liters"); }

        static void set(ItemStack stack, Fluid fluid, int liters) {
            NbtCompound data = new NbtCompound();
            data.putString("fluid", fluid.name());
            data.putInt("liters", liters);
            stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
            stack.set(DataComponentTypes.CUSTOM_MODEL_DATA,
                new CustomModelDataComponent(liters == 0 ? 0 : fluid == Fluid.DIESEL ? 1 : 2));
        }

        /** Сколько литров этой жидкости можно ещё налить. */
        static int room(ItemStack stack, Fluid fluid) {
            Fluid inside = fluid(stack);
            return inside == Fluid.NONE || inside == fluid ? CAPACITY - liters(stack) : 0;
        }

        /** Канистра в руках или в инвентаре, для которой выполняется условие. */
        static ItemStack find(PlayerEntity player, java.util.function.Predicate<ItemStack> fits) {
            if (player.getOffHandStack().getItem() instanceof Canister && fits.test(player.getOffHandStack())) {
                return player.getOffHandStack();
            }
            PlayerInventory inventory = player.getInventory();
            for (int i = 0; i < inventory.size(); i++) {
                ItemStack stack = inventory.getStack(i);
                if (stack.getItem() instanceof Canister && fits.test(stack)) return stack;
            }
            return ItemStack.EMPTY;
        }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip,
                TooltipType type) {
            Fluid fluid = fluid(stack);
            tooltip.add(Text.literal(fluid == Fluid.NONE ? "§7Пустая, 100 л"
                : "§7" + fluid.title + ": " + liters(stack) + " / " + CAPACITY + " л"));
        }

        @Override public boolean isItemBarVisible(ItemStack stack) { return liters(stack) > 0; }

        @Override public int getItemBarStep(ItemStack stack) { return Math.round(13f * liters(stack) / CAPACITY); }

        @Override public int getItemBarColor(ItemStack stack) { return fluid(stack).color; }
    }

    // ---- бочки ----

    static final class Barrel extends Block implements BlockEntityProvider {
        final Fluid fluid;

        Barrel(Settings settings, Fluid fluid) {
            super(settings);
            this.fluid = fluid;
            setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.HORIZONTAL_FACING);
        }

        /** Лежачая бочка 5×3 и 3 в высоту: кран спереди внизу по центру, остальное — невидимые части. */
        @Override public BlockState getPlacementState(ItemPlacementContext context) {
            Direction facing = context.getHorizontalPlayerFacing().getOpposite();
            for (BlockPos cell : cells(facing)) {
                BlockPos at = context.getBlockPos().add(cell);
                if (context.getWorld().isOutOfHeightLimit(at) || !context.getWorld().getBlockState(at).isReplaceable()) {
                    if (context.getPlayer() != null && !context.getWorld().isClient) {
                        say(context.getPlayer(), "§eЗдесь не хватает места: нужно 5 в ширину, 3 в глубину и 3 в высоту");
                    }
                    return null;
                }
            }
            return getDefaultState().with(Properties.HORIZONTAL_FACING, facing);
        }

        @Override public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer,
                ItemStack stack) {
            Direction facing = state.get(Properties.HORIZONTAL_FACING);
            BarrelPart part = fluid == Fluid.DIESEL ? Oil.DIESEL_BARREL_PART : Oil.FUEL_BARREL_PART;
            List<BlockPos> ports = ports(facing);
            for (BlockPos cell : cells(facing)) {
                world.setBlockState(pos.add(cell), part.getDefaultState().with(BarrelPart.PORT, ports.contains(cell)));
            }
        }

        @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState next,
                boolean moved) {
            super.onStateReplaced(state, world, pos, next, moved);
            if (next.isOf(this)) return;
            Direction facing = state.get(Properties.HORIZONTAL_FACING);
            List<BlockPos> cells = new java.util.ArrayList<>(cells(facing));
            for (int u = -2; u <= 2; u++) { // верхний ряд бочек из прошлой версии
                for (int v = 0; v < 3; v++) cells.add(cell(facing, u, 3, v));
            }
            for (BlockPos cell : cells) {
                BlockPos at = pos.add(cell);
                if (world.getBlockState(at).getBlock() instanceof BarrelPart && barrelAt(world, at) == null) {
                    world.removeBlock(at, false);
                }
            }
        }

        @Override protected net.minecraft.block.BlockRenderType getRenderType(BlockState state) {
            return net.minecraft.block.BlockRenderType.INVISIBLE;
        }

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            return new BarrelEntity(pos, state);
        }

        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                net.minecraft.block.ShapeContext context) {
            return VoxelShapes.fullCube();
        }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                BlockHitResult hit) {
            if (!world.isClient && world.getBlockEntity(pos) instanceof BarrelEntity barrel) barrel.tap(player);
            return ActionResult.success(world.isClient);
        }
    }

    static final class BarrelEntity extends BlockEntity implements Pipes.Port {
        static final int CAPACITY = 16000;
        int amount;

        BarrelEntity(BlockPos pos, BlockState state) { super(Oil.BARREL_ENTITY, pos, state); }

        Fluid fluid() { return ((Barrel) getCachedState().getBlock()).fluid; }

        @Override public int priority() { return 0; }

        @Override public int accept(Fluid incoming, int offered) {
            if (incoming != fluid()) return 0;
            int taken = Math.min(offered, CAPACITY - amount);
            amount += taken;
            if (taken > 0) markDirty();
            return taken;
        }

        /** Кран: наливает канистру из руки. */
        void tap(PlayerEntity player) {
            ItemStack stack = player.getMainHandStack();
            if (stack.getItem() instanceof Hose) {
                Hoses.click(player, stack, new Hoses.BarrelEnd(this));
                return;
            }
            if (!(stack.getItem() instanceof Canister)) {
                say(player, "Бочка, " + fluid().title.toLowerCase() + ": " + amount + " / " + CAPACITY
                    + " л §7(нажми канистрой по крану)");
                return;
            }
            int moved = Math.min(amount, Canister.room(stack, fluid()));
            if (moved <= 0) {
                say(player, amount == 0 ? "§eБочка пустая" : "§eКанистра полная или в ней другое топливо");
                return;
            }
            Canister.set(stack, fluid(), Canister.liters(stack) + moved);
            amount -= moved;
            markDirty();
            gurgle(world, pos);
            say(player, "Налито " + moved + " л. В бочке " + amount + " л");
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            nbt.putInt("amount", amount);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            amount = nbt.getInt("amount");
        }
    }

    /** u — вбок, h — вверх, v — от крана вглубь. */
    private static BlockPos cell(Direction facing, int u, int h, int v) {
        Direction back = facing.getOpposite();
        return BlockPos.ORIGIN.offset(back.rotateYCounterclockwise(), u).offset(back, v).up(h);
    }

    static List<BlockPos> cells(Direction facing) {
        List<BlockPos> cells = new java.util.ArrayList<>();
        for (int u = -2; u <= 2; u++) {
            for (int h = 0; h < 3; h++) {
                for (int v = 0; v < 3; v++) {
                    if (u != 0 || h != 0 || v != 0) cells.add(cell(facing, u, h, v));
                }
            }
        }
        return cells;
    }

    /** Куда подключается труба: только сверху. */
    static List<BlockPos> ports(Direction facing) {
        return List.of(cell(facing, 0, 2, 1));
    }

    /** Бочка, которой принадлежит эта клетка. */
    static BarrelEntity barrelAt(World world, BlockPos part) {
        for (BlockPos at : BlockPos.iterate(part.add(-2, -3, -2), part.add(2, 0, 2))) {
            if (world.getBlockEntity(at) instanceof BarrelEntity barrel
                    && cells(barrel.getCachedState().get(Properties.HORIZONTAL_FACING)).contains(part.subtract(at))) {
                return barrel;
            }
        }
        return null;
    }

    static final class BarrelPart extends Block {
        static final BooleanProperty PORT = BooleanProperty.of("port");
        final Fluid fluid;

        BarrelPart(Settings settings, Fluid fluid) {
            super(settings);
            this.fluid = fluid;
            setDefaultState(getDefaultState().with(PORT, false));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(PORT);
        }

        @Override protected net.minecraft.block.BlockRenderType getRenderType(BlockState state) {
            return net.minecraft.block.BlockRenderType.INVISIBLE;
        }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                BlockHitResult hit) {
            if (!world.isClient) {
                BarrelEntity barrel = barrelAt(world, pos);
                if (barrel != null) barrel.tap(player);
            }
            return ActionResult.success(world.isClient);
        }

        @Override public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
            BarrelEntity barrel = barrelAt(world, pos);
            if (barrel != null && !world.isClient) world.breakBlock(barrel.getPos(), !player.isCreative(), player);
            return super.onBreak(world, pos, state, player);
        }
    }

    // ---- колонка 1×1×2 ----

    static final EnumProperty<DoubleBlockHalf> HALF = Properties.DOUBLE_BLOCK_HALF;

    static final class Column extends Block implements BlockEntityProvider {
        Column(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH)
                .with(HALF, DoubleBlockHalf.LOWER));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.HORIZONTAL_FACING, HALF);
        }

        @Override public BlockState getPlacementState(ItemPlacementContext context) {
            BlockPos up = context.getBlockPos().up();
            if (context.getWorld().isOutOfHeightLimit(up) || !context.getWorld().getBlockState(up).isReplaceable()) {
                return null;
            }
            return getDefaultState().with(Properties.HORIZONTAL_FACING,
                context.getHorizontalPlayerFacing().getOpposite());
        }

        @Override public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer,
                ItemStack stack) {
            world.setBlockState(pos.up(), state.with(HALF, DoubleBlockHalf.UPPER));
        }

        @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState next,
                boolean moved) {
            if (!next.isOf(this)) {
                boolean lower = state.get(HALF) == DoubleBlockHalf.LOWER;
                BlockPos other = lower ? pos.up() : pos.down();
                if (world.getBlockState(other).isOf(this)) {
                    if (lower) world.removeBlock(other, false);
                    else world.breakBlock(other, true); // предмет выпадает из нижней половины
                }
            }
            super.onStateReplaced(state, world, pos, next, moved);
        }

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            return state.get(HALF) == DoubleBlockHalf.LOWER ? new ColumnEntity(pos, state) : null;
        }

        @SuppressWarnings("unchecked")
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                BlockEntityType<T> type) {
            return world.isClient || type != Oil.COLUMN_ENTITY ? null : (w, p, s, e) -> ((ColumnEntity) e).tick();
        }

        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                net.minecraft.block.ShapeContext context) {
            return VoxelShapes.fullCube();
        }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                BlockHitResult hit) {
            BlockPos base = state.get(HALF) == DoubleBlockHalf.LOWER ? pos : pos.down();
            if (!world.isClient && world.getBlockEntity(base) instanceof ColumnEntity column) column.use(player);
            return ActionResult.success(world.isClient);
        }
    }

    static final class ColumnEntity extends BlockEntity {
        static final int CAPACITY = 2000, REACH = 6;
        Fluid fluid = Fluid.NONE;
        int amount;
        /** Номер игрока с пистолетом, -1 — пистолет на месте. Нужен клиенту, чтобы рисовать шланг. */
        int holderId = -1;
        private UUID holder;

        ColumnEntity(BlockPos pos, BlockState state) { super(Oil.COLUMN_ENTITY, pos, state); }

        String status() {
            return "Колонка: " + (amount == 0 ? "пусто" : fluid.title + " " + amount + " / " + CAPACITY + " л");
        }

        void use(PlayerEntity player) {
            ItemStack hand = player.getMainHandStack();
            if (hand.getItem() instanceof Hose) {
                Hoses.click(player, hand, new Hoses.ColumnEnd(this));
            } else if (hand.getItem() instanceof Nozzle) {
                hand.setCount(0);
                if (player.getUuid().equals(holder)) release();
                say(player, "Пистолет на месте");
            } else if (hand.isEmpty() && holder == null) {
                ItemStack nozzle = new ItemStack(Oil.NOZZLE);
                NbtCompound data = new NbtCompound();
                data.putLong("column", pos.asLong());
                nozzle.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
                holder = player.getUuid();
                holderId = player.getId();
                player.setStackInHand(Hand.MAIN_HAND, nozzle);
                sync();
                say(player, status());
            } else {
                say(player, status() + " §7(шлангом — залить из канистры, пустой рукой — взять пистолет)");
            }
        }

        /** Из канистры в колонку по шлангу. */
        void pour(PlayerEntity player) {
            ItemStack can = Canister.find(player,
                c -> Canister.liters(c) > 0 && (amount == 0 || Canister.fluid(c) == fluid));
            int moved = can.isEmpty() ? 0 : Math.min(Canister.liters(can), CAPACITY - amount);
            if (moved <= 0) {
                say(player, amount >= CAPACITY ? "§eКолонка полная" : "§eНет канистры с подходящим топливом");
                return;
            }
            fluid = Canister.fluid(can);
            amount += moved;
            Canister.set(can, fluid, Canister.liters(can) - moved);
            sync();
            gurgle(world, pos);
            say(player, "Залито " + moved + " л. " + status());
        }

        /** Из колонки через пистолет в канистру (позже — в машину). */
        void fill(PlayerEntity player) {
            ItemStack can = Canister.find(player, c -> Canister.room(c, fluid) > 0);
            int moved = can.isEmpty() || amount == 0 ? 0 : Math.min(amount, Canister.room(can, fluid));
            if (moved <= 0) {
                say(player, amount == 0 ? "§eКолонка пустая" : "§eНет канистры, куда налить");
                return;
            }
            Canister.set(can, fluid, Canister.liters(can) + moved);
            amount -= moved;
            sync();
            gurgle(world, pos);
            say(player, "Налито " + moved + " л. " + status());
        }

        void tick() {
            if (holder == null) {
                if (holderId != -1) { // после перезахода в мир
                    holderId = -1;
                    sync();
                }
                return;
            }
            PlayerEntity player = world.getPlayerByUuid(holder);
            if (player == null || player.squaredDistanceTo(pos.toCenterPos()) > REACH * REACH
                    || !(player.getMainHandStack().getItem() instanceof Nozzle)) {
                release();
            }
        }

        /** Пистолет возвращается на колонку. */
        void release() {
            PlayerEntity player = holder == null ? null : world.getPlayerByUuid(holder);
            if (player != null) {
                PlayerInventory inventory = player.getInventory();
                for (int i = 0; i < inventory.size(); i++) {
                    if (inventory.getStack(i).getItem() instanceof Nozzle) inventory.setStack(i, ItemStack.EMPTY);
                }
            }
            holder = null;
            holderId = -1;
            sync();
        }

        void sync() {
            markDirty();
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            nbt.putString("fluid", fluid.name());
            nbt.putInt("amount", amount);
            nbt.putInt("holder", holderId);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            fluid = nbt.contains("fluid") ? Fluid.valueOf(nbt.getString("fluid")) : Fluid.NONE;
            amount = nbt.getInt("amount");
            holderId = nbt.contains("holder") ? nbt.getInt("holder") : -1;
        }

        @Override public Packet<ClientPlayPacketListener> toUpdatePacket() {
            return BlockEntityUpdateS2CPacket.create(this);
        }

        @Override public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
            return createNbt(registries);
        }
    }

    /**
     * Шланг: нажми по первой ёмкости (бочка, колонка, цистерна-прицеп), потом по второй — топливо
     * перельётся само. Shift + ПКМ по колонке — залить в неё из канистры.
     */
    static final class Hose extends Item {
        Hose(Settings settings) { super(settings); }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip,
                TooltipType type) {
            tooltip.add(Text.literal("§7ПКМ по ёмкости (бочка, колонка, цистерна) — откуда качать,"));
            tooltip.add(Text.literal("§7потом ПКМ по второй — куда. Shift + ПКМ по воздуху — отмена"));
            tooltip.add(Text.literal("§8Shift + ПКМ по колонке — залить из канистры"));
        }

        @Override public ActionResult useOnBlock(net.minecraft.item.ItemUsageContext context) {
            World world = context.getWorld();
            BlockPos pos = context.getBlockPos();
            if (world.getBlockState(pos).getBlock() instanceof Column
                    && world.getBlockState(pos).get(HALF) == DoubleBlockHalf.UPPER) pos = pos.down();
            if (!world.isClient && context.getPlayer() != null
                    && world.getBlockEntity(pos) instanceof ColumnEntity column) {
                column.pour(context.getPlayer());
            }
            return world.getBlockEntity(pos) instanceof ColumnEntity ? ActionResult.success(world.isClient) : ActionResult.PASS;
        }

        @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
            ItemStack stack = player.getStackInHand(hand);
            if (player.isSneaking()) {
                if (!world.isClient) {
                    Hoses.clear(stack);
                    say(player, "Шланг отключён");
                }
                return TypedActionResult.success(stack, world.isClient);
            }
            return TypedActionResult.pass(stack);
        }
    }

    /** Пистолет колонки: шланг тянется за игроком. */
    static final class Nozzle extends Item {
        Nozzle(Settings settings) { super(settings); }

        static ColumnEntity column(World world, ItemStack stack) {
            NbtCompound data = data(stack);
            return data.contains("column")
                && world.getBlockEntity(BlockPos.fromLong(data.getLong("column"))) instanceof ColumnEntity column
                ? column : null;
        }

        @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient) {
                ColumnEntity column = column(world, stack);
                if (column == null) stack.setCount(0);
                else column.fill(player);
            }
            return TypedActionResult.success(stack, world.isClient);
        }

        @Override public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
            if (world.isClient || !(entity instanceof PlayerEntity)) return;
            ColumnEntity column = column(world, stack);
            if (column == null || column.holderId != entity.getId()) stack.setCount(0); // чужой или старый пистолет
        }
    }
}
