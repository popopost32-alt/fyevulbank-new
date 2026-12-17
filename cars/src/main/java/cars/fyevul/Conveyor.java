package cars.fyevul;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.EntityShapeContext;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/**
 * Тихий конвейер: низкая лента, которая медленно везёт всё, что на ней лежит или стоит.
 * Стыкуется сам: прямая, плавный поворот в четверть круга, Т-стык (лента вливается сбоку),
 * перекрёсток «+» (две ленты проезжают друг через друга), подъёмы и спуски (крутой 45° и пологий на два блока).
 * Пустой рукой по ленте — повернуть; с Shift — сменить уклон. Присесть на ленте — стоять на месте.
 */
final class Conveyor extends Block {
    static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    /** Какие входы нарисованы: сзади, слева и справа от направления движения. */
    static final BooleanProperty BACK = BooleanProperty.of("back"), LEFT = BooleanProperty.of("left"),
        RIGHT = BooleanProperty.of("right");

    /** Уклон: высота (в блоках) начала и конца ленты над дном блока. */
    enum Slope implements StringIdentifiable {
        FLAT("flat", 0, 0), UP("up", 0, 1), DOWN("down", 1, 0), UP_LOW("up_low", 0, 0.5), UP_HIGH("up_high", 0.5, 1),
        DOWN_HIGH("down_high", 1, 0.5), DOWN_LOW("down_low", 0.5, 0);

        final String id;
        final double from, to;

        Slope(String id, double from, double to) {
            this.id = id;
            this.from = from;
            this.to = to;
        }

        @Override public String asString() { return id; }

        Slope next() { return values()[(ordinal() + 1) % values().length]; }
    }

    enum Form implements StringIdentifiable {
        LINE("line"), CURVE_LEFT("curve_left"), CURVE_RIGHT("curve_right");

        final String id;

        Form(String id) { this.id = id; }

        @Override public String asString() { return id; }
    }

    /** Перекрёсток: вторая лента идёт слева направо (LR) или справа налево (RL). */
    enum Cross implements StringIdentifiable {
        NONE("none"), LR("lr"), RL("rl");

        final String id;

        Cross(String id) { this.id = id; }

        @Override public String asString() { return id; }
    }

    static final EnumProperty<Slope> SLOPE = EnumProperty.of("slope", Slope.class);
    static final EnumProperty<Form> FORM = EnumProperty.of("form", Form.class);
    static final EnumProperty<Cross> CROSS = EnumProperty.of("cross", Cross.class);

    private static final double PUSH = 0.03, TOP = 3 / 16.0;
    private static final int STEPS = 8;
    private static final Map<Slope, Map<Direction, VoxelShape>> SHAPES = new EnumMap<>(Slope.class);

    static {
        for (Slope slope : Slope.values()) {
            Map<Direction, VoxelShape> byFacing = new EnumMap<>(Direction.class);
            for (Direction facing : Direction.Type.HORIZONTAL) byFacing.put(facing, stairs(slope, facing));
            SHAPES.put(slope, byFacing);
        }
    }

    /** Ступенчатая форма: лента едет на север, потом поворачивается к нужной стороне. */
    private static VoxelShape stairs(Slope slope, Direction facing) {
        VoxelShape shape = VoxelShapes.empty();
        int n = slope == Slope.FLAT ? 1 : STEPS;
        for (int k = 0; k < n; k++) {
            double z0 = 16 - 16.0 * (k + 1) / n, z1 = 16 - 16.0 * k / n;
            double top = 3 + 16 * (slope.from + (slope.to - slope.from) * (k + 1) / n);
            double x0 = 0, x1 = 16, a = z0, b = z1;
            switch (facing) {
                case EAST -> { x0 = 16 - z1; x1 = 16 - z0; a = 0; b = 16; }
                case SOUTH -> { a = 16 - z1; b = 16 - z0; }
                case WEST -> { x0 = z0; x1 = z1; a = 0; b = 16; }
                default -> { }
            }
            shape = VoxelShapes.union(shape, Block.createCuboidShape(x0, 0, a, x1, top, b));
        }
        return shape;
    }

