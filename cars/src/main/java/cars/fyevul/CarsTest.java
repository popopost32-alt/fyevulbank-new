package cars.fyevul;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import java.util.List;
import java.util.UUID;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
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

    private static ItemStack canister(String fluid, int liters) {
        ItemStack stack = new ItemStack(Parts.item("fyevuloil", "canister"));
        NbtCompound data = new NbtCompound();
        data.putString("fluid", fluid);
        data.putInt("liters", liters);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
        return stack;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars")
    public void parts(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        Item rubber = Parts.item("fyevuloil", "rubber"), rod = Parts.item("fyevulmine", "steel_rod");
        ctx.assertTrue(Parts.steelSheet() != Items.AIR && rubber != Items.AIR && rod != Items.AIR, "materials from other mods");

        BlockPos at = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        w.setBlockState(at, Cars.WHEEL_SHOP.getDefaultState());
        Station.Entity wheel = (Station.Entity) w.getBlockEntity(at);
        wheel.items.setStack(0, new ItemStack(Parts.steelSheet(), 2));
        wheel.items.setStack(1, new ItemStack(rubber, 10));
        run(wheel, 99);
        ctx.assertTrue(wheel.items.getStack(2).isEmpty(), "wheel too early");
        run(wheel, 2);
        ItemStack made = wheel.items.getStack(2);
        ctx.assertTrue(made.isOf(Cars.WHEEL) && made.getCount() == 1, "wheels " + made);
        ctx.assertTrue(Parts.data(made).getInt("size") == 0 && Parts.data(made).getString("mat").equals("steel"), "wheel data");
        ctx.assertTrue(wheel.items.getStack(0).isEmpty() && wheel.items.getStack(1).isEmpty(), "materials left");

        wheel.items.setStack(2, ItemStack.EMPTY);
        wheel.choice = 1;
        wheel.items.setStack(0, new ItemStack(Parts.aluminiumSheet(), 2));
        wheel.items.setStack(1, new ItemStack(rubber, 9));
        run(wheel, 200);
        ctx.assertTrue(wheel.items.getStack(2).isEmpty(), "not enough rubber but made a wheel");
        wheel.items.setStack(1, new ItemStack(rubber, 10));
        run(wheel, 161);
        ctx.assertTrue(Parts.data(wheel.items.getStack(2)).getInt("size") == 1
            && Parts.data(wheel.items.getStack(2)).getString("mat").equals("alu"), "truck wheel");

        BlockPos bodyAt = at.east(2);
        w.setBlockState(bodyAt, Cars.BODY_SHOP.getDefaultState());
        Station.Entity body = (Station.Entity) w.getBlockEntity(bodyAt);
        body.items.setStack(0, new ItemStack(Parts.steelSheet(), 5));
        run(body, 161);
        ItemStack shell = body.items.getStack(2);
        ctx.assertTrue(shell.isOf(Cars.BODY) && Parts.data(shell).getString("model").equals("zhiguli9"), "body " + shell);
        ctx.assertTrue(shell.getName().getString().contains("Девятка"), "name " + shell.getName().getString());
        body.choice = 1;
        body.items.setStack(2, ItemStack.EMPTY);
        body.items.setStack(0, new ItemStack(Parts.steelSheet(), 9));
        run(body, 300);
        ctx.assertTrue(body.items.getStack(2).isEmpty(), "truck cab from 9 sheets");
        body.items.setStack(0, new ItemStack(Parts.steelSheet(), 10));
        run(body, 201);
        ctx.assertTrue(Parts.data(body.items.getStack(2)).getString("model").equals("zubr53"), "truck cab");

        BlockPos trailerAt = at.east(4);
        w.setBlockState(trailerAt, Cars.TRAILER_SHOP.getDefaultState());
        Station.Entity trailer = (Station.Entity) w.getBlockEntity(trailerAt);
        trailer.choice = 0;
        trailer.items.setStack(0, new ItemStack(Parts.steelSheet(), 5));
        trailer.items.setStack(1, new ItemStack(rod, 10));
        run(trailer, 161);
        ctx.assertTrue(Parts.data(trailer.items.getStack(2)).getString("type").equals("timber"), "timber trailer");
        trailer.items.setStack(2, ItemStack.EMPTY);
        trailer.choice = 1;
        trailer.items.setStack(0, new ItemStack(Parts.steelSheet(), 20));
        trailer.items.setStack(1, new ItemStack(rod, 5));
        run(trailer, 300);
        ctx.assertTrue(trailer.items.getStack(2).isEmpty(), "tent trailer needs carpets, not rods");
        trailer.items.setStack(1, new ItemStack(Items.RED_CARPET, 5));
        run(trailer, 221);
        ctx.assertTrue(Parts.data(trailer.items.getStack(2)).getString("type").equals("tent"), "tent trailer");
        trailer.items.setStack(2, ItemStack.EMPTY);
        trailer.choice = 3;
        trailer.items.setStack(0, new ItemStack(Parts.aluminiumSheet(), 39));
        run(trailer, 400);
        ctx.assertTrue(trailer.items.getStack(2).isEmpty(), "tank from 39 sheets");
        trailer.items.setStack(0, new ItemStack(Parts.aluminiumSheet(), 40));
        run(trailer, 341);
        ItemStack tank = trailer.items.getStack(2);
        ctx.assertTrue(Parts.data(tank).getString("type").equals("tank") && Parts.data(tank).getString("mat").equals("alu"), "tank");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars")
    public void engines(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        Item rod = Parts.item("fyevulmine", "steel_rod");
        BlockPos at = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        w.setBlockState(at, Cars.ENGINE_SHOP.getDefaultState());
        Station.Entity shop = (Station.Entity) w.getBlockEntity(at);
        shop.items.setStack(0, new ItemStack(Parts.steelSheet(), 5));
        shop.items.setStack(1, new ItemStack(rod, 10));
        shop.items.setStack(2, new ItemStack(Items.COAL, 5));
        run(shop, 300);
        ctx.assertTrue(shop.items.getStack(4).isEmpty(), "engine without fuel");
        shop.items.setStack(3, canister("FUEL", 100));
        run(shop, 1);
        ctx.assertTrue(shop.fuel == 100, "fuel from canister " + shop.fuel);
        ctx.assertTrue(Parts.data(shop.items.getStack(3)).getInt("liters") == 0, "canister emptied");
        shop.fuel = 499;
        run(shop, 300);
        ctx.assertTrue(shop.items.getStack(4).isEmpty(), "499 liters is not enough");
        shop.fuel = 500;
        run(shop, 201);
        ItemStack engine = shop.items.getStack(4);
        ctx.assertTrue(engine.isOf(Cars.ENGINE) && Parts.data(engine).getInt("kind") == 0, "engine " + engine);
        ctx.assertTrue(shop.fuel == 0 && shop.items.getStack(2).isEmpty() && shop.items.getStack(1).isEmpty(), "used up");

        shop.items.setStack(4, ItemStack.EMPTY);
        shop.choice = 1;
        shop.items.setStack(0, new ItemStack(Parts.aluminiumSheet(), 10));
        shop.items.setStack(1, new ItemStack(rod, 20));
        shop.items.setStack(2, new ItemStack(Items.CHARCOAL, 10));
        shop.fuel = 1000;
        run(shop, 301);
        ctx.assertTrue(Parts.data(shop.items.getStack(4)).getInt("kind") == 1, "truck engine");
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
        hall.items.setStack(3, Parts.engine(0));
        ctx.assertTrue(!Station.ready(hall.items, 0, 0), "three wheels for a car");
        hall.items.setStack(0, Parts.wheel(0, "steel"));
        hall.items.getStack(0).setCount(4);
        hall.items.setStack(3, ItemStack.EMPTY);
        ctx.assertTrue(!Station.ready(hall.items, 0, 0), "car without engine");
        hall.items.setStack(3, Parts.engine(1));
        ctx.assertTrue(!Station.ready(hall.items, 0, 0), "truck engine in a car");
        hall.items.setStack(3, Parts.engine(0));
        ctx.assertTrue(Station.ready(hall.items, 0, 0), "car parts");
        ctx.assertTrue(!Station.ready(hall.items, 1, 0), "car parts for a truck");
        ctx.assertTrue(hall.finish(player), "finish");
        ItemStack car = hall.items.getStack(4);
        ctx.assertTrue(car.isOf(Cars.CAR) && Parts.data(car).getString("model").equals("zhiguli9"), "car " + car);
        ctx.assertTrue(hall.items.getStack(0).isEmpty() && hall.items.getStack(1).isEmpty()
            && hall.items.getStack(3).isEmpty(), "parts used up");
        UUID id = Parts.data(car).getUuid("car");
        boolean key = false;
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isOf(Cars.KEYS.get("zhiguli9")) && Parts.data(stack).getUuid("car").equals(id)) key = true;
        }
        ctx.assertTrue(key, "key with the same number as the car");
        ctx.assertTrue(!hall.finish(player), "second finish without parts");

        hall.items.setStack(4, ItemStack.EMPTY);
        ItemStack big = Parts.wheel(1, "steel");
        big.setCount(6);
        hall.items.setStack(0, big);
        hall.items.setStack(1, Parts.body(Models.MODELS.get(1), "steel"));
        hall.items.setStack(3, Parts.engine(1));
        hall.choice = 1;
        ctx.assertTrue(Station.ready(hall.items, hall.choice, 0), "a truck is assembled without a trailer");
        ctx.assertTrue(hall.finish(player), "truck finish");
        ItemStack truck = hall.items.getStack(4);
        ctx.assertTrue(Parts.data(truck).getString("trailer").isEmpty(), "truck comes without a trailer");
        ctx.assertTrue(!Parts.data(truck).getUuid("car").equals(id), "every car has its own number");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars")
    public void buildings(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        Station.Core[] cores = {Cars.WHEEL_SHOP, Cars.BODY_SHOP, Cars.TRAILER_SHOP, Cars.ENGINE_SHOP, Cars.ASSEMBLY_HALL};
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

    private static CarEntity spawn(ServerWorld w, Models.Model model, String trailer, double x, double y, double z) {
        CarEntity car = (model.truck() ? Cars.TRUCK_TYPE : Cars.CAR_TYPE).create(w);
        car.refreshPositionAndAngles(x, y, z, 0, 0);
        car.setup(model, trailer, "steel", UUID.randomUUID(), 0, 0);
        w.spawnEntity(car);
        return car;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars")
    public void car(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        PlayerEntity player = ctx.createMockPlayer(GameMode.SURVIVAL);
        BlockPos at = ctx.getAbsolutePos(new BlockPos(5, 2, 5));
        CarEntity car = spawn(w, Models.MODELS.get(0), "", at.getX() + 0.5, at.getY() + 6, at.getZ() + 0.5);
        ctx.assertTrue(car.model().id().equals("zhiguli9") && car.fuel() == 0, "new car");
        ctx.assertTrue(!car.hasKey(player), "no key yet");

        player.startRiding(car, true);
        ctx.assertTrue(car.getControllingPassenger() == player, "driver");
        car.command(player, CarEntity.CMD_ENGINE);
        ctx.assertTrue(!car.engineOn(), "starts without a key");
        player.getInventory().setStack(0, Parts.key(Models.MODELS.get(1), car.carId));
        ctx.assertTrue(car.hasKey(player), "key by number");
        player.getInventory().setStack(0, Parts.key(Models.MODELS.get(0), UUID.randomUUID()));
        ctx.assertTrue(!car.hasKey(player), "someone else's key");
        player.getInventory().setStack(0, Parts.key(Models.MODELS.get(0), car.carId));
        car.command(player, CarEntity.CMD_ENGINE);
        ctx.assertTrue(!car.engineOn(), "starts with an empty tank");

        player.getInventory().setStack(1, canister("DIESEL", 40));
        ctx.assertTrue(car.refuel(player, player.getInventory().getStack(1)) == 0 && car.fuel() == 0, "diesel into a petrol car");
        player.getInventory().setStack(1, canister("FUEL", 30));
        ctx.assertTrue(car.refuel(player, player.getInventory().getStack(1)) == 30 && car.fuel() == 30, "refuel 30");
        ctx.assertTrue(Parts.data(player.getInventory().getStack(1)).getInt("liters") == 0, "canister emptied");
        player.getInventory().setStack(1, canister("FUEL", 100));
        ctx.assertTrue(car.refuel(player, player.getInventory().getStack(1)) == 20 && car.fuel() == 50, "tank limit");

        car.command(player, CarEntity.CMD_ENGINE);
        ctx.assertTrue(car.engineOn(), "engine on");
        car.command(player, CarEntity.CMD_HEAD);
        car.command(player, CarEntity.CMD_WIPERS);
        car.command(player, CarEntity.CMD_LEFT);
        ctx.assertTrue(car.flag(CarEntity.HEAD) && car.flag(CarEntity.WIPERS) && car.flag(CarEntity.LEFT)
            && !car.flag(CarEntity.RIGHT), "lights wipers signal");
        car.command(player, CarEntity.CMD_RIGHT);
        ctx.assertTrue(car.flag(CarEntity.RIGHT) && !car.flag(CarEntity.LEFT), "right cancels left");
        car.command(player, CarEntity.CMD_HAZARD);
        ctx.assertTrue(car.flag(CarEntity.LEFT) && car.flag(CarEntity.RIGHT), "hazard");
        car.command(player, CarEntity.CMD_HAZARD);
        ctx.assertTrue(!car.flag(CarEntity.LEFT) && !car.flag(CarEntity.RIGHT), "hazard off");

        car.tick();
        float before = car.fuel();
        car.setPosition(car.getX() + 5, car.getY(), car.getZ());
        car.tick();
        ctx.assertTrue(car.fuel() < before - 0.03 && car.fuel() > before - 0.2, "fuel use " + (before - car.fuel()));

        car.command(player, CarEntity.CMD_ENGINE);
        ctx.assertTrue(!car.engineOn(), "engine off");
        ItemStack item = car.asItem();
        ctx.assertTrue(item.isOf(Cars.CAR) && Parts.data(item).getUuid("car").equals(car.carId)
            && Parts.data(item).getInt("fuel") == Math.round(car.fuel()), "car item keeps number and fuel");
        player.stopRiding();

        ItemStack held = item.copy();
        player.setPosition(at.getX() + 60, at.getY(), at.getZ() + 60);
        player.setStackInHand(Hand.MAIN_HAND, held);
        BlockPos ground = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        w.setBlockState(ground, net.minecraft.block.Blocks.STONE.getDefaultState());
        for (BlockPos q : BlockPos.iterate(ground.add(-3, 1, -3), ground.add(8, 6, 8))) w.setBlockState(q, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
        var result = held.getItem().useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
        ctx.assertTrue(result.isAccepted(), "placing " + result);
        var placed = w.getEntitiesByType(Cars.CAR_TYPE, new Box(ground).expand(4), e -> e != car);
        ctx.assertTrue(placed.size() == 1 && placed.get(0).carId.equals(car.carId)
            && Math.abs(placed.get(0).fuel() - car.fuel()) < 1, "placed car keeps its number " + placed.size());

        CarEntity truck = spawn(w, Models.MODELS.get(1), "tank", at.getX() + 0.5, at.getY() + 20, at.getZ() + 15.5);
        double y = truck.getY();
        for (int i = 0; i < 20; i++) truck.tick();
        ctx.assertTrue(truck.getY() < y, "falls " + (y - truck.getY()));
        ctx.assertTrue(truck.model().truck() && truck.trailerId().equals("tank"), "truck with trailer");
        player.getInventory().setStack(2, canister("FUEL", 100));
        PlayerEntity other = ctx.createMockPlayer(GameMode.SURVIVAL);
        other.startRiding(truck, true);
        ctx.assertTrue(truck.refuel(other, player.getInventory().getStack(2)) == 0, "petrol into a diesel truck");
        player.getInventory().setStack(2, canister("DIESEL", 100));
        ctx.assertTrue(truck.refuel(other, player.getInventory().getStack(2)) == 100, "diesel into the truck");
        ctx.complete();
    }

    private static void floor(ServerWorld w, BlockPos o, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            for (int y = 1; y <= 8; y++) w.setBlockState(o.add(x, y, z), net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
            w.setBlockState(o.add(x, 0, z), net.minecraft.block.Blocks.STONE.getDefaultState(), 2);
        }
    }

    private static CarEntity fueled(CarEntity car) {
        car.setup(car.model(), car.trailerId(), "steel", car.carId, 60, car.getYaw());
        return car;
    }

    private static void drive(CarEntity car, float forward, float side, int ticks) {
        car.testForward = forward;
        car.testSide = side;
        for (int i = 0; i < ticks; i++) car.tick();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "carshull", tickLimit = 400)
    public void hulls(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(new BlockPos(0, 1, 0));
        floor(w, o, -20, -20, 60, 60);
        double top = o.getY() + 1.0;
        // стена в 2 блока высотой: машина не заезжает на неё и не въезжает в неё
        for (int x = 8; x <= 18; x++) for (int y = 1; y <= 2; y++) w.setBlockState(o.add(x, y, 20), net.minecraft.block.Blocks.STONE.getDefaultState(), 2);
        CarEntity car = fueled(spawn(w, Models.model("granta"), "", o.getX() + 13.5, top, o.getZ() + 4.5));
        car.testEngine();
        drive(car, 1, 0, 120);
        List<Hulls.Hull> h = Hulls.of(car);
        ctx.assertTrue(Math.abs(car.getY() - top) < 0.01, "car stays on the ground " + (car.getY() - top));
        double wall = o.getZ() + 20;
        double front = -Double.MAX_VALUE;
        for (Hulls.Hull q : h) front = Math.max(front, q.cz() + Math.abs(q.cos()) * q.hz() + Math.abs(q.sin()) * q.hx());
        ctx.assertTrue(front <= wall + 0.01 && front > wall - 0.6, "nose stops at the wall, front " + (front - wall));
        // один блок высотой — тоже стена
        for (int x = 28; x <= 38; x++) w.setBlockState(o.add(x, 1, 20), net.minecraft.block.Blocks.STONE.getDefaultState(), 2);
        CarEntity low = fueled(spawn(w, Models.model("zhiguli9"), "", o.getX() + 33.5, top, o.getZ() + 4.5));
        low.testEngine();
        low.testForward = 1;
        double lowBack = 0, prevZ = low.getZ();
        for (int i = 0; i < 120; i++) {
            low.tick();
            lowBack = Math.min(lowBack, low.getZ() - prevZ);
            prevZ = low.getZ();
        }
        ctx.assertTrue(lowBack > -0.001, "car does not bounce back from a full block " + lowBack);
        ctx.assertTrue(Math.abs(low.getY() - top) < 0.01 && low.getZ() < o.getZ() + 18, "a full block is a wall " + low.getY() + " " + low.getZ());
        // полублок асфальта: заезжает
        var slab = net.minecraft.registry.Registries.BLOCK.get(net.minecraft.util.Identifier.of("fyevuloil", "asphalt_slab"));
        ctx.assertTrue(slab != net.minecraft.block.Blocks.AIR, "asphalt slab registered");
        var shape = slab.getDefaultState().getCollisionShape(w, o);
        ctx.assertTrue(Math.abs(shape.getMax(net.minecraft.util.math.Direction.Axis.Y) - 0.5) < 1e-6, "slab is half a block");
        for (int x = 40; x <= 54; x++) for (int z = 10; z <= 40; z++) w.setBlockState(o.add(x, 1, z), slab.getDefaultState(), 2);
        CarEntity up = fueled(spawn(w, Models.model("priora"), "", o.getX() + 47.5, top, o.getZ() + 4.5));
        up.testEngine();
        double maxY = top, upBack = 0, upZ = up.getZ();
        up.testForward = 1;
        for (int i = 0; i < 80; i++) {
            up.tick();
            maxY = Math.max(maxY, up.getY());
            upBack = Math.min(upBack, up.getZ() - upZ);
            upZ = up.getZ();
        }
        ctx.assertTrue(upBack > -0.001, "no jerks back on a slab " + upBack);
        ctx.assertTrue(Math.abs(maxY - (top + 0.5)) < 0.01, "drives up on a slab " + (maxY - top));
        // грузовик с прицепом: не проезжает сквозь стену задом
        CarEntity truck = fueled(spawn(w, Models.model("kamaz5490"), "tent", o.getX() + 13.5, top, o.getZ() + 40.5));
        truck.testEngine();
        truck.setTrailerYaw(20);
        drive(truck, -1, 0, 200);
        ctx.assertTrue(Math.abs(truck.getY() - top) < 0.01, "truck on ground");
        // игрок не проходит сквозь кузов, кабину и прицеп с любой стороны
        PlayerEntity p = ctx.createMockPlayer(GameMode.SURVIVAL);
        CarEntity target = spawn(w, Models.model("scaniar"), "tank", o.getX() + 33.5, top, o.getZ() + 45.5);
        target.setTrailerYaw(35);
        for (CarEntity subject : new CarEntity[] {car, target, up}) {
            List<Hulls.Hull> hulls = Hulls.of(subject);
            for (Hulls.Hull q : hulls) {
                for (int k = 0; k < 16; k++) {
                    double a = Math.PI * 2 * k / 16;
                    double dist = q.reach() + 1.5;
                    double sx = q.cx() + Math.cos(a) * dist, sz = q.cz() + Math.sin(a) * dist;
                    p.setPosition(sx, subject.getY(), sz);
                    boolean inside = false;
                    for (Hulls.Hull other : hulls) inside |= Hulls.hits(other, subject.getY(), p.getBoundingBox());
                    if (inside) continue;
                    for (int step = 0; step < 60; step++) {
                        Vec3d want = new Vec3d(q.cx() - p.getX(), 0, q.cz() - p.getZ());
                        if (want.length() < 0.05) break;
                        want = want.normalize().multiply(0.25);
                        Vec3d got = Hulls.clip(p, want);
                        p.setPosition(p.getX() + got.x, p.getY(), p.getZ() + got.z);
                    }
                    for (Hulls.Hull other : Hulls.of(subject)) {
                        ctx.assertTrue(!Hulls.hits(other, subject.getY(), p.getBoundingBox().contract(0.02, 0, 0.02)),
                            "player walked into " + subject.model().id() + " from angle " + k);
                    }
                }
            }
        }
        // ставить машину в стену нельзя
        ItemStack stack = Parts.car(Models.model("niva"), null, "steel", UUID.randomUUID(), 10);
        BlockPos wallTop = o.add(10, 2, 20);
        p.setStackInHand(Hand.MAIN_HAND, stack);
        var r = stack.getItem().useOnBlock(new ItemUsageContext(p, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(wallTop).add(0, 0.5, 0), Direction.UP, wallTop.down(), false)));
        System.out.println("SMOKE place in wall " + r);
        ctx.assertTrue(r != net.minecraft.util.ActionResult.SUCCESS, "placement into a wall is refused");
        // после отказа «призрака» габарита не остаётся: на том же месте потом ставится нормально, даже если игрок рядом
        BlockPos spot = o.add(24, 0, 30);
        for (int y = 1; y <= 2; y++) w.setBlockState(spot.up(y), net.minecraft.block.Blocks.STONE.getDefaultState(), 2);
        ItemStack stack0 = Parts.car(Models.model("niva"), null, "steel", UUID.randomUUID(), 10);
        p.setStackInHand(Hand.MAIN_HAND, stack0);
        var r0 = stack0.getItem().useOnBlock(new ItemUsageContext(p, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(spot).add(0, 0.5, 0), Direction.UP, spot, false)));
        ctx.assertTrue(r0 != net.minecraft.util.ActionResult.SUCCESS, "placement into a stone is refused");
        for (int y = 1; y <= 2; y++) w.setBlockState(spot.up(y), net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
        p.setPosition(spot.getX() + 0.5, spot.getY() + 1, spot.getZ() + 2.5);
        ItemStack stack2 = Parts.car(Models.model("niva"), null, "steel", UUID.randomUUID(), 10);
        p.setStackInHand(Hand.MAIN_HAND, stack2);
        var r2 = stack2.getItem().useOnBlock(new ItemUsageContext(p, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(spot).add(0, 0.5, 0), Direction.UP, spot, false)));
        ctx.assertTrue(r2 == net.minecraft.util.ActionResult.SUCCESS, "placement on the freed spot works " + r2);
        int ghosts = 0;
        for (net.minecraft.entity.Entity e : Hulls.ALL) if (!Hulls.live(e)) ghosts++;
        ctx.assertTrue(ghosts == 0, "no ghost hulls " + ghosts);
        // отдельный прицеп ставится и твёрдый
        ItemStack tr = Parts.trailer(Models.TRAILERS.get(1), "steel");
        BlockPos tspot = o.add(40, 0, -10);
        p.setStackInHand(Hand.MAIN_HAND, tr);
        var r3 = tr.getItem().useOnBlock(new ItemUsageContext(p, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(tspot).add(0, 0.5, 0), Direction.UP, tspot, false)));
        ctx.assertTrue(r3 == net.minecraft.util.ActionResult.SUCCESS, "standalone trailer placed " + r3);
        TrailerEntity placed = null;
        for (net.minecraft.entity.Entity e : Hulls.ALL) if (e instanceof TrailerEntity t && Hulls.live(e)) placed = t;
        ctx.assertTrue(placed != null, "trailer entity alive");
        p.setPosition(placed.getX() + 6, placed.getY(), placed.getZ());
        for (int step = 0; step < 40; step++) {
            Vec3d got = Hulls.clip(p, new Vec3d(-0.25, 0, 0));
            p.setPosition(p.getX() + got.x, p.getY(), p.getZ() + got.z);
        }
        ctx.assertTrue(Math.abs(p.getX() - placed.getX()) > 1.5, "trailer is solid for the player " + (p.getX() - placed.getX()));
        ctx.complete();
    }

    /** Разгон автомата и торможение по таблице Perf: время до 100 (60) км/ч совпадает с заданным. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "carshull")
    public void gears(TestContext ctx) {
        for (String id : new String[] {"zhiguli9", "granta", "bmwm2", "aventador", "zubr53", "volvofh"}) {
            Models.Model model = Models.model(id);
            Perf.Drive d = Perf.of(model);
            CarPhysics.State s = new CarPhysics.State();
            int ticks = 0, ups = 0, lastGear = 0;
            double goal = d.targetKmh / Perf.KMH, reached = -1;
            for (; ticks < 6000; ticks++) {
                CarPhysics.step(s, d, 1, 0, true, false, false, model.truck());
                if (s.box.gear > lastGear) ups++;
                lastGear = s.box.gear;
                if (reached < 0 && s.speed >= goal) reached = (ticks + 1) / 20.0;
                if (reached >= 0 && ticks > reached * 20 + 1500) break;
            }
            ctx.assertTrue(reached > 0 && Math.abs(reached - d.targetSec) < d.targetSec * 0.06,
                id + " reaches " + d.targetKmh + " km/h in " + reached + " s, expected " + d.targetSec);
            ctx.assertTrue(s.speed * Perf.KMH > d.top * Perf.KMH * 0.97 && s.speed <= d.top + 1e-6,
                id + " top speed " + s.speed * Perf.KMH + " of " + d.top * Perf.KMH);
            ctx.assertTrue(ups >= d.gears - 1, id + " upshifts " + ups);
            // торможение со скорости 100: не мгновенно и не бесконечно
            s.speed = Math.min(100 / Perf.KMH, d.top);
            double dist = 0;
            int stop = 0;
            while (s.speed > 0 && stop++ < 2000) {
                CarPhysics.step(s, d, -1, 0, true, false, false, model.truck());
                dist += s.speed;
            }
            ctx.assertTrue(dist > 20 && dist < 90, id + " braking distance " + dist);
        }
        // механика: на нейтрали разгона нет, на передаче есть, перегазовка тормозится
        Models.Model m = Models.model("granta");
        Perf.Drive d = Perf.of(m);
        CarPhysics.State s = new CarPhysics.State();
        for (int i = 0; i < 40; i++) CarPhysics.step(s, d, 1, 0, true, true, false, false);
        ctx.assertTrue(s.speed == 0, "neutral does not move " + s.speed);
        s.box.gear = 1;
        for (int i = 0; i < 100; i++) CarPhysics.step(s, d, 1, 0, true, true, false, false);
        ctx.assertTrue(s.speed > 0.1 && s.speed <= d.vmax[1] + 1e-6, "first gear pulls but is limited " + s.speed);
        s.speed = d.top;
        for (int i = 0; i < 60; i++) CarPhysics.step(s, d, 0, 0, true, true, false, false);
        ctx.assertTrue(s.speed <= d.vmax[1] + 0.05, "engine brakes an over-rev " + s.speed);
        // руль при большой скорости крутит слабее
        CarPhysics.State slow = new CarPhysics.State(), fast = new CarPhysics.State();
        slow.speed = 0.3;
        fast.speed = d.top;
        for (int i = 0; i < 20; i++) {
            CarPhysics.step(slow, d, 0, 1, true, false, false, false);
            CarPhysics.step(fast, d, 0, 1, true, false, false, false);
        }
        ctx.assertTrue(Math.abs(slow.yaw) > Math.abs(fast.yaw) * 2, "steering is weaker at speed " + slow.yaw + " " + fast.yaw);
        ctx.complete();
    }

    /** Прицеп отдельно: тягач подъезжает, цепляет и отцепляет. */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "carshull", tickLimit = 200)
    public void coupling(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(new BlockPos(0, 1, 0));
        floor(w, o, -20, -20, 60, 60);
        double top = o.getY() + 1.0;
        TrailerEntity trailer = Cars.TRAILER_TYPE.create(w);
        trailer.refreshPositionAndAngles(o.getX() + 30.5, top, o.getZ() + 20.5, 180, 0);
        trailer.setup("tent", "alu", 180);
        w.spawnEntity(trailer);
        CarEntity truck = fueled(spawn(w, Models.model("scaniar"), "", o.getX() + 30.5, top, o.getZ() + 2.5));
        truck.refreshPositionAndAngles(o.getX() + 30.5, top, o.getZ() + 2.5, 180, 0);
        truck.st.yaw = 180;
        truck.setTrailerYaw(180);
        truck.testEngine();
        ctx.assertTrue(truck.couplable() == null, "too far to couple");
        Vec3d pin = trailer.kingpin();
        truck.refreshPositionAndAngles(pin.x, top, pin.z - 1.0, 180, 0);
        ctx.assertTrue(truck.couplable() != null, "kingpin above the saddle, pin " + pin + " truck " + truck.getPos());
        PlayerEntity p = ctx.createMockPlayer(GameMode.SURVIVAL);
        p.setPosition(truck.getX(), top, truck.getZ());
        p.startRiding(truck, true);
        truck.command(p, CarEntity.CMD_COUPLE);
        ctx.assertTrue(truck.trailerId().equals("tent") && truck.trailerMaterial().equals("alu"), "coupled " + truck.trailerId());
        ctx.assertTrue(!Hulls.live(trailer), "the standalone trailer is gone");
        ctx.assertTrue(truck.uncouplable(), "can uncouple");
        truck.command(p, CarEntity.CMD_COUPLE);
        ctx.assertTrue(truck.trailerId().isEmpty(), "uncoupled");
        TrailerEntity back = null;
        for (net.minecraft.entity.Entity e : Hulls.ALL) if (e instanceof TrailerEntity t && Hulls.live(t) && t != trailer && t.material().equals("alu")) back = t;
        ctx.assertTrue(back != null && back.kind().equals("tent") && back.material().equals("alu"), "trailer is standing again");
        ctx.assertTrue(Math.hypot(back.kingpin().x - truck.getX(), back.kingpin().z - truck.getZ()) < 1.2, "in the same place");
        // тягач не въезжает в основной корпус прицепа, но может заехать носом под него
        Vec3d pin2 = back.kingpin();
        p.stopRiding();
        truck.refreshPositionAndAngles(pin2.x, top, pin2.z - 8, 180, 0);
        truck.st.yaw = 180;
        truck.st.speed = 0;
        truck.testForward = -1;
        for (int i = 0; i < 400; i++) truck.tick();
        ctx.assertTrue(truck.couplable() != null, "reversing truck reaches the saddle " + truck.getPos() + " pin " + pin2);
        ctx.complete();
    }

    private static void belt(ServerWorld w, BlockPos at, Direction facing) {
        w.setBlockState(at, Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, facing), 3);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars", tickLimit = 200)
    public void conveyor(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(new BlockPos(1, 2, 3));
        for (int i = 0; i < 6; i++) belt(w, o.east(i), Direction.EAST);
        belt(w, o.east(3).north(), Direction.SOUTH);              // вливается сверху: Т-стык
        belt(w, o.east(1).south(2), Direction.NORTH);             // вливается снизу в конце...
        belt(w, o.east(1).south(), Direction.NORTH);              // ...короткой ветки: тоже Т-стык
        belt(w, o.east(5).south(3), Direction.EAST);              // поворот: лента с юга заходит сбоку
        belt(w, o.east(6).south(3), Direction.NORTH);
        belt(w, o.east(6).south(2), Direction.NORTH);
        belt(w, o.east(6).south(), Direction.NORTH);
        for (BlockPos p : BlockPos.iterate(o.add(-1, 0, -2), o.add(8, 0, 5))) {
            if (w.getBlockState(p).getBlock() instanceof Conveyor) w.setBlockState(p, Conveyor.shaped(w, p, w.getBlockState(p)), 2);
        }
        var t = w.getBlockState(o.east(3));
        ctx.assertTrue(t.get(Conveyor.BACK) && t.get(Conveyor.LEFT) && !t.get(Conveyor.RIGHT), "T joint " + t);
        var t2 = w.getBlockState(o.east(1));
        ctx.assertTrue(t2.get(Conveyor.BACK) && !t2.get(Conveyor.LEFT) && t2.get(Conveyor.RIGHT), "T joint from the south " + t2);
        var straight = w.getBlockState(o.east(4));
        ctx.assertTrue(straight.get(Conveyor.BACK) && !straight.get(Conveyor.LEFT) && !straight.get(Conveyor.RIGHT), "straight " + straight);
        var corner = w.getBlockState(o.east(6).south(3));
        ctx.assertTrue(!corner.get(Conveyor.BACK) && corner.get(Conveyor.LEFT) && !corner.get(Conveyor.RIGHT), "corner " + corner);
        var item = new net.minecraft.entity.ItemEntity(w, o.getX() + 0.5, o.getY() + 0.6, o.getZ() + 0.5, new ItemStack(Items.COAL));
        item.setVelocity(Vec3d.ZERO);
        w.spawnEntity(item);
        double start = item.getX();
        ctx.waitAndRun(70, () -> {
            ctx.assertTrue(item.getX() - start > 2.0, "item rides the belt " + (item.getX() - start));
            ctx.assertTrue(Math.abs(item.getZ() - (o.getZ() + 0.5)) < 0.4, "item stays on the belt");
            ctx.complete();
        });
    }

    private static void put(ServerWorld w, BlockPos at, Direction facing, Conveyor.Slope slope) {
        w.setBlockState(at, Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, facing).with(Conveyor.SLOPE, slope), 3);
    }

    private static void settle(ServerWorld w, BlockPos from, BlockPos to) {
        for (int pass = 0; pass < 2; pass++) {
            for (BlockPos p : BlockPos.iterate(from, to)) {
                if (w.getBlockState(p).getBlock() instanceof Conveyor) w.setBlockState(p, Conveyor.shaped(w, p, w.getBlockState(p)), 2);
            }
        }
    }

    private static net.minecraft.entity.ItemEntity drop(ServerWorld w, BlockPos at, Item kind) {
        var item = new net.minecraft.entity.ItemEntity(w, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, new ItemStack(kind));
        item.setVelocity(Vec3d.ZERO);
        w.spawnEntity(item);
        return item;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars", tickLimit = 260)
    public void conveyorCross(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(new BlockPos(1, 2, 3));
        for (int i = 0; i < 6; i++) put(w, o.east(i), Direction.EAST, Conveyor.Slope.FLAT);
        for (int z = -2; z <= 2; z++) if (z != 0) put(w, o.east(2).south(z), Direction.SOUTH, Conveyor.Slope.FLAT);
        settle(w, o.add(-1, 0, -3), o.add(7, 0, 3));
        var cross = w.getBlockState(o.east(2));
        ctx.assertTrue(cross.get(Conveyor.CROSS) == Conveyor.Cross.LR, "cross " + cross);
        ctx.assertTrue(w.getBlockState(o.east(3)).get(Conveyor.CROSS) == Conveyor.Cross.NONE, "plain belt after the cross");
        var item = drop(w, o.east(2).north(2), Items.COAL);
        var side = drop(w, o, Items.STICK);
        ctx.waitAndRun(150, () -> {
            ctx.assertTrue(item.getZ() > o.getZ() + 1.2 && Math.abs(item.getX() - (o.getX() + 2.5)) < 0.4,
                "item goes straight through the cross " + item.getPos());
            ctx.assertTrue(side.getX() > o.getX() + 3.2 && Math.abs(side.getZ() - (o.getZ() + 0.5)) < 0.4,
                "other line goes through too " + side.getPos());
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars", tickLimit = 200)
    public void conveyorCurve(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(new BlockPos(1, 2, 5));
        put(w, o, Direction.EAST, Conveyor.Slope.FLAT);
        put(w, o.east(1), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, o.east(2), Direction.NORTH, Conveyor.Slope.FLAT);
        put(w, o.east(2).north(1), Direction.NORTH, Conveyor.Slope.FLAT);
        put(w, o.east(2).north(2), Direction.NORTH, Conveyor.Slope.FLAT);
        settle(w, o.add(-1, 0, -3), o.add(4, 0, 1));
        var corner = w.getBlockState(o.east(2));
        ctx.assertTrue(corner.get(Conveyor.FORM) == Conveyor.Form.CURVE_LEFT && !corner.get(Conveyor.BACK), "curve " + corner);
        var item = drop(w, o, Items.COAL);
        ctx.waitAndRun(120, () -> {
            ctx.assertTrue(item.getZ() < o.getZ() - 0.8 && Math.abs(item.getX() - (o.getX() + 2.5)) < 0.45,
                "item turns around the curve " + item.getPos());
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars", tickLimit = 260)
    public void conveyorSlopes(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(new BlockPos(1, 2, 1));
        // крутой подъём
        put(w, o, Direction.EAST, Conveyor.Slope.FLAT);
        put(w, o.east(1), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, o.east(2), Direction.EAST, Conveyor.Slope.UP);
        put(w, o.east(3).up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, o.east(4).up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, o.east(5).up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, o.east(6).up(), Direction.EAST, Conveyor.Slope.FLAT);
        // пологий подъём на два блока
        BlockPos g = o.south(2);
        put(w, g, Direction.EAST, Conveyor.Slope.FLAT);
        put(w, g.east(1), Direction.EAST, Conveyor.Slope.UP_LOW);
        put(w, g.east(2), Direction.EAST, Conveyor.Slope.UP_HIGH);
        put(w, g.east(3).up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, g.east(4).up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, g.east(5).up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, g.east(6).up(), Direction.EAST, Conveyor.Slope.FLAT);
        // спуск
        BlockPos d = o.south(4);
        put(w, d.up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, d.east(1).up(), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, d.east(2), Direction.EAST, Conveyor.Slope.DOWN);
        put(w, d.east(3), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, d.east(4), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, d.east(5), Direction.EAST, Conveyor.Slope.FLAT);
        put(w, d.east(6), Direction.EAST, Conveyor.Slope.FLAT);
        settle(w, o.add(-1, 0, -1), o.add(6, 3, 6));
        ctx.assertTrue(w.getBlockState(o.east(3).up()).get(Conveyor.BACK), "belt after the ramp is fed from below");
        var steep = drop(w, o, Items.COAL);
        var gentle = drop(w, g, Items.STICK);
        var down = drop(w, d.up(), Items.IRON_INGOT);
        ctx.waitAndRun(75, () -> {
            ctx.assertTrue(steep.getX() > o.getX() + 3.3 && steep.getY() > o.getY() + 0.9, "steep ramp " + steep.getPos());
            ctx.assertTrue(gentle.getX() > g.getX() + 3.3 && gentle.getY() > g.getY() + 0.9, "gentle ramp " + gentle.getPos());
            ctx.assertTrue(down.getX() > d.getX() + 3.3 && down.getY() < d.getY() + 0.6, "down ramp " + down.getPos());
            ctx.complete();
        });
    }

    private static TrailerEntity tankTrailer(ServerWorld w, double x, double y, double z) {
        TrailerEntity t = Cars.TRAILER_TYPE.create(w);
        t.refreshPositionAndAngles(x, y, z, 0, 0);
        t.setup("tank", "steel", 0);
        w.spawnEntity(t);
        return t;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cars", tickLimit = 300)
    public void tankHose(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        var hose = net.minecraft.registry.Registries.ITEM.get(net.minecraft.util.Identifier.of("fyevuloil", "hose"));
        if (hose == Items.AIR) { ctx.complete(); return; } // без ФьевулНефти проверять нечего
        BlockPos at = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
        TrailerEntity a = tankTrailer(w, at.getX() + 0.5, at.getY(), at.getZ() + 8.5);
        TrailerEntity b = tankTrailer(w, at.getX() + 5.5, at.getY(), at.getZ() + 8.5);
        TrailerEntity plain = Cars.TRAILER_TYPE.create(w);
        plain.refreshPositionAndAngles(at.getX() + 10.5, at.getY(), at.getZ() + 8.5, 0, 0);
        plain.setup("tent", "steel", 0);
        w.spawnEntity(plain);
        ctx.assertTrue(plain.fuelCapacity() == 0, "tent trailer is not a tank");
        ctx.assertTrue(a.fuelAdd("DIESEL", 800) == 800 && a.fuelAmount() == 800, "fill source");
        ctx.assertTrue(a.fuelAdd("FUEL", 10) == 0, "no mixing");
        ctx.assertTrue(a.fuelAdd("OIL", 10) == 0, "only fuel and diesel");
        var p = ctx.createMockCreativeServerPlayerInWorld();
        p.setNoGravity(true);
        p.refreshPositionAndAngles(at.getX() + 3, at.getY(), at.getZ() + 8.5, 0, 0);
        p.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, new ItemStack(hose));
        ctx.assertTrue(Fuels.hose(p, net.minecraft.util.Hand.MAIN_HAND, a), "hose on source");
        ctx.assertTrue(Fuels.hose(p, net.minecraft.util.Hand.MAIN_HAND, b), "hose on target");
        ctx.assertFalse(Fuels.hose(p, net.minecraft.util.Hand.MAIN_HAND, plain), "hose ignores non-tank");
        ctx.runAtTick(30, () -> ctx.assertTrue(b.fuelAmount() > 0 && b.fuelAmount() < 800, "pours slowly: " + b.fuelAmount()));
        ctx.runAtTick(160, () -> {
            ctx.assertTrue(b.fuelAmount() == 800 && a.fuelAmount() == 0, "all moved: " + a.fuelAmount() + "/" + b.fuelAmount());
            ctx.assertTrue(b.fuelFluid().equals("DIESEL"), "fluid moved");
            // и обратно
            ctx.assertTrue(Fuels.hose(p, net.minecraft.util.Hand.MAIN_HAND, b), "hose on b");
            ctx.assertTrue(Fuels.hose(p, net.minecraft.util.Hand.MAIN_HAND, a), "hose on a");
        });
        ctx.runAtTick(290, () -> {
            ctx.assertTrue(a.fuelAmount() == 800 && b.fuelAmount() == 0, "back: " + a.fuelAmount() + "/" + b.fuelAmount());
            a.discard();
            b.discard();
            plain.discard();
            ctx.complete();
        });
    }
}
