package oil.fyevul;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class OilTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "refine")
    public void refine(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos a = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        w.setBlockState(a, Oil.TANK.getDefaultState());
        w.setBlockState(a.east(1), Oil.PIPE.getDefaultState());
        w.setBlockState(a.east(2), Oil.PIPE.getDefaultState());
        w.setBlockState(a.east(3), Oil.MACHINES[1].getDefaultState());
        w.setBlockState(a.east(4), Oil.PIPE.getDefaultState());
        w.setBlockState(a.east(5), Oil.TANK.getDefaultState());
        Big.TankEntity raw = (Big.TankEntity) w.getBlockEntity(a);
        Big.TankEntity product = (Big.TankEntity) w.getBlockEntity(a.east(5));
        var machine = (MachineBlock.MachineEntity) w.getBlockEntity(a.east(3));
        raw.accept(Fluid.OIL, 1200);
        for (int i = 0; i < 6; i++) raw.supply();
        ctx.assertTrue(machine.oil == 1200, "oil in machine " + machine.oil);
        ctx.assertTrue(machine.start(), "start");
        Cooking c = machine.cooking;
        while (c.state == Cooking.COOKING) {
            int want = Math.round((Cooking.TARGET[c.kind] - 20 - c.offset) / 50f);
            c.burner(Integer.signum(want - c.burner));
            if (c.pressure > 60) c.valve();
            machine.tick();
        }
        ctx.assertTrue(c.state == Cooking.DONE, "cooking state " + c.state + " progress " + c.progress);
        ctx.runAtTick(45, () -> {
            ctx.assertTrue(product.fluid == Fluid.DIESEL && product.amount > 0, "product " + product.fluid);
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "well")
    public void well(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        Deposits.Deposit d = Deposits.nearest(w, BlockPos.ORIGIN);
        ctx.assertTrue(d != null, "no deposit");
        BlockPos at = new BlockPos(d.x(), ctx.getAbsolutePos(BlockPos.ORIGIN).getY() + 5, d.z());
        w.setBlockState(at, Oil.WELL.getDefaultState());
        Oil.WELL.onPlaced(w, at, Oil.WELL.getDefaultState(), null, net.minecraft.item.ItemStack.EMPTY);
        w.setBlockState(at.south(), Oil.PIPE.getDefaultState());
        w.setBlockState(at.south(2), Oil.TANK.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH));
        Big.WellEntity well = (Big.WellEntity) w.getBlockEntity(at);
        int before = Deposits.get(w).left(d);
        well.pump();
        well.pump();
        Big.TankEntity tank = (Big.TankEntity) w.getBlockEntity(at.south(2));
        ctx.assertTrue(tank.fluid == Fluid.OIL && tank.amount >= 200, "tank " + tank.amount);
        ctx.assertTrue(Deposits.get(w).left(d) < before, "deposit not used");
        BlockPos part = at.add(Big.cells(Big.WELL, Direction.NORTH).get(0));
        ctx.assertTrue(w.getBlockState(part).isOf(Oil.PART), "no parts");
        w.removeBlock(part, false);
        ctx.assertTrue(w.getBlockState(at).isAir(), "core not removed");
        for (BlockPos cell : Big.cells(Big.WELL, Direction.NORTH)) {
            ctx.assertTrue(!w.getBlockState(at.add(cell)).isOf(Oil.PART), "part left");
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "plant", tickLimit = 6000)
    public void refinery(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos at = new BlockPos(3000, ctx.getAbsolutePos(BlockPos.ORIGIN).getY() - 2, 3000);
        long began = System.currentTimeMillis();
        Refinery.start(w, at, Direction.SOUTH, null);
        ctx.addInstantFinalTask(() -> {
            ctx.assertTrue(!Refinery.building(), "still building");
            // смотрит на юг: u растёт на восток, v — на юг
            ctx.assertTrue(w.getBlockState(at.add(-115, 3, 30)).isOf(net.minecraft.block.Blocks.BRICKS), "no hall wall");
            ctx.assertTrue(w.getBlockState(at.add(60, 49, 190)).isOf(Oil.CHIMNEY), "no chimney");
            ctx.assertTrue(w.getBlockState(at.add(-60, 5, 60)).isAir(), "hall not empty");
            System.out.println("SMOKE refinery ms=" + (System.currentTimeMillis() - began));
        });
    }
}
