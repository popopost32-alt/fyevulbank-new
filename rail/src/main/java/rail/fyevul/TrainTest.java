package rail.fyevul;

import java.util.HashSet;
import java.util.Set;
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

public final class TrainTest implements FabricGameTest {
    private static void run(TrainStation.Entity entity, int ticks) {
        for (int i = 0; i < ticks; i++) entity.tick();
    }

    private static TrainStation.Entity shop(ServerWorld w, BlockPos at, TrainStation.Core core) {
        w.setBlockState(at, core.getDefaultState());
        return (TrainStation.Entity) w.getBlockEntity(at);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train")
    public void catalog(TestContext ctx) {
        Set<String> ids = new HashSet<>();
        for (TrainModels.Model m : TrainModels.MODELS) ctx.assertTrue(ids.add(m.id()), "unique id " + m.id());
        for (String id : new String[] {"coupe", "platz", "lux", "rest", "tanker", "boxcar"}) {
            ctx.assertTrue(ids.contains(id), "wagon " + id);
        }
        for (TrainModels.Power power : TrainModels.Power.values()) {
            if (power == TrainModels.Power.NONE) continue;
            ctx.assertTrue(TrainModels.MODELS.stream().anyMatch(m -> m.loco() && m.power() == power), "locomotive " + power);
        }
        ctx.assertTrue(TrainModels.variants(TrainStation.Kind.BODY).size() == TrainModels.MODELS.size(), "body recipes");
        ctx.assertTrue(TrainModels.variants(TrainStation.Kind.POWER).size() == 4, "power recipes");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train", tickLimit = 400)
    public void parts(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        Item rod = TrainParts.item("fyevulmine", "steel_rod");
        ctx.assertTrue(TrainParts.steelSheet() != Items.AIR && rod != Items.AIR, "materials from other mods");

        TrainStation.Entity bogie = shop(w, ctx.getAbsolutePos(new BlockPos(1, 2, 1)), Rail.BOGIE_SHOP);
        bogie.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 6));
        bogie.items.setStack(1, new ItemStack(rod, 10));
        run(bogie, 139);
        ctx.assertTrue(bogie.items.getStack(2).isEmpty(), "bogie too early");
        run(bogie, 2);
        ItemStack made = bogie.items.getStack(2);
        ctx.assertTrue(made.isOf(Rail.BOGIE) && TrainParts.data(made).getInt("kind") == 0
            && TrainParts.data(made).getString("mat").equals("steel"), "bogie " + made);
        ctx.assertTrue(bogie.items.getStack(0).isEmpty() && bogie.items.getStack(1).isEmpty(), "bogie materials used");
        bogie.items.setStack(2, ItemStack.EMPTY);
        bogie.choice = 1;
        bogie.items.setStack(0, new ItemStack(TrainParts.aluminiumSheet(), 12));
        bogie.items.setStack(1, new ItemStack(TrainParts.item("fyevulmine", "aluminium_rod"), 16));
        run(bogie, 221);
        ctx.assertTrue(bogie.items.getStack(2).isOf(Rail.BOGIE) && TrainParts.data(bogie.items.getStack(2)).getInt("kind") == 1
            && TrainParts.data(bogie.items.getStack(2)).getString("mat").equals("alu"), "locomotive bogie");

        // вагоны: купе требует ковры, цистерна нет
        TrainStation.Entity body = shop(w, ctx.getAbsolutePos(new BlockPos(3, 2, 1)), Rail.BODY_SHOP);
        int coupe = 0;
        for (int i = 0; i < TrainModels.MODELS.size(); i++) if (TrainModels.MODELS.get(i).id().equals("coupe")) coupe = i;
        body.choice = coupe;
        body.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 34));
        run(body, 500);
        ctx.assertTrue(body.items.getStack(2).isEmpty(), "coupe without carpets");
        body.items.setStack(1, new ItemStack(Items.RED_CARPET, 8));
        run(body, 400);
        ItemStack car = body.items.getStack(2);
        ctx.assertTrue(car.isOf(Rail.TRAIN_BODY) && TrainParts.data(car).getString("model").equals("coupe"), "coupe body " + car);
        body.items.setStack(2, ItemStack.EMPTY);
        int tank = 0;
        for (int i = 0; i < TrainModels.MODELS.size(); i++) if (TrainModels.MODELS.get(i).id().equals("tanker")) tank = i;
        body.choice = tank;
        body.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 32));
        run(body, 500);
        ctx.assertTrue(body.items.getStack(2).isOf(Rail.TRAIN_BODY)
            && TrainParts.data(body.items.getStack(2)).getString("model").equals("tanker"), "tanker body");

        // силовые установки
        TrainStation.Entity power = shop(w, ctx.getAbsolutePos(new BlockPos(5, 2, 1)), Rail.POWER_SHOP);
        power.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 25));
        power.items.setStack(1, new ItemStack(rod, 20));
        power.items.setStack(2, new ItemStack(Items.COAL, 20));
        power.choice = 1;
        run(power, 321);
        ctx.assertTrue(power.items.getStack(4).isOf(Rail.POWER_UNIT)
            && TrainParts.data(power.items.getStack(4)).getString("power").equals("STEAM"), "steam unit");
        power.items.setStack(4, ItemStack.EMPTY);
        power.choice = 2;
        power.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 20));
        power.items.setStack(1, new ItemStack(rod, 20));
        power.items.setStack(2, new ItemStack(Items.COAL, 5));
        run(power, 400);
        ctx.assertTrue(power.items.getStack(4).isEmpty(), "diesel without fuel");
        power.fuel = 1500;
        run(power, 361);
        ctx.assertTrue(power.items.getStack(4).isOf(Rail.POWER_UNIT)
            && TrainParts.data(power.items.getStack(4)).getString("power").equals("DIESEL") && power.fuel == 0, "diesel unit");
        power.items.setStack(4, ItemStack.EMPTY);
        power.choice = 3;
        power.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 20));
        power.items.setStack(1, new ItemStack(rod, 20));
        power.items.setStack(2, new ItemStack(Items.COAL, 32));
        run(power, 400);
        ctx.assertTrue(power.items.getStack(4).isEmpty(), "electric needs copper, not coal");
        power.items.setStack(2, new ItemStack(Items.COPPER_INGOT, 32));
        run(power, 361);
        ctx.assertTrue(power.items.getStack(4).isOf(Rail.POWER_UNIT)
            && TrainParts.data(power.items.getStack(4)).getString("power").equals("ELECTRIC"), "electric unit");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train", tickLimit = 200)
    public void assembly(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        var player = ctx.createMockPlayer(GameMode.CREATIVE);
        TrainStation.Entity hall = shop(w, ctx.getAbsolutePos(new BlockPos(1, 2, 1)), Rail.ASSEMBLY_HALL);
        int m62 = 0, coupe = 0;
        for (int i = 0; i < TrainModels.MODELS.size(); i++) {
            if (TrainModels.MODELS.get(i).id().equals("m62")) m62 = i;
            if (TrainModels.MODELS.get(i).id().equals("coupe")) coupe = i;
        }
        hall.choice = m62;
        ctx.assertTrue(!TrainStation.ready(hall.items, m62), "ready without parts");
        ItemStack bogies = TrainParts.bogie(1, "steel");
        bogies.setCount(1);
        hall.items.setStack(0, bogies);
        hall.items.setStack(1, TrainParts.body(TrainModels.MODELS.get(m62), "steel"));
        hall.items.setStack(2, TrainParts.power(TrainModels.Power.DIESEL));
        ctx.assertTrue(!TrainStation.ready(hall.items, m62), "one bogie is not enough");
        bogies.setCount(2);
        ctx.assertTrue(TrainStation.ready(hall.items, m62), "diesel locomotive parts");
        hall.items.setStack(2, TrainParts.power(TrainModels.Power.ELECTRIC));
        ctx.assertTrue(!TrainStation.ready(hall.items, m62), "wrong power unit");
        hall.items.setStack(2, TrainParts.power(TrainModels.Power.DIESEL));
        hall.items.setStack(0, TrainParts.bogie(0, "steel"));
        hall.items.getStack(0).setCount(2);
        ctx.assertTrue(!TrainStation.ready(hall.items, m62), "wagon bogies on a locomotive");
        hall.items.setStack(0, TrainParts.bogie(1, "steel"));
        hall.items.getStack(0).setCount(2);
        ctx.assertTrue(hall.finish(player), "finish locomotive");
        ItemStack train = hall.items.getStack(3);
        ctx.assertTrue(train.isOf(Rail.TRAIN) && TrainParts.data(train).getString("model").equals("m62"), "locomotive item " + train);
        ctx.assertTrue(hall.items.getStack(0).isEmpty() && hall.items.getStack(1).isEmpty() && hall.items.getStack(2).isEmpty(),
            "parts used");
        ctx.assertTrue(!hall.finish(player), "second finish without parts");

        // вагон: без силового агрегата
        hall.items.setStack(3, ItemStack.EMPTY);
        hall.choice = coupe;
        hall.items.setStack(0, TrainParts.bogie(0, "alu"));
        hall.items.getStack(0).setCount(2);
        hall.items.setStack(1, TrainParts.body(TrainModels.MODELS.get(coupe), "alu"));
        ctx.assertTrue(TrainStation.ready(hall.items, coupe), "coach parts");
        ctx.assertTrue(hall.finish(player), "finish coach");
        ItemStack coach = hall.items.getStack(3);
        ctx.assertTrue(coach.isOf(Rail.TRAIN) && TrainParts.data(coach).getString("mat").equals("alu"), "coach item");
        ctx.assertTrue(!TrainParts.data(coach).getUuid("train").equals(TrainParts.data(train).getUuid("train")), "own numbers");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train", tickLimit = 200)
    public void buildings(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        TrainStation.Core[] cores = {Rail.BOGIE_SHOP, Rail.BODY_SHOP, Rail.POWER_SHOP, Rail.ASSEMBLY_HALL};
        for (int i = 0; i < cores.length; i++) {
            BlockPos ground = ctx.getAbsolutePos(new BlockPos(i * 20, 1, 3));
            for (BlockPos clear : BlockPos.iterate(ground.add(-7, 0, -1), ground.add(7, 14, 18))) {
                w.setBlockState(clear, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
            }
            ctx.assertTrue(TrainStation.build(w, ground, Direction.SOUTH, cores[i]), "build " + cores[i].kind);
            ctx.assertTrue(w.getBlockEntity(ground.up()) instanceof TrainStation.Entity, "panel " + cores[i].kind);
            ctx.assertTrue(TrainStation.plan(cores[i]).size() > 80, "plan size " + cores[i].kind);
        }
        ctx.complete();
    }
}
