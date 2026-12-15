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
            ctx.assertTrue(w.getBlockState(at.add(-72, 3, 30)).isOf(net.minecraft.block.Blocks.BRICKS), "no hall wall");
            ctx.assertTrue(w.getBlockState(at.add(-58, 46, 134)).isOf(Oil.CHIMNEY), "no chimney");
            ctx.assertTrue(w.getBlockState(at.add(19, 1, 34)).isOf(net.minecraft.block.Blocks.STONE_BRICK_STAIRS), "no stairs");
            ctx.assertTrue(w.getBlockState(at.add(16, 1, 43)).isOf(net.minecraft.block.Blocks.DARK_OAK_DOOR), "no door");
            ctx.assertTrue(w.getBlockState(at.add(0, 0, 30)).isOf(Oil.ASPHALT), "no road");
            ctx.assertTrue(w.getBlockState(at.add(Refinery.machineU(0), 1, Refinery.MACHINE_V - 1)).get(Properties.SOUTH), "pipe not joined");
            sealed(ctx, w, at, 20, 13, 88, 9, 9, 9);      // шар
            sealed(ctx, w, at, -44, 16, 86, 25, 10, 10);  // лежачая цистерна
            sealed(ctx, w, at, 25, 5, 119, 12, 11, 12);   // низкий резервуар
            sealed(ctx, w, at, -62, 20, 110, 5, 21, 5);   // колонна
            for (int x = -5; x <= 0; x++) {
                for (int z = 0; z <= 4; z++) w.getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z);
            }
            Big.TankEntity raw = (Big.TankEntity) w.getBlockEntity(at.add(-68, 1, 16));
            raw.accept(Fluid.OIL, 2000);
            for (int i = 0; i < 10; i++) raw.supply();
            ctx.assertTrue(Pipes.push(w, at.add(-71, 1, 5), Fluid.OIL, 500, 0) == 500, "inlet");
            for (int i = 0; i < 5; i++) {
                BlockPos core = at.add(Refinery.machineU(i), 1, Refinery.MACHINE_V);
                var machine = (MachineEntity) w.getBlockEntity(core);
                ctx.assertTrue(machine != null && machine.oil == 500, "machine " + i + " oil " + (machine == null ? -1 : machine.oil));
                for (BlockPos cell : Big.cells(Big.MACHINE + i, Direction.SOUTH)) {
                    ctx.assertTrue(w.getBlockState(core.add(cell)).isOf(Oil.PART), "machine " + i + " part");
                }
                ctx.assertTrue(Pipes.push(w, core, machine.product, 100, 1) == 100, "no output pipe " + i);
                var out = (Big.TankEntity) w.getBlockEntity(at.add(Refinery.machineU(i) + 4, 1, Refinery.TANK_V));
                ctx.assertTrue(out.fluid == machine.product, "tank " + i + " " + out.fluid);
            }
            System.out.println("SMOKE refinery ms=" + (System.currentTimeMillis() - began));
        });
    }

    /** Из середины ёмкости по воздуху нельзя выбраться за её пределы. */
    private static void sealed(TestContext ctx, ServerWorld w, BlockPos origin, int u, int h, int v,
                               int du, int dh, int dv) {
        BlockPos center = origin.add(u, h, v);
        var seen = new java.util.HashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>();
        ctx.assertTrue(w.getBlockState(center).isAir(), "solid center " + u + " " + v);
        queue.add(center);
        seen.add(center);
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            ctx.assertTrue(Math.abs(at.getX() - center.getX()) <= du && Math.abs(at.getY() - center.getY()) <= dh
                && Math.abs(at.getZ() - center.getZ()) <= dv, "gap in tank " + u + " " + v);
            for (Direction side : Direction.values()) {
                BlockPos next = at.offset(side);
                if (w.getBlockState(next).isAir() && seen.add(next)) queue.add(next);
            }
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "paint")
    public void paintAndBlocks(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos a = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
        w.setBlockState(a, Oil.ASPHALT.getDefaultState());
        var player = ctx.createMockPlayer(net.minecraft.world.GameMode.SURVIVAL);
        var can = new net.minecraft.item.ItemStack(Oil.PAINT_CAN);
        var hand = net.minecraft.util.Hand.MAIN_HAND;
        var hit = new net.minecraft.util.hit.BlockHitResult(a.toCenterPos(), Direction.UP, a, false);
        player.setStackInHand(hand, can);
        player.getInventory().setStack(5, new net.minecraft.item.ItemStack(net.minecraft.item.Items.WHITE_DYE, 2));
        Oil.PAINT_CAN.use(w, player, hand);
        ctx.assertTrue(player.getInventory().getStack(5).getCount() == 1, "dye not used");
        player.getInventory().setStack(10, can);
        player.setStackInHand(hand, new net.minecraft.item.ItemStack(Oil.BRUSH));
        Oil.BRUSH.useOnBlock(new net.minecraft.item.ItemUsageContext(player, hand, hit));
        ctx.assertTrue(w.getBlockState(a).get(Road.MARK) == Road.LINE, "not painted");

        BlockPos tankAt = a.up(2);
        w.setBlockState(tankAt, Oil.TANK.getDefaultState());
        var tank = (Big.TankEntity) w.getBlockEntity(tankAt);
        tank.accept(Fluid.ASPHALT, 500);
        player.setStackInHand(hand, net.minecraft.item.ItemStack.EMPTY);
        Oil.TANK.use(w, tankAt, player);
        ctx.assertTrue(tank.amount == 400, "asphalt left " + tank.amount);
        ctx.assertTrue(player.getInventory().count(Oil.ASPHALT.asItem()) == 16, "no asphalt blocks");
        w.removeBlock(tankAt, false);
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rubber")
    public void rubber(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos at = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        w.setBlockState(at, Oil.RUBBER_UNIT.getDefaultState());
        var machine = (MachineEntity) w.getBlockEntity(at);
        ctx.assertTrue(machine.rubber() && Pipes.connects(Oil.PIPES[0].getDefaultState(), Fluid.OIL), "setup");
        ctx.assertTrue(machine.accept(Fluid.OIL, 1000) == 1000 && machine.start(), "start");
        Cooking c = machine.cooking;
        while (c.state == Cooking.COOKING) {
            int want = Math.round((Cooking.TARGET[c.kind] - 20 - c.offset) / 50f);
            c.burner(Integer.signum(want - c.burner));
            if (c.pressure > 60) c.valve();
            machine.tick();
        }
        ctx.assertTrue(c.state == Cooking.DONE && machine.output >= 5 && machine.output <= 8,
            "rubber " + c.state + " " + machine.output);
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(w);
        player.setPosition(at.getX(), at.getY(), at.getZ() - 1);
        int made = machine.output;
        new MachineMenu(1, machine).onButtonClick(player, MachineMenu.TAKE);
        ctx.assertTrue(machine.output == 0 && player.getInventory().count(Oil.RUBBER) == made, "take");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "fuel")
    public void fuel(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos t = ctx.getAbsolutePos(BlockPos.ORIGIN).add(700, 0, 700).withY(100);
        w.getChunk(t);
        var state = Oil.TANK.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH);
        w.setBlockState(t, state);
        Oil.TANK.onPlaced(w, t, state, null, net.minecraft.item.ItemStack.EMPTY);
        var diesel = Oil.PIPES[Fluid.DIESEL.ordinal() - 1];
        for (int side : new int[] {-1, 1}) {
            for (int x = 3; x <= 4; x++) w.setBlockState(t.add(side * x, 0, 2), diesel.getDefaultState());
            barrel(w, Oil.DIESEL_BARREL, t.add(side * 6, 0, 1), Direction.NORTH);
        }
        for (int side : new int[] {-1, 1}) { // трубы поднимаются и заходят в бочки сверху
            for (int y = 1; y <= 3; y++) w.setBlockState(t.add(side * 3, y, 2), diesel.getDefaultState());
            for (int x = 4; x <= 6; x++) w.setBlockState(t.add(side * x, 3, 2), diesel.getDefaultState());
        }
        for (int y = 0; y <= 3; y++) w.setBlockState(t.add(0, y, 5), diesel.getDefaultState());
        w.setBlockState(t.add(0, 3, 6), diesel.getDefaultState());
        w.setBlockState(t.add(0, 3, 7), diesel.getDefaultState());
        barrel(w, Oil.FUEL_BARREL, t.add(0, 0, 8), Direction.SOUTH);
        var tank = (Big.TankEntity) w.getBlockEntity(t);
        tank.accept(Fluid.DIESEL, 5000);
        for (int i = 0; i < 5; i++) tank.supply();
        var right = (Fuel.BarrelEntity) w.getBlockEntity(t.add(6, 0, 1));
        var left = (Fuel.BarrelEntity) w.getBlockEntity(t.add(-6, 0, 1));
        ctx.assertTrue(right.amount == 500 && left.amount == 500, "outlets " + right.amount + " " + left.amount);
        ctx.assertTrue(((Fuel.BarrelEntity) w.getBlockEntity(t.add(0, 0, 8))).amount == 0, "fuel barrel took diesel");
        ctx.assertTrue(w.getBlockState(t.add(3, 0, 2)).get(net.minecraft.block.ConnectingBlock.FACING_PROPERTIES
            .get(Direction.WEST)), "pipe not joined to outlet");
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(w);
        player.getInventory().clear();
        var can = new net.minecraft.item.ItemStack(Oil.CANISTER);
        player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, can);
        right.tap(player);
        ctx.assertTrue(Fuel.Canister.liters(can) == 100 && right.amount == 400, "tap");
        BlockPos c = t.add(9, 0, 0);
        w.setBlockState(c, Oil.COLUMN.getDefaultState());
        Oil.COLUMN.onPlaced(w, c, Oil.COLUMN.getDefaultState(), null, net.minecraft.item.ItemStack.EMPTY);
        ctx.assertTrue(w.getBlockState(c.up()).isOf(Oil.COLUMN), "column top");
        player.setPosition(c.getX(), c.getY(), c.getZ() - 2);
        var column = (Fuel.ColumnEntity) w.getBlockEntity(c);
        player.getInventory().clear();
        player.getInventory().setStack(5, can);
        player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new net.minecraft.item.ItemStack(Oil.HOSE));
        column.use(player);
        ctx.assertTrue(column.amount == 100 && column.fluid == Fluid.DIESEL && Fuel.Canister.liters(can) == 0, "pour");
        player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, net.minecraft.item.ItemStack.EMPTY);
        column.use(player);
        ctx.assertTrue(player.getMainHandStack().isOf(Oil.NOZZLE) && column.holderId == player.getId(), "nozzle");
        column.fill(player);
        ctx.assertTrue(column.amount == 0 && Fuel.Canister.liters(can) == 100, "fill");
        column.use(player);
        ctx.assertTrue(player.getMainHandStack().isEmpty() && column.holderId == -1, "release");
        w.breakBlock(c.up(), false);
        ctx.assertTrue(w.getBlockState(c).isAir(), "column left");
        // большая бочка: труба сверху, место, ломание любой части
        BlockPos big = t.add(0, 0, -12);
        barrel(w, Oil.DIESEL_BARREL, big, Direction.NORTH);
        int parts = 0;
        for (BlockPos cell : Fuel.cells(Direction.NORTH)) {
            if (w.getBlockState(big.add(cell)).isOf(Oil.DIESEL_BARREL_PART)) parts++;
        }
        ctx.assertTrue(parts == 44, "parts " + parts);
        for (BlockPos beside : new BlockPos[] {big.add(0, 0, -1), big.add(-3, 0, 1), big.add(0, 0, 3)}) {
            w.setBlockState(beside, diesel.getDefaultState());
            BlockPos from = beside.add(beside.getX() < big.getX() ? -1 : 0, 1, 0);
            ctx.assertTrue(Pipes.push(w, from.down().west(beside.getX() < big.getX() ? 0 : 1), Fluid.DIESEL, 300, 0) == 0,
                "filled from the side " + beside.subtract(big));
        }
        w.setBlockState(big.add(0, 3, 1), diesel.getDefaultState());
        int moved = Pipes.push(w, big.add(0, 4, 1), Fluid.DIESEL, 300, 0);
        ctx.assertTrue(moved == 300 && ((Fuel.BarrelEntity) w.getBlockEntity(big)).amount == 300, "top pipe " + moved);
        w.setBlockState(big.east(4).up(2), net.minecraft.block.Blocks.STONE.getDefaultState());
        var stack = new net.minecraft.item.ItemStack(Oil.DIESEL_BARREL);
        player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, stack);
        var place = new net.minecraft.item.ItemPlacementContext(player, net.minecraft.util.Hand.MAIN_HAND, stack,
            new net.minecraft.util.hit.BlockHitResult(net.minecraft.util.math.Vec3d.ofCenter(big.east(5)),
                Direction.UP, big.east(5).down(), false));
        ctx.assertTrue(Oil.DIESEL_BARREL.getPlacementState(place) == null, "placed into stone");
        BlockPos part = big.add(Fuel.cells(Direction.NORTH).get(30));
        var partState = w.getBlockState(part);
        w.setBlockState(big.add(1, 3, 0), Oil.DIESEL_BARREL_PART.getDefaultState()); // остаток старой бочки
        partState.getBlock().onBreak(w, part, partState, player);
        w.removeBlock(part, false);
        ctx.assertTrue(w.getBlockState(big).isAir(), "barrel core left");
        ctx.assertTrue(w.getBlockState(big.add(1, 3, 0)).isAir(), "old part left");
        for (BlockPos cell : Fuel.cells(Direction.NORTH)) ctx.assertTrue(w.getBlockState(big.add(cell)).isAir(), "part left");
        ctx.complete();
    }

    private static void barrel(ServerWorld w, Fuel.Barrel block, BlockPos at, Direction facing) {
        var state = block.getDefaultState().with(Properties.HORIZONTAL_FACING, facing);
        w.setBlockState(at, state);
        block.onPlaced(w, at, state, null, net.minecraft.item.ItemStack.EMPTY);
    }
}
