package oil.fyevul;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** Дымовая труба: ставится столбиком, дымит верхний блок. */
final class ChimneyBlock extends Block implements BlockEntityProvider {
    ChimneyBlock(Settings settings) { super(settings); }

    @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                                                   ShapeContext context) {
        return Block.createCuboidShape(2, 0, 2, 14, 16, 14);
    }

    @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new ChimneyEntity(pos, state);
    }

    static int puffs; // для проверки

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                                                                           BlockEntityType<T> type) {
        if (!world.isClient) return null;
        return (w, pos, current, entity) -> {
            if (w.getTime() % 4 != 0 || w.getBlockState(pos.up()).isOf(this)) return;
            puffs++;
            w.addImportantParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true,
                pos.getX() + 0.3 + w.random.nextDouble() * 0.4, pos.getY() + 1.1,
                pos.getZ() + 0.3 + w.random.nextDouble() * 0.4, 0.004, 0.08, 0.004);
        };
    }

    static final class ChimneyEntity extends BlockEntity {
        ChimneyEntity(BlockPos pos, BlockState state) { super(Oil.CHIMNEY_ENTITY, pos, state); }
    }
}
