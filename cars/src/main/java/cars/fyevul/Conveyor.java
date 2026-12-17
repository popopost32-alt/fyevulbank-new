package cars.fyevul;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/**
 * Тихий конвейер: низкая лента, которая медленно везёт всё, что на ней лежит или стоит.
 * Стыкуется сам: прямая, поворот, Т-образный стык (две ленты вливаются в одну), крест из двух лент.
 * Лента смотрит туда, куда ехать; пустой рукой по ней — повернуть. Присесть — стоять на месте.
 */
final class Conveyor extends Block {
    static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    /** Какие входы нарисованы: сзади, слева и справа от направления движения. */
    static final BooleanProperty BACK = BooleanProperty.of("back"), LEFT = BooleanProperty.of("left"),
        RIGHT = BooleanProperty.of("right");
    private static final VoxelShape SHAPE = Block.createCuboidShape(0, 0, 0, 16, 3, 16);
    private static final double PUSH = 0.03;

    Conveyor(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(BACK, true).with(LEFT, false)
            .with(RIGHT, false));
    }

    @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, BACK, LEFT, RIGHT);
    }

    @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
            net.minecraft.block.ShapeContext context) {
        return SHAPE;
    }

    /** Есть ли с этой стороны лента, которая смотрит на нас. */
    private static boolean feeds(BlockView world, BlockPos pos, Direction side) {
        BlockState other = world.getBlockState(pos.offset(side));
        return other.getBlock() instanceof Conveyor && other.get(FACING) == side.getOpposite();
    }

    static BlockState shaped(BlockView world, BlockPos pos, BlockState state) {
        Direction facing = state.get(FACING);
        boolean back = feeds(world, pos, facing.getOpposite());
        boolean left = feeds(world, pos, facing.rotateYCounterclockwise());
        boolean right = feeds(world, pos, facing.rotateYClockwise());
        return state.with(BACK, back || (!left && !right)).with(LEFT, left).with(RIGHT, right);
    }

    @Override public BlockState getPlacementState(ItemPlacementContext context) {
        return shaped(context.getWorld(), context.getBlockPos(),
            getDefaultState().with(FACING, context.getHorizontalPlayerFacing()));
    }

    @Override protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction,
            BlockState neighborState, WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        return shaped(world, pos, state);
    }

    @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
            BlockHitResult hit) {
        if (!player.getMainHandStack().isEmpty()) return ActionResult.PASS;
        if (!world.isClient) {
            BlockState turned = shaped(world, pos, state.with(FACING, state.get(FACING).rotateYClockwise()));
            world.setBlockState(pos, turned, Block.NOTIFY_ALL);
        }
        return ActionResult.SUCCESS;
    }

    @Override protected void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
        boolean player = entity instanceof PlayerEntity;
        if (player == !world.isClient) return;              // игрока двигает его клиент, остальных — сервер
        if (player && entity.isSneaking()) return;
        if (entity.getY() > pos.getY() + 0.4 || entity.hasVehicle()) return;
        Direction facing = state.get(FACING);
        double centreX = pos.getX() + 0.5, centreZ = pos.getZ() + 0.5;
        double pullX = facing.getOffsetX() == 0 ? MathClamp.clamp((centreX - entity.getX()) * 0.05, 0.02) : 0;
        double pullZ = facing.getOffsetZ() == 0 ? MathClamp.clamp((centreZ - entity.getZ()) * 0.05, 0.02) : 0;
        entity.addVelocity(facing.getOffsetX() * PUSH + pullX, 0, facing.getOffsetZ() * PUSH + pullZ);
        if (!player) entity.velocityModified = true;
    }

    /** Ограничение величины. */
    private static final class MathClamp {
        static double clamp(double value, double limit) { return Math.max(-limit, Math.min(limit, value)); }
    }
}
