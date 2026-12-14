package mine.fyevul;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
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
        for (Quarry.Type type : Quarry.Type.values()) {
            BlockPos origin = at.add(300 * type.ordinal(), 0, 0);
            var job = new Quarry.Job(w, origin, Direction.SOUTH, type, null);
            long started = System.currentTimeMillis();
            while (!job.step(Long.MAX_VALUE)) { }
            System.out.println("SMOKE quarry ms=" + (System.currentTimeMillis() - started));
            int ores = 0;
            for (BlockPos p : BlockPos.iterate(origin.add(-90, -46, 0), origin.add(90, -10, 150))) {
                if (w.getBlockState(p).isOf(type == Quarry.Type.COAL ? Mine.COAL_ORE : type == Quarry.Type.IRON ? Mine.IRON_ORE : Mine.BAUXITE_ORE)) ores++;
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
                    BlockPos head = origin.add(u, (int) Math.ceil(surface), v);
                    ctx.assertTrue(w.getBlockState(head).isAir() && w.getBlockState(head.up()).isAir(),
                        "blocked road at " + theta + " " + w.getBlockState(head));
                }
            }
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
    public void regrow(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos a = ctx.getAbsolutePos(new BlockPos(1, 2, 1)), b = a.east(3);
        w.setBlockState(a, Mine.COAL_ORE.getDefaultState());
        w.setBlockState(b, Mine.IRON_ORE.getDefaultState());
        ServerPlayerEntity player = FakePlayer.get(w);
        player.interactionManager.changeGameMode(GameMode.CREATIVE);
        player.setPosition(a.getX(), a.getY() + 1, a.getZ());
        player.interactionManager.tryBreakBlock(a);
        ctx.assertTrue(w.getBlockState(a).isOf(Mine.COAL_ORE.spent), "creative " + w.getBlockState(a));
        player.interactionManager.changeGameMode(GameMode.SURVIVAL);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.interactionManager.tryBreakBlock(b);
        ctx.assertTrue(w.getBlockState(b).isOf(Mine.IRON_ORE.spent), "survival " + w.getBlockState(b));
        ctx.assertTrue(w.getBlockState(b).getHardness(w, b) < 0, "spent rock is breakable");
        int drops = w.getEntitiesByClass(ItemEntity.class, new Box(b).expand(2),
            e -> e.getStack().isOf(Items.RAW_IRON)).size();
        ctx.assertTrue(drops > 0, "no raw iron dropped");
        ctx.runAtTick(150, () -> ctx.assertTrue(w.getBlockState(b).isOf(Mine.IRON_ORE.spent), "regrew early"));
        ctx.runAtTick(230, () -> {
            ctx.assertTrue(w.getBlockState(a).isOf(Mine.COAL_ORE) && w.getBlockState(b).isOf(Mine.IRON_ORE),
                "no regrowth " + w.getBlockState(a) + " " + w.getBlockState(b));
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
    public void furnace(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos ground = ctx.getAbsolutePos(BlockPos.ORIGIN).add(-600, 0, -600).withY(100);
        w.getChunk(ground);
        ctx.assertTrue(Furnace.build(w, ground, Direction.SOUTH, Mine.FURNACE), "build");
        ctx.assertTrue(!Furnace.build(w, ground, Direction.SOUTH, Mine.FURNACE), "built over itself");
        BlockPos panel = ground.up();
        ctx.assertTrue(w.getBlockState(panel).isOf(Mine.FURNACE), "panel");
        w.setChunkForced(panel.getX() >> 4, panel.getZ() >> 4, true);
        var entity = (Furnace.Entity) w.getBlockEntity(panel);
        entity.items.setStack(0, new ItemStack(Items.RAW_IRON, 2));
        entity.items.setStack(1, new ItemStack(Items.COAL, 3));
        for (int i = 0; i < 200; i++) entity.tick();
        ItemStack out = entity.items.getStack(2);
        ctx.assertTrue(out.isOf(Mine.STEEL) && out.getCount() == 2, "steel " + out);
        ctx.assertTrue(entity.items.getStack(0).isEmpty() && entity.items.getStack(1).getCount() == 1, "inputs");
        BlockPos far = ground.add(-200, 0, 0);
        w.getChunk(far);
        ctx.assertTrue(Furnace.build(w, far, Direction.SOUTH, Mine.ALU_FURNACE), "build aluminium");
        var alu = (Furnace.Entity) w.getBlockEntity(far.up());
        alu.items.setStack(0, new ItemStack(Items.RAW_IRON));
        alu.items.setStack(1, new ItemStack(Items.COAL, 2));
        for (int i = 0; i < 90; i++) alu.tick();
        ctx.assertTrue(alu.items.getStack(2).isEmpty(), "aluminium furnace took iron");
        alu.items.setStack(0, new ItemStack(Mine.RAW_BAUXITE));
        for (int i = 0; i < 90; i++) alu.tick();
        ctx.assertTrue(alu.items.getStack(2).isOf(Mine.ALUMINIUM), "aluminium");
        ServerPlayerEntity player = FakePlayer.get(w);
        player.interactionManager.changeGameMode(GameMode.CREATIVE);
        player.setPosition(panel.getX(), panel.getY(), panel.getZ() - 2);
        player.interactionManager.tryBreakBlock(panel);
        ctx.assertTrue(w.getBlockState(ground.south(10).up(3)).isAir(), "structure not removed");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
    public void mills(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos base = ctx.getAbsolutePos(BlockPos.ORIGIN).add(-900, 0, 900).withY(100);
        for (var core : new Furnace.Core[] {Mine.SHEET_MILL, Mine.ROD_MILL}) {
            BlockPos ground = base.add(core == Mine.ROD_MILL ? 100 : 0, 0, 0);
            w.getChunk(ground);
            ctx.assertTrue(Furnace.build(w, ground, Direction.SOUTH, core), "build " + core);
            var mill = (Furnace.Entity) w.getBlockEntity(ground.up());
            boolean rods = core == Mine.ROD_MILL;
            for (var metal : new net.minecraft.item.Item[] {Mine.STEEL, Mine.ALUMINIUM}) {
                mill.items.setStack(2, ItemStack.EMPTY);
                mill.items.setStack(0, new ItemStack(metal, 2));
                for (int i = 0; i < 200; i++) mill.tick();
                var want = metal == Mine.STEEL ? (rods ? Mine.STEEL_ROD : Mine.STEEL_SHEET)
                    : rods ? Mine.ALUMINIUM_ROD : Mine.ALUMINIUM_SHEET;
                ItemStack out = mill.items.getStack(2);
                ctx.assertTrue(out.isOf(want) && out.getCount() == (rods ? 4 : 2), "mill " + out);
                ctx.assertTrue(mill.items.getStack(0).isEmpty(), "ingots left");
            }
        }
        ctx.complete();
    }
}
