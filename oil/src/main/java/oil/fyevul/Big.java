package oil.fyevul;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.util.BlockRotation;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Большие конструкции: основной блок с блок-сущностью и невидимые части вокруг. */
final class Big {
    private Big() {}

    static final int WELL = 0, TANK = 1, MACHINE = 2; // MACHINE + номер станка

    /** Объёмы станков: u0, u1, h0, h1, v0, v1. Перед основным блоком (v = 0) всегда свободно. */
    private static final int[][][] MACHINE_BOXES = {
        {{-3, 3, 0, 3, 2, 6}, {2, 3, 4, 8, 4, 6}},                            // асфальт
        {{-3, -1, 0, 12, 4, 5}, {0, 2, 0, 10, 4, 6}, {-3, 3, 0, 2, 2, 2}},    // дизель
        {{-3, -1, 0, 3, 3, 7}, {-2, -2, 4, 12, 5, 5}, {1, 3, 0, 13, 4, 5}},   // керосин
        {{-2, 0, 0, 16, 3, 5}, {1, 3, 0, 3, 2, 6}},                           // топливо
        {{-2, 2, 0, 9, 3, 6}, {-2, 2, 0, 1, 1, 2}},                           // битум
        {{-3, 3, 0, 2, 2, 6}, {-3, -1, 0, 8, 4, 5}},                          // резина
    };

    /** Клетки частей. u — вбок, h — вверх, v — от игрока. */
    static List<BlockPos> cells(int kind, Direction facing) {
        Direction side = facing.rotateYCounterclockwise();
        List<BlockPos> cells = new ArrayList<>();
        for (int u = -3; u <= 3; u++) {
            for (int h = 0; h < 18; h++) {
                for (int v = 0; v < 10; v++) {
                    if (used(kind, u, h, v)) cells.add(BlockPos.ORIGIN.offset(side, u).offset(facing, v).up(h));
                }
            }
        }
        return cells;
    }

    private static boolean used(int kind, int u, int h, int v) {
        if (kind == WELL) {
            // рама 3×10, стойки, редуктор с двигателем и резервуар сбоку
            return Math.abs(u) <= 1 && v > 0 && (h == 0 || h < 4 && v == 4 && u != 0 || h == 1 && v >= 7)
                || u >= 2 && h < 3 && v >= 3 && v <= 8;
        }
        if (kind == TANK) {
            return Math.abs(u) <= 2 && h < 14 && v < 5 && !(Math.abs(u) == 2 && (v == 0 || v == 4))
                && (u != 0 || h != 0 || v != 0);
        }
        for (int[] b : MACHINE_BOXES[kind - MACHINE]) {
            if (u >= b[0] && u <= b[1] && h >= b[2] && h <= b[3] && v >= b[4] && v <= b[5]) return true;
        }
        return false;
    }

    private static BlockPos find(World world, BlockPos part) {
        for (BlockPos at : BlockPos.iterate(part.add(-9, -17, -9), part.add(9, 0, 9))) {
            BlockState state = world.getBlockState(at);
            if (state.getBlock() instanceof Core core
                    && cells(core.kind, state.get(Properties.HORIZONTAL_FACING)).contains(part.subtract(at))) {
                return at.toImmutable();
            }
        }
        return null;
    }

    static boolean isPort(BlockState state) { return state.getBlock() instanceof Part && state.get(Part.PORT); }

    /** Три боковых вывода башни: слева, справа и сзади. */
    static List<BlockPos> outlets(BlockPos core, Direction facing) {
        Direction side = facing.rotateYCounterclockwise();
        return List.of(core.offset(side, 2).offset(facing, 2), core.offset(side, -2).offset(facing, 2),
            core.offset(facing, 4));
    }

    /** Башня, которой принадлежит вывод. */
    static TankEntity tankAt(World world, BlockPos outlet) {
        for (Direction facing : Direction.Type.HORIZONTAL) {
            for (BlockPos offset : outlets(BlockPos.ORIGIN, facing)) {
                BlockPos core = outlet.subtract(offset);
                if (world.getBlockEntity(core) instanceof TankEntity tank
                        && tank.getCachedState().get(Properties.HORIZONTAL_FACING) == facing) return tank;
            }
        }
        return null;
    }

    private static boolean dismantling;

    static final class Core extends Block implements BlockEntityProvider {
        final int kind;

        Core(Settings settings, int kind) {
            super(settings);
            this.kind = kind;
            setDefaultState(getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH)
                .with(Properties.LIT, false));
        }

        /** У резинового станка нет жидкости: он выдаёт предметы. */
        Fluid product() {
            return kind >= MACHINE && !rubber() ? Fluid.values()[Fluid.ASPHALT.ordinal() + kind - MACHINE] : Fluid.NONE;
        }

        boolean rubber() { return kind == MACHINE + 5; }

