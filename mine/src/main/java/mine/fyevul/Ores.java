package mine.fyevul;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.WorldAccess;

/** Руда карьера: после добычи на её месте булыжник, через 10 секунд снова руда. */
final class Ores {
    static final int REGROW_TICKS = 200;

    static final class Ore extends Block {
        Block spent;

        Ore(Settings settings) { super(settings); }

        /** Вызывается, когда блок сломал игрок (и в выживании, и в креативе). */
        @Override public void onBroken(WorldAccess world, BlockPos pos, BlockState state) {
            if (world instanceof ServerWorld server) {
                server.setBlockState(pos, spent.getDefaultState());
                server.scheduleBlockTick(pos, spent, REGROW_TICKS);
            }
        }
    }

    /** Выработанное место: выглядит как булыжник, в выживании не ломается. */
    static final class Spent extends Block {
        private final Block ore;

        Spent(Block ore, Settings settings) {
            super(settings);
            this.ore = ore;
        }

        @Override protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
            world.setBlockState(pos, ore.getDefaultState());
        }
    }
}
