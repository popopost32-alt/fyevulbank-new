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
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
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

    static final int WELL = 0, TANK = 1;

    /** Клетки частей. u — вбок, h — вверх, v — от игрока. */
    static List<BlockPos> cells(int kind, Direction facing) {
        Direction side = facing.rotateYCounterclockwise();
        List<BlockPos> cells = new ArrayList<>();
        for (int u = -2; u <= 2; u++) {
            for (int h = 0; h < 14; h++) {
                for (int v = 0; v < 10; v++) {
                    boolean used = kind == WELL
                        // рама 3×10, стойки по бокам в середине и редуктор с двигателем сзади
                        ? Math.abs(u) <= 1 && v > 0 && (h == 0 || h < 4 && v == 4 && u != 0 || h == 1 && v >= 7)
                        : v < 5 && !(Math.abs(u) == 2 && (v == 0 || v == 4)) && (u != 0 || h != 0 || v != 0);
                    if (used) {
                        cells.add(BlockPos.ORIGIN.offset(side, u).offset(facing, v).up(h));
                    }
                }
            }
        }
        return cells;
    }

    private static BlockPos find(World world, BlockPos part) {
        for (BlockPos at : BlockPos.iterate(part.add(-9, -13, -9), part.add(9, 0, 9))) {
            BlockState state = world.getBlockState(at);
            if (state.getBlock() instanceof Core core
                    && cells(core.kind, state.get(Properties.HORIZONTAL_FACING)).contains(part.subtract(at))) {
                return at.toImmutable();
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
            for (BlockPos cell : cells(kind, state.get(Properties.HORIZONTAL_FACING))) {
                world.setBlockState(pos.add(cell), Oil.PART.getDefaultState());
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
                if (player.isSneaking()) tank.drain();
                player.sendMessage(Text.literal("Резервуар: " + tank.fluid.title + " " + tank.amount + " / "
                    + TankEntity.CAPACITY + " л §7(присядь и нажми, чтобы слить)"), true);
            } else if (world.getBlockEntity(pos) instanceof WellEntity well) {
                Deposits.Deposit d = Deposits.at(world, pos);
                String text = d == null ? "§cПод скважиной нет нефти. Найди место сканером"
                    : "Запас " + Deposits.get(world).left(d) + " л, в скважине " + well.buffer + " л"
                        + (well.buffer >= WellEntity.BUFFER ? " §c(подключи трубу)" : "");
                player.sendMessage(Text.literal(text), true);
            }
        }

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            return kind == WELL ? new WellEntity(pos, state) : new TankEntity(pos, state);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                                                                               BlockEntityType<T> type) {
            if (world.isClient) return null;
            return (w, pos, current, entity) -> {
                if (w.getTime() % 20 != 0) return;
                if (entity instanceof WellEntity well) well.pump();
                else if (entity instanceof TankEntity tank) tank.supply();
            };
        }
    }

    static final class Part extends Block {
        Part(Settings settings) { super(settings); }

        @Override protected BlockRenderType getRenderType(BlockState state) { return BlockRenderType.INVISIBLE; }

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
        static final int BUFFER = 1000, PER_SECOND = 100;
        int buffer;

        WellEntity(BlockPos pos, BlockState state) { super(Oil.WELL_ENTITY, pos, state); }

        /** Раз в секунду: качает из пласта и отдаёт в трубы. */
        void pump() {
            if (!(world instanceof ServerWorld server)) return;
            Deposits.Deposit d = Deposits.at(server, pos);
            int got = 0;
            if (d != null) {
                Deposits deposits = Deposits.get(server);
                got = Math.min(PER_SECOND, Math.min(BUFFER - buffer, deposits.left(d)));
                if (got > 0) deposits.take(d, got);
                buffer += Math.max(0, got);
            }
            buffer -= Pipes.push(world, pos, Fluid.OIL, buffer, 1);
            boolean active = got > 0;
            if (getCachedState().get(Properties.LIT) != active) {
                world.setBlockState(pos, getCachedState().with(Properties.LIT, active), Block.NOTIFY_LISTENERS);
            }
            markDirty();
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            nbt.putInt("buffer", buffer);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            buffer = nbt.getInt("buffer");
        }
    }

    static final class TankEntity extends BlockEntity implements Pipes.Port {
        static final int CAPACITY = 64000;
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

        /** Нефть из резервуара сама идёт в станки. */
        void supply() {
            if (fluid != Fluid.OIL) return;
            int moved = Pipes.push(world, pos, Fluid.OIL, Math.min(200, amount), 0);
            if (moved > 0) {
                amount -= moved;
                if (amount == 0) fluid = Fluid.NONE;
                changed();
            }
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
