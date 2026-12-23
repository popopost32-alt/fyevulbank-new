package rail.fyevul;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

/** Проверка в живой игре (INSIDE=1): заходим в пассажирские вагоны, смотрим изнутри, садимся и ложимся. */
public final class InteriorSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private final Map<Integer, Runnable> plan = new TreeMap<>();
    private volatile double bx, by, bz;

    private static final double[] WC = {9.4, 9.6, 9.4, -8.9, 9.4};
    private static final String[] COACHES = {"coupe", "platz", "lux", "rest", "coupe"};
    private static final double[] CZ = {-2.4, -1.1, -2.4, -1.6, -2.4};

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "SMOKE ok " : "SMOKE FAIL ") + what);
    }

    private static void shot(MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name, client.getFramebuffer(), text -> {});
    }

    private TrainEntity train(ServerWorld w) {
        List<TrainEntity> l = w.getEntitiesByClass(TrainEntity.class, new Box(bx - 40, by - 20, bz - 40, bx + 40, by + 20, bz + 80), e -> true);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Поставить игрока в точку системы модели вагона, взгляд по yaw модели. */
    private void at(MinecraftServer server, double x, double y, double z, double yaw, double pitch, boolean fly) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            ServerWorld w = p.getServerWorld();
            TrainEntity t = train(w);
            if (t == null) { check(false, "train missing"); return; }
            if (p.hasVehicle()) p.stopRiding();
            net.minecraft.util.math.Vec3d v = Interior.world(t, x, y, z);
            p.getAbilities().flying = fly;
            p.sendAbilitiesUpdate();
            p.teleport(w, v.x, v.y, v.z, (float) (t.getYaw() + yaw), (float) pitch);
        });
    }


    private void dbg(MinecraftServer server, MinecraftClient client, String n, int k) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            TrainEntity tr = train(p.getServerWorld());
            if (tr == null) return;
            double[] m = Interior.model(tr, p.getX(), p.getY(), p.getZ());
            String cl = "";
            if (client.player != null && client.world != null) {
                for (TrainEntity c : client.world.getEntitiesByClass(TrainEntity.class, client.player.getBoundingBox().expand(30), e -> true)) {
                    double[] cm = Interior.model(c, client.player.getX(), client.player.getY(), client.player.getZ());
                    cl += " client[model=" + c.model().id() + " interior=" + c.hasInterior() + " pos=" + cm[0] + "," + cm[1] + "," + cm[2] + " ground=" + client.player.isOnGround() + "]";
                }
            }
            System.out.println("SMOKE dbg " + n + " " + k + " srv=" + m[0] + "," + m[1] + "," + m[2] + " trainY=" + tr.getY() + " pitch=" + tr.getPitch() + cl);
        });
    }

    private void lay(MinecraftServer server, int i) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            ServerWorld w = p.getServerWorld();
            for (TrainEntity t : w.getEntitiesByClass(TrainEntity.class, new Box(bx - 100, by - 20, bz - 100, bx + 100, by + 20, bz + 100), e -> true)) t.discard();
            for (SeatEntity t : w.getEntitiesByClass(SeatEntity.class, new Box(bx - 100, by - 20, bz - 100, bx + 100, by + 20, bz + 100), e -> true)) t.discard();
            for (TrackEntity t : Tracks.near(w, bx, by, bz)) t.discard();
            // 5-я группа: путь вдоль оси x (поворот вагона на 90°), чтобы проверить ориентацию позы лёжа
            double ox = i == 4 ? 22.5 : 0, oz = i == 4 ? 60 : 0;
            Tracks.Result r = i == 4
                ? Tracks.build(w, Tracks.snapStart(w, bx, by, bz + oz, -90), bx + 45, by, bz + oz)
                : Tracks.build(w, Tracks.snapStart(w, bx, by, bz, 0), bx, by, bz + 45);
            check(r.ok(), "track " + r.message());
            String err = Rolling.place(w, p, TrainParts.data(TrainParts.train(TrainModels.model(COACHES[i]), "steel", UUID.randomUUID(), 0, -1, -1)),
                bx + ox, by, bz + (i == 4 ? oz : 22.5));
            check(err == null, "placed " + COACHES[i] + " " + err);
            TrainEntity t = train(w);
            check(t != null && t.hasInterior(), COACHES[i] + " has interior");
            check(t != null && !TrainShapes.built(t.model()).seats().isEmpty(), COACHES[i] + " has seats");
        });
    }

    private volatile int camId = -1;

    /** Третье лицо почти строго сверху: камера в 4 блоках над игроком, крыши нет. */
    private void side(MinecraftClient client, double yaw, double pitch) {
        client.execute(() -> {
            TrainRenderer.hideRoof = true;
            TrainRenderer.hideWalls = true;
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            if (client.player != null) { client.player.setPitch((float) pitch); client.player.setYaw((float) yaw); }
        });
    }

    private void dbgPose(MinecraftServer server, MinecraftClient client, String n) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            TrainEntity t = train(p.getServerWorld());
            if (t == null) return;
            double[] m = Interior.model(t, p.getX(), p.getY(), p.getZ());
            String cl = "";
            if (client.player != null) {
                double[] cm = Interior.model(t, client.player.getX(), client.player.getY(), client.player.getZ());
                cl = " client=" + cm[0] + "," + cm[1] + "," + cm[2] + " pose=" + client.player.getPose() + " veh=" + client.player.getVehicle();
            }
            if (p.getVehicle() instanceof SeatEntity se && se.lying() && !n.startsWith("platz")) {
                double f = Math.toRadians(se.getYaw());
                net.minecraft.util.math.Vec3d a = Interior.world(t, 0, 0, 0), b = Interior.world(t, -1, 0, 0);
                double dx = b.x - a.x, dz = b.z - a.z, hl = Math.hypot(dx, dz);
                double dot = (dx * -Math.cos(f) + dz * Math.sin(f)) / hl;
                check(dot > 0.99, n + " head points to the window side, dot=" + dot + " trainYaw=" + t.getYaw() + " seatYaw=" + se.getYaw());
            }
            System.out.println("SMOKE pose " + n + " srv=" + m[0] + "," + m[1] + "," + m[2] + " pose=" + p.getPose() + cl);
        });
    }

    private void view(MinecraftClient client) {
        client.execute(() -> {
            TrainRenderer.hideRoof = true;
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            if (client.player != null) { client.player.setPitch(78); client.player.setYaw(0); }
        });
    }


    /** Ближайшее к купе c место нужного вида; sx — на какой стороне вагона (-1 окно, 1 проход, 0 любая). */
    private static int findSeat(TrainEntity t, int kind, double c, int sx) {
        List<Interior.Seat> seats = TrainShapes.built(t.model()).seats();
        int best = -1;
        double bd = 1e9;
        for (int i = 0; i < seats.size(); i++) {
            Interior.Seat s = seats.get(i);
            if (s.kind() != kind || (sx < 0 && s.x() > 0.5) || (sx > 0 && s.x() < 0.5)) continue;
            double d = Math.abs(s.z() - c) + (s.z() < c ? 0 : 0.01);
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    private void sitOn(MinecraftServer server, int kind, boolean lie, String what, double c, int sx) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            TrainEntity t = train(p.getServerWorld());
            if (t == null) return;
            int i = findSeat(t, kind, c, sx);
            if (i < 0) { check(false, what + " no seat of kind " + kind); return; }
            Interior.Seat seat = TrainShapes.built(t.model()).seats().get(i);
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
            Rolling.sit(t, p, i, seat);
            check(p.getVehicle() instanceof SeatEntity s && s.lying() == lie, what + " seated");
            if (lie && p.getVehicle() instanceof SeatEntity s) {
                double[] m = Interior.model(t, p.getX(), p.getY(), p.getZ());
                System.out.println("SMOKE lie " + what + " player=" + m[0] + "," + m[1] + "," + m[2] + " seat=" + seat.x() + "," + seat.y() + "," + seat.z());
            }
        });
    }

    /** Переключить дверь купе кликом (так же, как пакет от клиента). */
    private void toggleDoor(MinecraftServer server, String n, double c, boolean expectOpen) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            TrainEntity t = train(p.getServerWorld());
            if (t == null) return;
            int i = findSeat(t, 3, c, 0);
            if (i < 0) { check(false, n + " no comp door"); return; }
            Rolling.use(t, p, i, TrainShapes.built(t.model()).seats().get(i));
            check(t.doorOpen((int) TrainShapes.built(t.model()).seats().get(i).yaw()) == expectOpen, n + " comp door " + (expectOpen ? "opens" : "closes"));
        });
    }

    /** Отдельная камера (невидимая подставка) в точке модели вагона: чтобы увидеть игрока со стороны. */
    private void cam(MinecraftServer server, MinecraftClient client, double x, double y, double z, double yaw, double pitch) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            ServerWorld w = p.getServerWorld();
            TrainEntity t = train(w);
            if (t == null) return;
            net.minecraft.util.math.Vec3d v = Interior.world(t, x, y - 1.7, z);
            net.minecraft.entity.decoration.ArmorStandEntity as = new net.minecraft.entity.decoration.ArmorStandEntity(w, v.x, v.y, v.z);
            as.setInvisible(true);
            as.setNoGravity(true);
            as.refreshPositionAndAngles(v.x, v.y, v.z, (float) (t.getYaw() + yaw), (float) pitch);
            w.spawnEntity(as);
            camId = as.getId();
        });
        client.execute(() -> { });
    }

    private void useCam(MinecraftClient client, boolean on) {
        if (!on || camId < 0 || client.world == null) {
            client.setCameraEntity(client.player);
            return;
        }
        net.minecraft.entity.Entity e = client.world.getEntityById(camId);
        if (e != null) client.setCameraEntity(e);
        else System.out.println("SMOKE FAIL camera entity missing");
    }

    private void clearCam(MinecraftServer server) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            for (net.minecraft.entity.decoration.ArmorStandEntity a : p.getServerWorld().getEntitiesByClass(net.minecraft.entity.decoration.ArmorStandEntity.class,
                new Box(bx - 100, by - 20, bz - 100, bx + 100, by + 20, bz + 100), e -> true)) a.discard();
        });
    }

    /** Камера напротив лежащего/сидящего на месте seat, в системе модели. */
    private void camFor(MinecraftServer server, MinecraftClient client, double c, int kind, int sx) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            TrainEntity t = train(p.getServerWorld());
            if (t == null) return;
            int i = findSeat(t, kind, c, sx);
            if (i < 0) return;
            Interior.Seat s = TrainShapes.built(t.model()).seats().get(i);
            if (s.x() > 0.5) cam(server, client, 0.05, s.y() + 1.15, s.z() - 0.2, -90, 38);
            else if (s.z() < c) cam(server, client, s.x() + 0.25, s.y() + 1.0, s.z() + 0.95, 180, 40);
            else cam(server, client, s.x() + 0.25, s.y() + 1.0, s.z() - 0.95, 0, 40);
        });
    }

    @Override public void onInitializeClient() {
        if (System.getenv("INSIDE") == null) return;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!started) {
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("inside",
                    new LevelInfo("inside", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(0L, false, false),
                    registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                    client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null || client.getServer() == null) return;
            ticks++;
            MinecraftServer server = client.getServer();
            if (ticks == 40) {
                schedule(client, server);
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    p.getServerWorld().setTimeOfDay(6000);
                    bx = Math.floor(p.getX()) + 0.5;
                    by = Math.floor(p.getY());
                    bz = Math.floor(p.getZ()) + 10.5;
                });
            }
            Runnable r = plan.get(ticks);
            if (r != null) r.run();
        });
    }

    private void schedule(MinecraftClient client, MinecraftServer server) {
        boolean yawOnly = "yaw".equals(System.getenv("INSIDE"));
        for (int g = 0; g < COACHES.length; g++) {
            if (yawOnly && g != 0 && g != 4) continue;
            int i = g, t = 80 + g * 420;
            String n = COACHES[g] + (g == 4 ? "90" : "");
            double c = CZ[g];
            plan.put(t, () -> { client.options.setPerspective(Perspective.FIRST_PERSON); lay(server, i); });
            // снаружи у двери: дверь должна открыться
            plan.put(t + 30, () -> at(server, 2.6, 0.2, 10.9, 90, 5, true));
            plan.put(t + 60, () -> {
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    TrainEntity tr = train(p.getServerWorld());
                    check(tr != null && tr.doorOpen(2), n + " door 2 opens");
                });
                shot(client, "in_" + n + "_door.png");
            });
            // в коридоре, на полу
            plan.put(t + 70, () -> at(server, 0.95, 1.6, -10.5, 0, 4, false));
            for (int k = 71; k < 100; k += 6) { int kk = k; plan.put(t + k, () -> dbg(server, client, n, kk)); }
            plan.put(t + 100, () -> {
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    TrainEntity tr = train(p.getServerWorld());
                    if (tr != null) {
                        double[] m = Interior.model(tr, p.getX(), p.getY(), p.getZ());
                        check(Math.abs(m[1] - 1.0) < 0.15, n + " stands on the floor, y=" + m[1]);
                        check(Interior.inside(tr, p.getPos()), n + " inside hull");
                    }
                });
                shot(client, "in_" + n + "_corr.png");
            });
            // в купе
            plan.put(t + 110, () -> at(server, 0.2, 1.6, c, 90, 12, false));
            plan.put(t + 140, () -> shot(client, "in_" + n + "_comp.png"));
            // снаружи через окно
            plan.put(t + 150, () -> at(server, -4.2, 2.2, c, -90, 10, true));
            plan.put(t + 180, () -> shot(client, "in_" + n + "_win.png"));
            // дверь купе: открыть и закрыть кликом
            boolean hasDoor = g == 0 || g == 2;
            plan.put(t + 185, () -> { if (hasDoor) toggleDoor(server, n, c, true); });
            plan.put(t + 195, () -> { if (hasDoor) shot(client, "in_" + n + "_cdoor.png"); });
            plan.put(t + 197, () -> { if (hasDoor) toggleDoor(server, n, c, false); });
            plan.put(t + 199, () -> { if (hasDoor) toggleDoor(server, n, c, true); });
            // сесть/лечь; смотрим сверху от третьего лица (крыша спрятана)
            boolean sleeper = g != 3;
            boolean topBerth = g < 2 || g == 4;
            plan.put(t + 205, () -> at(server, 0.2, 1.6, c, 0, 25, false));
            plan.put(t + 215, () -> sitOn(server, sleeper ? 1 : 0, false, n + " sit", c, -1));
            plan.put(t + 222, () -> view(client));
            plan.put(t + 240, () -> shot(client, "in_" + n + "_sit.png"));
            plan.put(t + 241, () -> side(client, -90, 4));
            plan.put(t + 243, () -> shot(client, "in_" + n + "_sitside.png"));
            plan.put(t + 244, () -> dbgPose(server, client, n + " sit"));
            plan.put(t + 245, () -> { if (sleeper) sitOn(server, 1, true, n + " lie", c, -1); });
            plan.put(t + 258, () -> { if (sleeper) shot(client, "in_" + n + "_lie.png"); });
            plan.put(t + 259, () -> { if (sleeper) dbgPose(server, client, n + " lie"); });
            plan.put(t + 285, () -> { if (topBerth) sitOn(server, 2, true, n + " top", c, -1); });
            plan.put(t + 312, () -> { if (topBerth) shot(client, "in_" + n + "_top.png"); });
            plan.put(t + 313, () -> { if (topBerth) side(client, -90, 4); });
            plan.put(t + 316, () -> { if (topBerth) shot(client, "in_" + n + "_topside.png"); });
            plan.put(t + 319, () -> { if (topBerth) side(client, 0, 0); });
            plan.put(t + 322, () -> { if (topBerth) shot(client, "in_" + n + "_topside2.png"); });
            plan.put(t + 317, () -> { if (topBerth) dbgPose(server, client, n + " top"); });
            plan.put(t + 330, () -> { if (i == 1) sitOn(server, 1, false, n + " side sit", c, 1); });
            plan.put(t + 338, () -> { if (i == 1) sitOn(server, 1, true, n + " side", c, 1); });
            plan.put(t + 360, () -> { if (i == 1) side(client, -90, 4); if (i == 1) shot(client, "in_" + n + "_side.png"); });
            // от первого лица лёжа (камера у подушки)
            plan.put(t + 262, () -> { if (sleeper) client.execute(() -> { TrainRenderer.hideRoof = false; TrainRenderer.hideWalls = false; client.options.setPerspective(Perspective.FIRST_PERSON); client.player.setPitch(-20); client.player.setYaw(0); }); });
            plan.put(t + 272, () -> { if (sleeper) shot(client, "in_" + n + "_lie1p.png"); });
            plan.put(t + 274, () -> { if (sleeper) view(client); });
            plan.put(t + 276, () -> { if (sleeper) side(client, -90, 4); });
            plan.put(t + 279, () -> { if (sleeper) shot(client, "in_" + n + "_lieside.png"); });
            plan.put(t + 280, () -> { if (sleeper) side(client, 0, 0); });
            plan.put(t + 283, () -> { if (sleeper) shot(client, "in_" + n + "_lieside2.png"); });
            plan.put(t + 370, () -> client.execute(() -> { TrainRenderer.hideRoof = false; TrainRenderer.hideWalls = false; client.options.setPerspective(Perspective.FIRST_PERSON); }));
            // туалет и купе проводника
            double wc = WC[g];
            plan.put(t + 376, () -> at(server, 0.15, 1.6, wc, 90, 12, false));
            plan.put(t + 388, () -> shot(client, "in_" + n + "_wc.png"));
            plan.put(t + 390, () -> { if (hasDoor) at(server, 0.15, 1.6, -9.4, 90, 12, false); });
            plan.put(t + 398, () -> { if (hasDoor) shot(client, "in_" + n + "_cab.png"); });
        }
        plan.put(80 + COACHES.length * 420, () -> {
            System.out.println("SMOKE inside done");
            client.scheduleStop();
        });
    }
}
