package rail.fyevul;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/**
 * Невидимое основание под путём: низкий блок высотой h/16, по которому ходят и ездят.
 * Рисует путь сам участок (TrackEntity), блок отвечает только за твёрдость и за то, что место занято.
 */
final class BedBlock extends Block {
    static final IntProperty H = IntProperty.of("h", 1, 16);
    private static final VoxelShape[] SHAPES = new VoxelShape[17];

    static {
        for (int h = 1; h <= 16; h++) SHAPES[h] = Block.createCuboidShape(0, 0, 0, 16, h, 16);
    }

    BedBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(H, 4));
    }

    @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(H);
    }

    @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPES[state.get(H)];
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPES[state.get(H)];
    }

    @Override protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.INVISIBLE;
    }

    @Override protected float getAmbientOcclusionLightLevel(BlockState state, BlockView world, BlockPos pos) {
        return 1.0f;
    }
}