        @Override protected BlockState rotate(BlockState state, BlockRotation rotation) {
            return state.with(Properties.HORIZONTAL_FACING, rotation.rotate(state.get(Properties.HORIZONTAL_FACING)));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.HORIZONTAL_FACING, Properties.LIT);
        }

        @Override public BlockState getPlacementState(ItemPlacementContext context) {
            Direction facing = context.getHorizontalPlayerFacing();
            for (BlockPos cell : cells(kind, facing)) {
                BlockPos at = context.getBlockPos().add(cell);
                if (context.getWorld().isOutOfHeightLimit(at) || !context.getWorld().getBlockState(at).isReplaceable()) {
                    if (context.getPlayer() != null && !context.getWorld().isClient) {
                        context.getPlayer().sendMessage(Text.literal("Здесь не хватает места"), true);
                    }
                    return null;
                }
            }
            return getDefaultState().with(Properties.HORIZONTAL_FACING, facing);
        }

        @Override public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer,
                                       ItemStack stack) {
            repair(world, pos, state);
            if (kind == WELL && world instanceof ServerWorld server && placer instanceof PlayerEntity player
                    && Deposits.at(server, pos) == null) {
                player.sendMessage(Text.literal("§cТут нет нефти: найди место сканером"), true);
            }
        }

        /** Ставит недостающие части (в том числе у конструкций из прошлой версии). */
        private void repair(World world, BlockPos pos, BlockState state) {
            for (BlockPos cell : cells(kind, state.get(Properties.HORIZONTAL_FACING))) {
                if (world.getBlockState(pos.add(cell)).isReplaceable()) {
                    world.setBlockState(pos.add(cell), Oil.PART.getDefaultState());
                }
            }
        }

        @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState next,
                                                 boolean moved) {
            if (!next.isOf(this)) {
                dismantling = true;
                for (BlockPos cell : cells(kind, state.get(Properties.HORIZONTAL_FACING))) {
                    if (world.getBlockState(pos.add(cell)).isOf(Oil.PART)) world.removeBlock(pos.add(cell), false);
                }
                dismantling = false;
            }
            super.onStateReplaced(state, world, pos, next, moved);
        }

        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                                                       ShapeContext context) {
            return Block.createCuboidShape(2, 0, 2, 14, 14, 14);
        }

        @Override protected BlockRenderType getRenderType(BlockState state) { return BlockRenderType.INVISIBLE; }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                               BlockHitResult hit) {
            if (world instanceof ServerWorld server) use(server, pos, player);
            return ActionResult.success(world.isClient);
        }

        void use(ServerWorld world, BlockPos pos, PlayerEntity player) {
            if (world.getBlockEntity(pos) instanceof TankEntity tank) {
                ItemStack hand = player.getMainHandStack();
                if (player.isSneaking()) tank.drain();
                else if (tank.fluid == Fluid.ASPHALT && tank.amount >= TankEntity.PER_BLOCKS
                        && (hand.isEmpty() || hand.isOf(Oil.ASPHALT.asItem()))) {
                    tank.take(TankEntity.PER_BLOCKS);
                    player.getInventory().offerOrDrop(new ItemStack(Oil.ASPHALT, 16));
                    player.sendMessage(Text.literal("Получено 16 блоков асфальта. В башне " + tank.amount + " л"), true);
                    return;
                }
                player.sendMessage(Text.literal("Резервуар: " + tank.fluid.title + " " + tank.amount + " / "
                    + TankEntity.CAPACITY + " л §7(присядь и нажми, чтобы слить)"), true);
            } else if (world.getBlockEntity(pos) instanceof WellEntity well) {
                String text = Deposits.at(world, pos) == null ? "§cПод скважиной нет нефти. Найди место сканером"
                    : "В резервуаре скважины " + well.stored + " / " + WellEntity.CAPACITY + " л";
                player.sendMessage(Text.literal(text), true);
            } else if (world.getBlockEntity(pos) instanceof MachineEntity machine) {
                player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                    (syncId, inventory, user) -> new MachineMenu(syncId, machine),
                    Text.literal("Станок: " + (machine.rubber() ? "резина" : machine.product.title))));
            }
        }

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            if (kind == WELL) return new WellEntity(pos, state);
            return kind == TANK ? new TankEntity(pos, state) : new MachineEntity(pos, state);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                                                                               BlockEntityType<T> type) {
            if (world.isClient) return null;
            return (w, pos, current, entity) -> {
                if (w.getTime() % 100 == 0) repair(w, pos, current);
                if (entity instanceof MachineEntity machine) machine.tick();
                else if (w.getTime() % 20 != 0) return;
                else if (entity instanceof WellEntity well) well.pump();
                else if (entity instanceof TankEntity tank) tank.supply();
            };
        }
    }

    static final class Part extends Block {
        static final BooleanProperty PORT = BooleanProperty.of("port");

        Part(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(PORT, false));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(PORT);
        }

        @Override protected BlockRenderType getRenderType(BlockState state) { return BlockRenderType.INVISIBLE; }

        @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                               BlockHitResult hit) {
            if (world instanceof ServerWorld server) {
                BlockPos at = find(world, pos);
                if (at != null) ((Core) world.getBlockState(at).getBlock()).use(server, at, player);
            }
            return ActionResult.success(world.isClient);
        }

        @Override public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
            BlockPos core = find(world, pos);
            if (core != null && !world.isClient) world.breakBlock(core, !player.isCreative(), player);
            return super.onBreak(world, pos, state, player);
        }

        @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState next,
                                                 boolean moved) {
            super.onStateReplaced(state, world, pos, next, moved);
            if (next.isOf(this) || dismantling || world.isClient) return;
            BlockPos core = find(world, pos);
            if (core != null) world.breakBlock(core, true);
        }
    }

    static final class WellEntity extends BlockEntity {
        static final int CAPACITY = 20000, PER_SECOND = 100;
        int stored;
        private long last; // когда качали в прошлый раз

        WellEntity(BlockPos pos, BlockState state) { super(Oil.WELL_ENTITY, pos, state); }

        /**
         * Раз в секунду: качает в свой резервуар и отдаёт из него в трубы.
         * Пока чанк был выгружен, скважина «работала»: пропущенное время добавляется.
         */
        void pump() {
            if (!(world instanceof ServerWorld server)) return;
            boolean active = Deposits.at(server, pos) != null;
            int before = stored;
            if (active) {
                long seconds = last == 0 ? 1 : Math.max(1, Math.min(CAPACITY, (world.getTime() - last) / 20));
                stored += (int) Math.min(CAPACITY - stored, seconds * PER_SECOND);
            }
            last = world.getTime();
            stored -= Pipes.push(world, pos, Fluid.OIL, Math.min(400, stored), 1);
            if (getCachedState().get(Properties.LIT) != active) {
                world.setBlockState(pos, getCachedState().with(Properties.LIT, active), Block.NOTIFY_LISTENERS);
            }
            if (stored != before) {
                world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
            }
            markDirty();
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            nbt.putInt("buffer", stored);
            nbt.putLong("last", last);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            stored = nbt.getInt("buffer");
            last = nbt.getLong("last");
        }

        @Override public Packet<ClientPlayPacketListener> toUpdatePacket() {
            return BlockEntityUpdateS2CPacket.create(this);
        }

        @Override public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
            return createNbt(registries);
        }
    }

    static final class TankEntity extends BlockEntity implements Pipes.Port {
        static final int CAPACITY = 64000, PER_BLOCKS = 100;
        Fluid fluid = Fluid.NONE;
        int amount;

        TankEntity(BlockPos pos, BlockState state) { super(Oil.TANK_ENTITY, pos, state); }

        @Override public int priority() { return 1; }

        @Override public int accept(Fluid incoming, int offered) {
            if (fluid != Fluid.NONE && fluid != incoming) return 0;
            int taken = Math.min(offered, CAPACITY - amount);
            if (taken > 0) {
                fluid = incoming;
                amount += taken;
                changed();
            }
            return taken;
        }

        /** Из резервуара жидкость сама идёт в станки и бочки по всем выводам. */
        void supply() {
            List<BlockPos> from = new ArrayList<>();
            from.add(pos);
            for (BlockPos outlet : outlets(pos, getCachedState().get(Properties.HORIZONTAL_FACING))) {
                BlockState state = world.getBlockState(outlet);
                if (!state.isOf(Oil.PART)) continue;
                from.add(outlet);
                if (!state.get(Part.PORT)) world.setBlockState(outlet, state.with(Part.PORT, true)); // и у старых башен
            }
            if (fluid == Fluid.NONE) return;
            int moved = Pipes.push(world, from, fluid, Math.min(200, amount), 0);
            if (moved > 0) {
                amount -= moved;
                if (amount == 0) fluid = Fluid.NONE;
                changed();
            }
        }

        void take(int liters) {
            amount -= liters;
            if (amount <= 0) {
                amount = 0;
                fluid = Fluid.NONE;
            }
            changed();
        }

        void drain() {
            amount = 0;
            fluid = Fluid.NONE;
            changed();
        }

        private void changed() {
            markDirty();
            if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            nbt.putString("fluid", fluid.name());
            nbt.putInt("amount", amount);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            fluid = nbt.contains("fluid") ? Fluid.valueOf(nbt.getString("fluid")) : Fluid.NONE;
            amount = nbt.getInt("amount");
        }

        @Override public Packet<ClientPlayPacketListener> toUpdatePacket() {
            return BlockEntityUpdateS2CPacket.create(this);
        }

        @Override public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
            return createNbt(registries);
        }
    }
}
