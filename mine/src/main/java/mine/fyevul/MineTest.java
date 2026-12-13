package mine.fyevul;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class MineTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
    public void quarry(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos at = ctx.getAbsolutePos(BlockPos.ORIGIN).add(1000, 0, 1000).withY(100);
        for (boolean iron : new boolean[] {false, true}) {
            BlockPos origin = at.add(iron ? 300 : 0, 0, 0);
            var job = new Quarry.Job(w, origin, Direction.SOUTH, iron, null);
            long started = System.currentTimeMillis();
            while (!job.step(Long.MAX_VALUE)) { }
            System.out.println("SMOKE quarry ms=" + (System.currentTimeMillis() - started));
            int ores = 0;
            for (BlockPos p : BlockPos.iterate(origin.add(-90, -46, 0), origin.add(90, -10, 150))) {
                if (w.getBlockState(p).isOf(iron ? Blocks.IRON_ORE : Blocks.COAL_ORE)) ores++;
            }
            ctx.assertTrue(ores > 2000, "ores " + ores);
            BlockPos bottom = origin.add(18, -45, Quarry.CV);
            ctx.assertTrue(!w.getBlockState(bottom).isAir() && w.getBlockState(bottom.up()).isAir(), "bottom");
            ctx.assertTrue(w.getBlockState(origin.add(0, -45, Quarry.CV)).isOf(Blocks.WATER), "pool");
            // съезд: от края до дна без ступенек выше полублока
            double last = 101;
            for (double theta = 0; theta <= Quarry.TURNS; theta += 0.004) {
                double[] r = Quarry.road(theta);
                int u = (int) Math.round(r[0]), v = (int) Math.round(r[1]);
                Quarry.Column c = Quarry.column(u, v);
                double surface = 1 - c.halves() / 2.0;
                if (theta == 0) last = surface;
                ctx.assertTrue(Math.abs(surface - last) <= 0.5, "step " + surface + " after " + last + " at " + theta);
                last = surface;
                boolean vehicle = false;
                for (double park : new double[] {Math.PI / 2, Math.PI, 2 * Math.PI, 2.5 * Math.PI}) {
                    vehicle |= Math.abs(theta - park) < 0.2;
                }
                if (!vehicle) {
                    BlockPos head = origin.add(-u, (int) Math.ceil(surface), v);
                    ctx.assertTrue(w.getBlockState(head).isAir() && w.getBlockState(head.up()).isAir(),
                        "blocked road at " + theta + " " + w.getBlockState(head));
                }
            }
        }
        ctx.complete();
    }
}
