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
        Pipes.PipeBlock oil = Oil.PIPES[0], diesel = Oil.PIPES[Fluid.DIESEL.ordinal() - 1];
        w.setBlockState(a, Oil.TANK.getDefaultState());
        w.setBlockState(a.east(1), oil.getDefaultState());
        w.setBlockState(a.east(2), oil.getDefaultState());
        w.setBlockState(a.east(3), Oil.MACHINES[1].getDefaultState());
        w.setBlockState(a.east(4), diesel.getDefaultState());
        w.setBlockState(a.east(5), Oil.TANK.getDefaultState());
        w.setBlockState(a.east(2).south(), Oil.MACHINES[3].getDefaultState()); // второй станок на той же трубе
        Big.TankEntity raw = (Big.TankEntity) w.getBlockEntity(a);
        Big.TankEntity product = (Big.TankEntity) w.getBlockEntity(a.east(5));
        var machine = (MachineEntity) w.getBlockEntity(a.east(3));
        var second = (MachineEntity) w.getBlockEntity(a.east(2).south());
        raw.accept(Fluid.OIL, 1200);
        for (int i = 0; i < 6; i++) raw.supply();
        ctx.assertTrue(machine.oil == 600 && second.oil == 600, "split " + machine.oil + " " + second.oil);
        raw.accept(Fluid.OIL, 1200);
        for (int i = 0; i < 6; i++) raw.supply();
        ctx.assertTrue(!Pipes.connects(oil.getDefaultState(), Fluid.DIESEL), "pipe kinds mix");
        ctx.assertTrue(Pipes.push(w, a.east(3), Fluid.KEROSENE, 100, 1) == 0, "wrong pipe carried kerosene");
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
        w.setBlockState(at.south(), Oil.PIPES[0].getDefaultState());
        w.setBlockState(at.south(2), Oil.TANK.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH));
        Big.WellEntity well = (Big.WellEntity) w.getBlockEntity(at);
        well.pump();
        well.pump();
        Big.TankEntity tank = (Big.TankEntity) w.getBlockEntity(at.south(2));
        ctx.assertTrue(tank.fluid == Fluid.OIL && tank.amount >= 200, "tank " + tank.amount);
        w.removeBlock(at.south(), false);
        well.pump();
        ctx.assertTrue(well.stored >= 100, "reservoir " + well.stored);
        var cells = Big.cells(Big.WELL, Direction.NORTH);
        BlockPos part = at.add(cells.get(cells.size() - 1)); // клетка резервуара
        ctx.assertTrue(w.getBlockState(part).isOf(Oil.PART), "no parts");
        w.removeBlock(part, false);
        ctx.assertTrue(w.getBlockState(at).isAir(), "core not removed");
        for (BlockPos cell : cells) {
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
            ctx.assertTrue(w.getBlockState(at.add(-118, 3, 30)).isOf(net.minecraft.block.Blocks.BRICKS), "no hall wall");
            ctx.assertTrue(w.getBlockState(at.add(-105, 49, 180)).isOf(Oil.CHIMNEY), "no chimney");
            ctx.assertTrue(w.getBlockState(at.add(23, 1, 16)).isOf(net.minecraft.block.Blocks.STONE_BRICK_STAIRS), "no stairs");
            ctx.assertTrue(w.getBlockState(at.add(Refinery.machineU(0), 1, 49)).get(Properties.SOUTH), "pipe not joined");
            for (int x = -10; x <= 1; x++) {
                for (int z = 0; z <= 7; z++) w.getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z);
            }
            Big.TankEntity raw = (Big.TankEntity) w.getBlockEntity(at.add(-108, 1, 30));
            raw.accept(Fluid.OIL, 2000);
            for (int i = 0; i < 10; i++) raw.supply();
            ctx.assertTrue(Pipes.push(w, at.add(-108, 1, 13), Fluid.OIL, 500, 0) == 500, "inlet");
            for (int i = 0; i < 5; i++) {
                BlockPos core = at.add(Refinery.machineU(i), 1, Refinery.MACHINE_V);
                var machine = (MachineEntity) w.getBlockEntity(core);
                ctx.assertTrue(machine != null && machine.oil == 500, "machine " + i + " oil " + (machine == null ? -1 : machine.oil));
                for (BlockPos cell : Big.cells(Big.MACHINE + i, Direction.SOUTH)) {
                    ctx.assertTrue(w.getBlockState(core.add(cell)).isOf(Oil.PART), "machine " + i + " part");
                }
                ctx.assertTrue(Pipes.push(w, core, machine.product, 100, 1) == 100, "no output pipe " + i);
                var out = (Big.TankEntity) w.getBlockEntity(at.add(Refinery.machineU(i) + 4, 1, 66));
                ctx.assertTrue(out.fluid == machine.product, "tank " + i + " " + out.fluid);
            }
            System.out.println("SMOKE refinery ms=" + (System.currentTimeMillis() - began));
        });
    }
}
