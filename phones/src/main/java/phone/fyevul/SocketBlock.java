package phone.fyevul;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

public final class SocketBlock extends Block implements BlockEntityProvider {
    static final BooleanProperty CHARGER = BooleanProperty.of("charger");
    static final BooleanProperty CABLE = BooleanProperty.of("cable");
    public static final MapCodec<SocketBlock> CODEC = createCodec(SocketBlock::new);

    SocketBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState()
            .with(Properties.HORIZONTAL_FACING, Direction.NORTH)
            .with(CHARGER, false).with(CABLE, false));
    }

    @Override protected MapCodec<? extends Block> getCodec() { return CODEC; }

    @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(Properties.HORIZONTAL_FACING, CHARGER, CABLE);
    }

    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction side = ctx.getSide();
        Direction facing = side.getAxis().isHorizontal()
            ? side : ctx.getHorizontalPlayerFacing().getOpposite();
        return getDefaultState().with(Properties.HORIZONTAL_FACING, facing);
    }

    /** Прямоугольник, заданный для розетки, смотрящей на север. */
    private static VoxelShape box(Direction facing, double x0, double y0, double z0,
                                  double x1, double y1, double z1) {
        return switch (facing) {
            case SOUTH -> Block.createCuboidShape(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case EAST -> Block.createCuboidShape(16 - z1, y0, x0, 16 - z0, y1, x1);
            case WEST -> Block.createCuboidShape(z0, y0, 16 - x1, z1, y1, 16 - x0);
            default -> Block.createCuboidShape(x0, y0, z0, x1, y1, z1);
        };
    }

    @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                                                   ShapeContext context) {
        Direction facing = state.get(Properties.HORIZONTAL_FACING);
        VoxelShape plate = box(facing, 4, 4, 14, 12, 12, 16);
        return state.get(CHARGER)
            ? VoxelShapes.union(plate, box(facing, 5.5, 5.5, 10, 10.5, 10.5, 14)) : plate;
    }

    private static void say(PlayerEntity player, String message) {
        player.sendMessage(Text.literal(message), true);
    }

    @Override protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world,
            BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (stack.isOf(Phones.CHARGER)) {
            if (!world.isClient) {
                if (state.get(CHARGER)) {
                    say(player, "Блок зарядки уже вставлен.");
                } else {
                    stack.decrement(1);
                    world.setBlockState(pos, state.with(CHARGER, true));
                    say(player, "Теперь нажми ПКМ кабелем.");
                }
            }
            return ItemActionResult.success(world.isClient);
        }
        if (stack.isOf(Phones.CABLE)) {
            if (!world.isClient) {
                if (!state.get(CHARGER)) {
                    say(player, "Сначала вставь блок зарядки.");
                } else if (state.get(CABLE)) {
                    say(player, "Кабель уже вставлен.");
                } else if (world.getBlockEntity(pos) instanceof SocketEntity socket) {
                    stack.decrement(1);
                    world.setBlockState(pos, state.with(CABLE, true));
                    socket.hold(player.getUuid());
                    say(player, "Возьми телефон и нажми ПКМ, чтобы подключить.");
                }
            }
            return ItemActionResult.success(world.isClient);
        }
        if (stack.getItem() instanceof PhoneItem && !world.isClient
            && player instanceof ServerPlayerEntity server
            && world.getBlockEntity(pos) instanceof SocketEntity socket
            && socket.plug(server, stack)) {
            return ItemActionResult.SUCCESS;
        }
        return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Пустой рукой: сначала вынимается кабель, потом блок зарядки. */
    @Override protected ActionResult onUse(BlockState state, World world, BlockPos pos,
                                           PlayerEntity player, BlockHitResult hit) {
        if (!player.getMainHandStack().isEmpty() || !state.get(CHARGER)) return ActionResult.PASS;
        if (!world.isClient) {
            if (state.get(CABLE) && world.getBlockEntity(pos) instanceof SocketEntity socket) {
                socket.release();
                world.setBlockState(pos, state.with(CABLE, false));
                player.getInventory().offerOrDrop(new ItemStack(Phones.CABLE));
            } else {
                world.setBlockState(pos, state.with(CHARGER, false).with(CABLE, false));
                player.getInventory().offerOrDrop(new ItemStack(Phones.CHARGER));
            }
        }
        return ActionResult.success(world.isClient);
    }

    @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos,
                                             BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (state.get(CHARGER)) drop(world, pos, new ItemStack(Phones.CHARGER));
            if (state.get(CABLE)) drop(world, pos, new ItemStack(Phones.CABLE));
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    private static void drop(World world, BlockPos pos, ItemStack stack) {
        ItemScatterer.spawn(world, pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new SocketEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world,
            BlockState state, BlockEntityType<T> type) {
        if (world.isClient || type != Phones.SOCKET_ENTITY) return null;
        return (w, pos, current, entity) -> SocketEntity.tick(w, pos, current, (SocketEntity) entity);
    }
}
