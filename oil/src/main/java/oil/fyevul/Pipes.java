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

    private static List<Port> ports(World world, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>();
        Set<Port> found = new LinkedHashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (Direction side : Direction.values()) {
            BlockPos next = from.offset(side);
            if (world.isChunkLoaded(next) && world.getBlockState(next).isOf(Oil.PIPE) && seen.add(next)) queue.add(next);
        }
        while (!queue.isEmpty() && seen.size() < 4000) {
            BlockPos pipe = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = pipe.offset(side);
                if (next.equals(from) || !world.isChunkLoaded(next)) continue;
                if (world.getBlockState(next).isOf(Oil.PIPE)) {
                    if (seen.add(next)) queue.add(next);
                } else if (world.getBlockEntity(next) instanceof Port port) {
                    found.add(port);
                }
            }
        }
        List<Port> list = new ArrayList<>(found);
        list.sort(Comparator.comparingInt(Port::priority));
        return list;
    }

    /** Возвращает, сколько удалось отдать. maxPriority ограничивает круг получателей. */
    static int push(World world, BlockPos from, Fluid fluid, int amount, int maxPriority) {
        if (amount <= 0) return 0;
        int moved = 0;
        for (Port port : ports(world, from)) {
            if (port.priority() <= maxPriority && moved < amount) moved += port.accept(fluid, amount - moved);
        }
        return moved;
    }

    static boolean connects(BlockState state) {
        Block block = state.getBlock();
        return block instanceof PipeBlock || block instanceof Big.Core || block instanceof MachineBlock;
    }

    static final class PipeBlock extends Block {
        PipeBlock(Settings settings) {
            super(settings);
            BlockState state = getDefaultState();
            for (Direction side : Direction.values()) state = state.with(ConnectingBlock.FACING_PROPERTIES.get(side), false);
            setDefaultState(state);
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            for (Direction side : Direction.values()) builder.add(ConnectingBlock.FACING_PROPERTIES.get(side));
        }

        @Override public BlockState getPlacementState(ItemPlacementContext context) {
            BlockState state = getDefaultState();
            for (Direction side : Direction.values()) {
                state = state.with(ConnectingBlock.FACING_PROPERTIES.get(side),
                    connects(context.getWorld().getBlockState(context.getBlockPos().offset(side))));
            }
            return state;
        }

        @Override protected BlockState getStateForNeighborUpdate(BlockState state, Direction side,
                BlockState neighbor, WorldAccess world, BlockPos pos, BlockPos neighborPos) {
            return state.with(ConnectingBlock.FACING_PROPERTIES.get(side), connects(neighbor));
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
