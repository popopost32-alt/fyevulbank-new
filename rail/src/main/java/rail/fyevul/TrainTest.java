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
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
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
        int v200 = 0, coupe = 0;
        for (int i = 0; i < TrainModels.MODELS.size(); i++) {
            if (TrainModels.MODELS.get(i).id().equals("v200")) v200 = i;
            if (TrainModels.MODELS.get(i).id().equals("coupe")) coupe = i;
        }
        hall.choice = v200;
        ctx.assertTrue(!TrainStation.ready(hall.items, v200), "ready without parts");
        ItemStack bogies = TrainParts.bogie(1, "steel");
        bogies.setCount(1);
        hall.items.setStack(0, bogies);
        hall.items.setStack(1, TrainParts.body(TrainModels.MODELS.get(v200), "steel"));
        hall.items.setStack(2, TrainParts.power(TrainModels.Power.DIESEL));
        ctx.assertTrue(!TrainStation.ready(hall.items, v200), "one bogie is not enough");
        bogies.setCount(2);
        ctx.assertTrue(TrainStation.ready(hall.items, v200), "diesel locomotive parts");
        hall.items.setStack(2, TrainParts.power(TrainModels.Power.ELECTRIC));
        ctx.assertTrue(!TrainStation.ready(hall.items, v200), "wrong power unit");
        hall.items.setStack(2, TrainParts.power(TrainModels.Power.DIESEL));
        hall.items.setStack(0, TrainParts.bogie(0, "steel"));
        hall.items.getStack(0).setCount(2);
        ctx.assertTrue(!TrainStation.ready(hall.items, v200), "wagon bogies on a locomotive");
        hall.items.setStack(0, TrainParts.bogie(1, "steel"));
        hall.items.getStack(0).setCount(2);
        ctx.assertTrue(hall.finish(player), "finish locomotive");
        ItemStack train = hall.items.getStack(3);
        ctx.assertTrue(train.isOf(Rail.TRAIN) && TrainParts.data(train).getString("model").equals("v200"), "locomotive item " + train);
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

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train")
    public void catalogReal(TestContext ctx) {
        int ua = 0, ru = 0;
        for (TrainModels.Model m : TrainModels.MODELS) {
            ctx.assertTrue(!m.liveries().isEmpty(), "liveries " + m.id());
            ctx.assertTrue(m.pivot() < m.length() && m.length() > 8, "size " + m.id());
            if (m.country().equals("Украина")) ua++;
            if (m.country().equals("Россия")) ru++;
            TrainShapes.Mesh mesh = TrainShapes.mesh(m);
            ctx.assertTrue(mesh.q > 60, "mesh " + m.id() + " " + mesh.q);
            for (int q = 0; q < mesh.q; q++) {
                ctx.assertTrue(Float.isFinite(mesh.n[q * 3]) && Float.isFinite(mesh.n[q * 3 + 1]), "normal " + m.id());
                for (int i = 0; i < 4; i++) {
                    float x = mesh.v[q * 20 + i * 5], y = mesh.v[q * 20 + i * 5 + 1], z = mesh.v[q * 20 + i * 5 + 2];
                    ctx.assertTrue(Math.abs(x) <= 2.1f && y >= 0.2f && y <= 5.6f && Math.abs(z) <= m.length() / 2 + 1.3,
                        "bounds " + m.id() + " " + x + "," + y + "," + z);
                }
            }
        }
        ctx.assertTrue(ua == 2 && ru == 2, "politics: " + ua + " ukrainian, " + ru + " russian");
        ctx.complete();
    }

    private static TrackEntity layStraight(ServerWorld w, BlockPos b, double len) {
        double x = b.getX() + 0.5, y = b.getY(), z = b.getZ() + 0.5;
        Tracks.Result r = Tracks.build(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + len);
        if (!r.ok()) throw new IllegalStateException(r.message());
        return Tracks.near(w, x, y, z).get(0);
    }

    private static net.minecraft.nbt.NbtCompound data(String id, int livery) {
        return TrainParts.data(TrainParts.train(TrainModels.model(id), "steel", java.util.UUID.randomUUID(), livery, -1, -1));
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train", tickLimit = 400)
    public void placing(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos b = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        for (int dx = -3; dx <= 5; dx++) for (int dz = -4; dz <= 7; dz++) w.getChunk(b.add(dx * 16, 0, dz * 16));
        for (TrackEntity t : Tracks.near(w, b.getX(), b.getY(), b.getZ())) t.discard();
        for (TrainEntity t : w.getEntitiesByClass(TrainEntity.class, new net.minecraft.util.math.Box(b).expand(120), e -> true)) t.discard();
        layStraight(w, b, 70);
        var player = ctx.createMockPlayer(GameMode.CREATIVE);
        player.setYaw(0);
        double x = b.getX() + 0.5, y = b.getY(), z = b.getZ() + 0.5;
        ctx.assertTrue(Rolling.place(w, player, data("v200", 0), x + 9, y, z + 20) != null, "off the rails");
        String e1 = Rolling.place(w, player, data("v200", 0), x, y, z + 20);
        ctx.assertTrue(e1 == null, "locomotive placed: " + e1);
        String e2 = Rolling.place(w, player, data("coupe", 1), x, y, z + 21);
        ctx.assertTrue(e2 != null, "overlap refused");
        String e3 = Rolling.place(w, player, data("coupe", 1), x, y, z + 45);
        ctx.assertTrue(e3 == null, "coach next to it: " + e3);
        var list = w.getEntitiesByClass(TrainEntity.class, new net.minecraft.util.math.Box(b).expand(120), e -> true);
        ctx.assertTrue(list.size() == 2, "two trains " + list.size());
        TrainEntity loco = null, coach = null;
        for (TrainEntity t : list) { if (t.model().loco()) loco = t; else coach = t; }
        ctx.assertTrue(Math.abs(loco.getZ() - (z + 20)) < 0.6 && Math.abs(loco.getYaw()) < 1 && Math.abs(loco.getPitch()) < 1,
            "pose " + loco.getZ() + " " + loco.getYaw() + " " + loco.getPitch());
        ctx.assertTrue(coach.livery() == 1 && coach.main() == coach.model().livery(1).main(), "factory livery");
        // слишком короткий путь
        BlockPos far = b.add(30, 0, 0);
        for (int dz = -4; dz <= 7; dz++) w.getChunk(far.add(0, 0, dz * 16));
        layStraight(w, far, 8);
        ctx.assertTrue(Rolling.place(w, player, data("coupe", 0), far.getX() + 0.5, y, far.getZ() + 4.5) != null, "short track refused");
        // с другой стороны: курс по взгляду игрока
        player.setYaw(180);
        for (TrainEntity t : list) t.discard();
        ctx.assertTrue(Rolling.place(w, player, data("p36", 0), x, y, z + 30) == null, "steam placed");
        TrainEntity steam = w.getEntitiesByClass(TrainEntity.class, new net.minecraft.util.math.Box(b).expand(120), e -> !e.isRemoved()).get(0);
        ctx.assertTrue(Math.abs(Math.abs(steam.getYaw()) - 180) < 1, "faces the player's way " + steam.getYaw());
        // сохранение
        net.minecraft.nbt.NbtCompound nbt = new net.minecraft.nbt.NbtCompound();
        steam.getDataTracker().set(TrainEntity.MAIN, 0x336699);
        steam.writeNbt(nbt);
        TrainEntity copy = Rail.TRAIN_TYPE.create(w);
        copy.readNbt(nbt);
        ctx.assertTrue(copy.model().id().equals("p36") && copy.main() == 0x336699 && copy.customStripe() == -1, "nbt round trip");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train", tickLimit = 400)
    public void painting(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos b = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        for (int dx = -3; dx <= 5; dx++) for (int dz = -4; dz <= 7; dz++) w.getChunk(b.add(dx * 16, 0, dz * 16));
        for (TrackEntity t : Tracks.near(w, b.getX(), b.getY(), b.getZ())) t.discard();
        for (TrainEntity t : w.getEntitiesByClass(TrainEntity.class, new net.minecraft.util.math.Box(b).expand(120), e -> true)) t.discard();
        layStraight(w, b, 70);
        double x = b.getX() + 0.5, y = b.getY(), z = b.getZ() + 0.5;
        var player = ctx.createMockPlayer(GameMode.SURVIVAL);
        ctx.assertTrue(Rolling.place(w, player, data("lux", 0), x, y, z + 30) == null, "placed");
        TrainEntity t = w.getEntitiesByClass(TrainEntity.class, new net.minecraft.util.math.Box(b).expand(120), e -> true).get(0);
        // игрок сбоку, смотрит на вагон
        player.refreshPositionAndAngles(x + 5, y, z + 30, 90, 0);
        player.setYaw(90);
        player.setPitch(0);
        Vec3d eye = player.getEyePos();
        Object[] hit = Rolling.raycast(w, eye, Vec3d.fromPolar(player.getPitch(), player.getYaw()), 8);
        ctx.assertTrue(hit != null && Math.abs((Double) hit[1] - 3.5) < 0.2, "ray hits the hull: " + (hit == null ? "none" : String.valueOf(hit[1]))
            + " look " + Vec3d.fromPolar(player.getPitch(), player.getYaw()) + " py " + player.getYaw() + " eye " + eye + " train " + t.getPos() + " yaw " + t.getYaw() + " pitch " + t.getPitch() + " removed " + t.isRemoved());
        player.refreshPositionAndAngles(x + 5, y, z + 30 - 20, 90, 0);
        player.setYaw(90);
        player.setPitch(0);
        ctx.assertTrue(Rolling.raycast(w, player.getEyePos(), Vec3d.fromPolar(player.getPitch(), player.getYaw()), 8) == null, "ray misses beyond the ends");
        player.refreshPositionAndAngles(x + 5, y, z + 30, 90, 0);
        player.setYaw(90);
        player.setPitch(0);
        ItemStack dye = new ItemStack(Items.RED_DYE, 2);
        player.setStackInHand(Hand.MAIN_HAND, dye);
        ctx.assertTrue(Rolling.use(player, w, Hand.MAIN_HAND, Double.MAX_VALUE) == ActionResult.SUCCESS, "dye used");
        ctx.assertTrue(t.main() == 0xb02e26 && dye.getCount() == 1, "body is red " + Integer.toHexString(t.main()) + " left " + dye.getCount());
        ctx.assertTrue(Rolling.use(player, w, Hand.MAIN_HAND, 1.0) == ActionResult.PASS, "block in front of the train wins");
        player.setSneaking(true);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BLUE_DYE));
        Rolling.use(player, w, Hand.MAIN_HAND, Double.MAX_VALUE);
        ctx.assertTrue(t.stripe() == 0x3c44aa && t.main() == 0xb02e26, "stripe is blue");
        player.setSneaking(false);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Rail.PAINT));
        Rolling.use(player, w, Hand.MAIN_HAND, Double.MAX_VALUE);
        ctx.assertTrue(t.livery() == 1 && t.customMain() == -1 && t.customStripe() == -1, "kit: next livery, custom colours cleared");
        player.setSneaking(true);
        Rolling.use(player, w, Hand.MAIN_HAND, Double.MAX_VALUE);
        Rolling.use(player, w, Hand.MAIN_HAND, Double.MAX_VALUE);
        ctx.assertTrue(t.livery() == t.model().liveries().size() - 1, "kit backwards wraps " + t.livery());
        // ключ: присесть + клик снимает с путей и запоминает окраску
        t.getDataTracker().set(TrainEntity.MAIN, 0x123456);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Rail.WRENCH));
        Rolling.use(player, w, Hand.MAIN_HAND, Double.MAX_VALUE);
        ctx.assertTrue(t.isRemoved(), "picked up");
        ItemStack back = ItemStack.EMPTY;
        for (int i = 0; i < player.getInventory().size(); i++) if (player.getInventory().getStack(i).isOf(Rail.TRAIN)) back = player.getInventory().getStack(i);
        ctx.assertTrue(!back.isEmpty() && TrainParts.data(back).getInt("c1") == 0x123456
            && TrainParts.data(back).getString("model").equals("lux"), "train item keeps paint " + back);
        ctx.assertTrue(Rolling.place(w, player, TrainParts.data(back), x, y, z + 30) == null, "placed again");
        TrainEntity again = w.getEntitiesByClass(TrainEntity.class, new net.minecraft.util.math.Box(b).expand(120), e -> !e.isRemoved()).get(0);
        ctx.assertTrue(again.main() == 0x123456 && again.livery() == t.livery(), "paint survived");
        ctx.complete();
    }

    /** Из тамбура в тамбур по закрытым дверям купе должен быть проход для игрока 0.6×1.8 (сетка 5 см). */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "train")
    public void coachWalk(TestContext ctx) {
        for (String id : new String[] {"coupe", "platz", "lux", "rest"}) {
            java.util.List<double[]> solids = TrainShapes.built(TrainModels.model(id)).solids();
            int nx = 57, nz = 479; // x −1.4…1.4, z −11.95…11.95
            boolean[][] free = new boolean[nx][nz];
            for (int i = 0; i < nx; i++) for (int j = 0; j < nz; j++) {
                double x = -1.4 + i * 0.05, z = -11.95 + j * 0.05;
                boolean ok = true;
                for (double[] s : solids) {
                    if (s[4] > 1.05 && s[1] < 2.8 && x + 0.3 > s[0] && x - 0.3 < s[3] && z + 0.3 > s[2] && z - 0.3 < s[5]) { ok = false; break; }
                }
                free[i][j] = ok;
            }
            int[][] st = {{(int) Math.round((0.9 + 1.4) / 0.05), (int) Math.round((11.5 + 11.95) / 0.05)}};
            boolean[][] seen = new boolean[nx][nz];
            java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
            ctx.assertTrue(free[st[0][0]][st[0][1]], id + " start blocked");
            q.add(st[0]);
            seen[st[0][0]][st[0][1]] = true;
            while (!q.isEmpty()) {
                int[] c = q.poll();
                int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] dd : d) {
                    int a = c[0] + dd[0], b = c[1] + dd[1];
                    if (a < 0 || b < 0 || a >= nx || b >= nz || seen[a][b] || !free[a][b]) continue;
                    seen[a][b] = true;
                    q.add(new int[] {a, b});
                }
            }
            int ex = (int) Math.round((0.9 + 1.4) / 0.05), ez = (int) Math.round((-11.5 + 11.95) / 0.05);
            int wx = (int) Math.round((-0.9 + 1.4) / 0.05);
            StringBuilder pic = new StringBuilder();
            for (int j = nz - 1; j >= 0; j -= 4) {
                for (int i = 0; i < nx; i += 2) pic.append(!free[i][j] ? '#' : seen[i][j] ? '.' : '?');
                pic.append('\n');
            }
            ctx.assertTrue(seen[ex][ez], id + " no walk from front to rear vestibule\n" + pic);
            ctx.assertTrue(seen[wx][(int) Math.round((11.5 + 11.95) / 0.05)], id + " front vestibule left side unreachable\n" + pic);
            ctx.assertTrue(seen[wx][ez], id + " rear vestibule left side unreachable\n" + pic);
            System.out.println("WALK " + id + "\n" + pic);
        }
        ctx.complete();
    }
}