    Conveyor(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(BACK, true).with(LEFT, false)
            .with(RIGHT, false).with(SLOPE, Slope.FLAT).with(FORM, Form.LINE).with(CROSS, Cross.NONE));
    }

    @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, BACK, LEFT, RIGHT, SLOPE, FORM, CROSS);
    }

    private static VoxelShape shapeOf(BlockState state) { return SHAPES.get(state.get(SLOPE)).get(state.get(FACING)); }

    @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return shapeOf(state);
    }

    /** Предметы по уклону «плывут» сами, без ступенек; живые ходят по ступенькам. */
    @Override protected VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        if (state.get(SLOPE) != Slope.FLAT && context instanceof EntityShapeContext entityContext) {
            Entity entity = entityContext.getEntity();
            if (entity != null && !(entity instanceof LivingEntity)) return VoxelShapes.empty();
        }
        return shapeOf(state);
    }

    /** Лента сбоку/сзади, которая везёт к нам: на том же уровне или снизу по подъёму. */
    private static boolean feeds(BlockView world, BlockPos pos, Direction side) {
        BlockState same = world.getBlockState(pos.offset(side));
        if (same.getBlock() instanceof Conveyor && same.get(FACING) == side.getOpposite() && same.get(SLOPE).to == 0) return true;
        BlockState low = world.getBlockState(pos.offset(side).down());
        return low.getBlock() instanceof Conveyor && low.get(FACING) == side.getOpposite() && low.get(SLOPE).to == 1;
    }

    private static boolean flows(BlockView world, BlockPos pos, Direction dir) {
        BlockState other = world.getBlockState(pos);
        return other.getBlock() instanceof Conveyor && other.get(FACING) == dir;
    }

    static BlockState shaped(BlockView world, BlockPos pos, BlockState state) {
        Direction facing = state.get(FACING);
        if (state.get(SLOPE) != Slope.FLAT) {
            return state.with(BACK, true).with(LEFT, false).with(RIGHT, false).with(FORM, Form.LINE).with(CROSS, Cross.NONE);
        }
        Direction rightSide = facing.rotateYClockwise(), leftSide = facing.rotateYCounterclockwise();
        boolean back = feeds(world, pos, facing.getOpposite()), left = feeds(world, pos, leftSide),
            right = feeds(world, pos, rightSide);
        BlockState ahead = world.getBlockState(pos.offset(facing));
        boolean continues = ahead.getBlock() instanceof Conveyor && ahead.get(FACING) != facing.getOpposite();
        Cross cross = Cross.NONE;
        if (back && continues) {
            if (left && flows(world, pos.offset(rightSide), rightSide)) cross = Cross.LR;
            else if (right && flows(world, pos.offset(leftSide), leftSide)) cross = Cross.RL;
        }
        Form form = Form.LINE;
        if (cross == Cross.NONE && !back && left != right) form = left ? Form.CURVE_LEFT : Form.CURVE_RIGHT;
        return state.with(BACK, back || (!left && !right)).with(LEFT, left).with(RIGHT, right).with(FORM, form)
            .with(CROSS, cross);
    }

    @Override public BlockState getPlacementState(ItemPlacementContext context) {
        return shaped(context.getWorld(), context.getBlockPos(),
            getDefaultState().with(FACING, context.getHorizontalPlayerFacing()));
    }

    @Override protected BlockState getStateForNeighborUpdate(BlockState state, Direction direction,
            BlockState neighborState, WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        return shaped(world, pos, state);
    }

    /** Подъём заканчивается на этаж выше: ленту впереди-сверху надо предупредить (она соседка только по диагонали). */
    @Override protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        if (state.get(SLOPE).to == 1) {
            BlockPos target = pos.offset(state.get(FACING)).up();
            BlockState other = world.getBlockState(target);
            if (other.getBlock() instanceof Conveyor) {
                BlockState updated = shaped(world, target, other);
                if (updated != other) world.setBlockState(target, updated, Block.NOTIFY_ALL);
            }
        }
    }

    @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
            BlockHitResult hit) {
        if (!player.getMainHandStack().isEmpty()) return ActionResult.PASS;
        if (!world.isClient) {
            BlockState changed = player.isSneaking() ? state.with(SLOPE, state.get(SLOPE).next())
                : state.with(FACING, state.get(FACING).rotateYClockwise());
            world.setBlockState(pos, shaped(world, pos, changed), Block.NOTIFY_ALL);
        }
        return ActionResult.SUCCESS;
    }

    private static double[] toLocal(Direction facing, double dx, double dz) {
        return switch (facing) {
            case EAST -> new double[] {dz, -dx};
            case SOUTH -> new double[] {-dx, -dz};
            case WEST -> new double[] {-dz, dx};
            default -> new double[] {dx, dz};
        };
    }

    private static double[] toWorld(Direction facing, double lx, double lz) {
        return switch (facing) {
            case EAST -> new double[] {-lz, lx};
            case SOUTH -> new double[] {-lx, -lz};
            case WEST -> new double[] {lz, -lx};
            default -> new double[] {lx, lz};
        };
    }

    static java.util.function.Consumer<String> debug;

    private static double clamp(double value, double limit) { return Math.max(-limit, Math.min(limit, value)); }

    @Override protected void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
        boolean player = entity instanceof PlayerEntity;
        if (player == !world.isClient) return;              // игрока двигает его клиент, остальных — сервер
        if (player && entity.isSneaking()) return;
        if (entity.hasVehicle()) return;
        Direction facing = state.get(FACING);
        Slope slope = state.get(SLOPE);
        double[] local = toLocal(facing, entity.getX() - pos.getX() - 0.5, entity.getZ() - pos.getZ() - 0.5);
        double lx = local[0], lz = local[1];
        double progress = Math.max(0, Math.min(1, 0.5 - lz));
        double ahead = Math.min(1, progress + 0.15);    // передний край предмета не должен упереться в следующий блок
        double surface = pos.getY() + TOP + slope.from + (slope.to - slope.from) * (slope.to > slope.from ? ahead : progress);
        if (entity.getY() > surface + 0.4) return;
        if (slope != Slope.FLAT && !(entity instanceof LivingEntity) && entity.getY() < surface + 0.15) {
            entity.setPosition(entity.getX(), surface, entity.getZ());
            Vec3d v = entity.getVelocity();
            entity.setVelocity(v.x, 0, v.z);
            entity.setOnGround(true);
        }
        double pushX = 0, pushZ = 0;                         // в системе ленты: x вправо, z назад
        Form form = state.get(FORM);
        Cross cross = state.get(CROSS);
        if (form != Form.LINE) {
            double cx = form == Form.CURVE_LEFT ? -0.5 : 0.5;
            double rx = lx - cx, rz = lz + 0.5, r = Math.max(0.05, Math.hypot(rx, rz));
            double tx = form == Form.CURVE_LEFT ? rz / r : -rz / r, tz = form == Form.CURVE_LEFT ? -rx / r : rx / r;
            double fix = clamp((0.5 - r) * 0.08, 0.03);
            pushX = tx * PUSH + rx / r * fix;
            pushZ = tz * PUSH + rz / r * fix;
        } else if (cross != Cross.NONE) {
            Vec3d v = entity.getVelocity();
            double[] speed = toLocal(facing, v.x, v.z);
            if (Math.abs(speed[0]) > Math.abs(speed[1]) + 0.005) {
                pushX = (cross == Cross.LR ? 1 : -1) * PUSH;
                pushZ = clamp(-lz * 0.05, 0.02);
            } else {
                pushZ = -PUSH;
                pushX = clamp(-lx * 0.05, 0.02);
            }
        } else {
            pushZ = -PUSH;
            pushX = clamp(-lx * 0.05, 0.02);
        }
        double[] world2 = toWorld(facing, pushX, pushZ);
        if (debug != null && cross != Cross.NONE) debug.accept(pos.toShortString() + " f=" + facing + " cross=" + cross + " lx=" + lx + " lz=" + lz + " push=" + pushX + "," + pushZ + " world=" + world2[0] + "," + world2[1] + " v=" + entity.getVelocity());
        entity.addVelocity(world2[0], 0, world2[1]);
        if (!player) entity.velocityModified = true;
    }
}
