package cars.fyevul;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;

public final class CarsTest implements FabricGameTest {
    private static void run(Station.Entity entity, int ticks) {
        for (int i = 0; i < ticks; i++) entity.tick();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars")
    public void parts(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        Item rubber = Parts.item("fyevuloil", "rubber"), rod = Parts.item("fyevulmine", "steel_rod");
        ctx.assertTrue(Parts.steelSheet() != Items.AIR && rubber != Items.AIR && rod != Items.AIR, "materials from other mods");

        BlockPos at = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        w.setBlockState(at, Cars.WHEEL_SHOP.getDefaultState());
        Station.Entity wheel = (Station.Entity) w.getBlockEntity(at);
        wheel.items.setStack(0, new ItemStack(Parts.steelSheet(), 4));
        wheel.items.setStack(1, new ItemStack(rubber, 6));
        run(wheel, 99);
        ctx.assertTrue(wheel.items.getStack(2).isEmpty(), "wheel too early");
        run(wheel, 101);
        ItemStack made = wheel.items.getStack(2);
        ctx.assertTrue(made.isOf(Cars.WHEEL) && made.getCount() == 2, "wheels " + made);
        ctx.assertTrue(Parts.data(made).getInt("size") == 0 && Parts.data(made).getString("mat").equals("steel"), "wheel data");
        ctx.assertTrue(wheel.items.getStack(0).isEmpty() && wheel.items.getStack(1).isEmpty(), "materials left");

        wheel.items.setStack(2, ItemStack.EMPTY);
        wheel.choice = 1;
        wheel.items.setStack(0, new ItemStack(Parts.aluminiumSheet(), 4));
        wheel.items.setStack(1, new ItemStack(rubber, 5));
        run(wheel, 200);
        ctx.assertTrue(wheel.items.getStack(2).isEmpty(), "not enough rubber but made a wheel");
        wheel.items.setStack(1, new ItemStack(rubber, 6));
        run(wheel, 161);
        ctx.assertTrue(Parts.data(wheel.items.getStack(2)).getInt("size") == 1
            && Parts.data(wheel.items.getStack(2)).getString("mat").equals("alu"), "truck wheel");

        BlockPos bodyAt = at.east(2);
        w.setBlockState(bodyAt, Cars.BODY_SHOP.getDefaultState());
        Station.Entity body = (Station.Entity) w.getBlockEntity(bodyAt);
        body.items.setStack(0, new ItemStack(Parts.steelSheet(), 14));
        body.items.setStack(1, new ItemStack(rod, 6));
        run(body, 240);
        ItemStack shell = body.items.getStack(2);
        ctx.assertTrue(shell.isOf(Cars.BODY) && Parts.data(shell).getString("model").equals("zhiguli9"), "body " + shell);
        ctx.assertTrue(shell.getName().getString().contains("Девятка"), "name " + shell.getName().getString());

        BlockPos trailerAt = at.east(4);
        w.setBlockState(trailerAt, Cars.TRAILER_SHOP.getDefaultState());
        Station.Entity trailer = (Station.Entity) w.getBlockEntity(trailerAt);
        trailer.choice = 2;
        trailer.items.setStack(0, new ItemStack(Parts.steelSheet(), 20));
        trailer.items.setStack(1, new ItemStack(rod, 4));
        run(trailer, 230);
        ctx.assertTrue(Parts.data(trailer.items.getStack(2)).getString("type").equals("bulk"), "trailer");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars")
    public void assembly(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        var player = ctx.createMockPlayer(GameMode.SURVIVAL);
        BlockPos at = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        w.setBlockState(at, Cars.ASSEMBLY_HALL.getDefaultState());
        Station.Entity hall = (Station.Entity) w.getBlockEntity(at);
        ctx.assertTrue(!Station.ready(hall.items, 0, 0), "ready without parts");

        hall.items.setStack(0, new ItemStack(Cars.WHEEL, 3));
        hall.items.setStack(1, Parts.body(Models.MODELS.get(0), "steel"));
        ctx.assertTrue(!Station.ready(hall.items, 0, 0), "three wheels for a car");
        hall.items.setStack(0, Parts.wheel(0, "steel"));
        hall.items.getStack(0).setCount(4);
        ctx.assertTrue(Station.ready(hall.items, 0, 0), "car parts");
        ctx.assertTrue(!Station.ready(hall.items, 1, 0), "car parts for a truck");
        ctx.assertTrue(hall.finish(player), "finish");
        ItemStack car = hall.items.getStack(3);
        ctx.assertTrue(car.isOf(Cars.CAR) && Parts.data(car).getString("model").equals("zhiguli9"), "car " + car);
        ctx.assertTrue(hall.items.getStack(0).isEmpty() && hall.items.getStack(1).isEmpty(), "parts used up");
        ctx.assertTrue(!hall.finish(player), "second finish without parts");

        hall.items.setStack(3, ItemStack.EMPTY);
        ItemStack big = Parts.wheel(1, "steel");
        big.setCount(6);
        hall.items.setStack(0, big);
        hall.items.setStack(1, Parts.body(Models.MODELS.get(1), "steel"));
        hall.items.setStack(2, Parts.trailer(Models.TRAILERS.get(2), "steel"));
        hall.choice = 1;
        hall.trailer = 0;
        ctx.assertTrue(!Station.ready(hall.items, hall.choice, hall.trailer), "wrong trailer type");
        hall.trailer = 2;
        ctx.assertTrue(hall.finish(player), "truck finish");
        ItemStack truck = hall.items.getStack(3);
        ctx.assertTrue(Parts.data(truck).getString("trailer").equals("bulk"), "truck trailer");
        ctx.assertTrue(hall.items.getStack(2).isEmpty(), "trailer used");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars")
    public void buildings(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        Station.Core[] cores = {Cars.WHEEL_SHOP, Cars.BODY_SHOP, Cars.TRAILER_SHOP, Cars.ASSEMBLY_HALL};
        for (int i = 0; i < cores.length; i++) {
            BlockPos ground = ctx.getAbsolutePos(new BlockPos(i * 20, 1, 3));
            for (BlockPos clear : BlockPos.iterate(ground.add(-7, 0, -1), ground.add(7, 14, 18))) {
                w.setBlockState(clear, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
            }
            ctx.assertTrue(Station.build(w, ground, Direction.SOUTH, cores[i]), "build " + cores[i].kind);
            ctx.assertTrue(w.getBlockEntity(ground.up()) instanceof Station.Entity, "panel " + cores[i].kind);
            ctx.assertTrue(Station.plan(cores[i]).size() > 80, "plan size " + cores[i].kind);
        }
        ctx.complete();
    }
}
