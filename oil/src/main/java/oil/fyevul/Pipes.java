package oil.fyevul;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ConnectingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/** Трубы. Жидкость в них не хранится: источник сразу отдаёт её получателям в той же сети. */
final class Pipes {
    private Pipes() {}

    /** Получатель жидкости. Меньшее число — получает раньше. */
    interface Port {
        int accept(Fluid fluid, int amount);
        int priority();
    }

    private static List<Port> ports(World world, List<BlockPos> origins, Fluid fluid) {
        Block kind = Oil.PIPES[fluid.ordinal() - 1];
        Set<BlockPos> seen = new HashSet<>();
        Set<Port> found = new LinkedHashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos from : origins) {
            for (Direction side : Direction.values()) {
                BlockPos next = from.offset(side);
                if (world.isChunkLoaded(next) && world.getBlockState(next).isOf(kind) && seen.add(next)) queue.add(next);
            }
        }
        while (!queue.isEmpty() && seen.size() < 4000) {
            BlockPos pipe = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = pipe.offset(side);
                if (origins.contains(next) || !world.isChunkLoaded(next)) continue;
                if (world.getBlockState(next).isOf(kind)) {
                    if (seen.add(next)) queue.add(next);
                } else if (world.getBlockEntity(next) instanceof Port port) {
                    found.add(port);
                } else if (world.getBlockState(next).getBlock() instanceof Fuel.BarrelPart part
                        && world.getBlockState(next).get(Fuel.BarrelPart.PORT)) { // вывод большой бочки
                    Port barrel = part.fluid == fluid ? Fuel.barrelAt(world, next) : null;
                    if (barrel != null) found.add(barrel);
                } else if (Big.isPort(world.getBlockState(next))) { // боковой вывод башни
                    Port tank = Big.tankAt(world, next);
                    if (tank != null) found.add(tank);
                }
            }
        }
        List<Port> list = new ArrayList<>(found);
        list.sort(Comparator.comparingInt(Port::priority));
        return list;
    }

    /**
     * Раздаёт жидкость по трубам своего вида и возвращает, сколько удалось отдать.
     * Получатели одного приоритета (например, все станки на трубе) получают поровну.
     */
    static int push(World world, BlockPos from, Fluid fluid, int amount, int maxPriority) {
        return push(world, List.of(from), fluid, amount, maxPriority);
    }

    /** То же, но из нескольких выводов сразу. */
    static int push(World world, List<BlockPos> origins, Fluid fluid, int amount, int maxPriority) {
        if (amount <= 0 || fluid == Fluid.NONE) return 0;
        List<Port> all = ports(world, origins, fluid);
        int moved = 0;
        for (int priority = 0; priority <= maxPriority; priority++) {
            int level = priority;
            List<Port> group = new ArrayList<>(all.stream().filter(port -> port.priority() == level).toList());
            while (moved < amount && !group.isEmpty()) {
                int share = Math.max(1, (amount - moved) / group.size());
                for (var it = group.iterator(); it.hasNext() && moved < amount; ) {
                    int taken = it.next().accept(fluid, Math.min(share, amount - moved));
                    moved += taken;
                    if (taken == 0) it.remove();
                }
            }
        }
        return moved;
    }

    /** Труба стыкуется с такой же трубой, с башней и с конструкцией, которой нужна эта жидкость. */
    static boolean connects(BlockState state, Fluid fluid) {
        if (state.getBlock() instanceof PipeBlock pipe) return pipe.fluid == fluid;
        if (state.getBlock() instanceof Fuel.Barrel barrel) return barrel.fluid == fluid;
        if (Big.isPort(state)) return true;
        if (state.getBlock() instanceof Fuel.BarrelPart part) return state.get(Fuel.BarrelPart.PORT) && part.fluid == fluid;
        if (!(state.getBlock() instanceof Big.Core core)) return false;
        return core.kind == Big.TANK || fluid == Fluid.OIL || core.kind >= Big.MACHINE && core.product() == fluid;
    }

    static final class PipeBlock extends Block {
        final Fluid fluid;

        PipeBlock(Settings settings, Fluid fluid) {
            super(settings);
            this.fluid = fluid;
            BlockState state = getDefaultState();
            for (Direction side : Direction.values()) state = state.with(ConnectingBlock.FACING_PROPERTIES.get(side), false);
            setDefaultState(state);
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            for (Direction side : Direction.values()) builder.add(ConnectingBlock.FACING_PROPERTIES.get(side));
        }

        /** Состояние с соединениями по соседям. */
        BlockState connected(BlockView world, BlockPos pos) {
            BlockState state = getDefaultState();
            for (Direction side : Direction.values()) {
                state = state.with(ConnectingBlock.FACING_PROPERTIES.get(side),
                    connects(world.getBlockState(pos.offset(side)), fluid));
            }
            return state;
        }

        @Override public BlockState getPlacementState(ItemPlacementContext context) {
            BlockState state = getDefaultState();
            for (Direction side : Direction.values()) {
                state = state.with(ConnectingBlock.FACING_PROPERTIES.get(side),
                    connects(context.getWorld().getBlockState(context.getBlockPos().offset(side)), fluid));
            }
            return state;
        }

        @Override protected BlockState getStateForNeighborUpdate(BlockState state, Direction side,
                BlockState neighbor, WorldAccess world, BlockPos pos, BlockPos neighborPos) {
            return state.with(ConnectingBlock.FACING_PROPERTIES.get(side), connects(neighbor, fluid));
        }

        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                                                       ShapeContext context) {
            VoxelShape shape = Block.createCuboidShape(5, 5, 5, 11, 11, 11);
            for (Direction side : Direction.values()) {
                if (!state.get(ConnectingBlock.FACING_PROPERTIES.get(side))) continue;
                int x = side.getOffsetX(), y = side.getOffsetY(), z = side.getOffsetZ();
                shape = VoxelShapes.union(shape, Block.createCuboidShape(
                    x < 0 ? 0 : x > 0 ? 11 : 5, y < 0 ? 0 : y > 0 ? 11 : 5, z < 0 ? 0 : z > 0 ? 11 : 5,
                    x < 0 ? 5 : x > 0 ? 16 : 11, y < 0 ? 5 : y > 0 ? 16 : 11, z < 0 ? 5 : z > 0 ? 16 : 11));
            }
            return shape;
        }
    }
}
