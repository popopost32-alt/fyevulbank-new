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

    private static final String[] COACHES = {"coupe", "platz", "lux", "rest"};
    private static final double[] CZ = {-1.2, 0.0, -1.2, -3.2};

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
            Tracks.Result r = Tracks.build(w, Tracks.snapStart(w, bx, by, bz, 0), bx, by, bz + 45);
            check(r.ok(), "track " + r.message());
            String err = Rolling.place(w, p, TrainParts.data(TrainParts.train(TrainModels.model(COACHES[i]), "steel", UUID.randomUUID(), 0, -1, -1)),
                bx, by, bz + 22.5);
            check(err == null, "placed " + COACHES[i] + " " + err);
            TrainEntity t = train(w);
            check(t != null && t.hasInterior(), COACHES[i] + " has interior");
            check(t != null && !TrainShapes.built(t.model()).seats().isEmpty(), COACHES[i] + " has seats");
        });
    }

    private void sitOn(MinecraftServer server, MinecraftClient client, int kind, boolean lie, String what) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            TrainEntity t = train(p.getServerWorld());
            if (t == null) return;
            List<Interior.Seat> seats = TrainShapes.built(t.model()).seats();
            for (int i = 0; i < seats.size(); i++) {
                if (seats.get(i).kind() == kind) {
                    p.getAbilities().flying = false;
                    p.sendAbilitiesUpdate();
                    Rolling.sit(t, p, i, seats.get(i));
                    check(p.getVehicle() instanceof SeatEntity s && s.lying() == lie, what + " seated");
                    break;
                }
            }
            if (!p.hasVehicle()) check(false, what + " no seat of kind " + kind);
        });
        client.execute(() -> client.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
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
        for (int g = 0; g < COACHES.length; g++) {
            int i = g, t = 80 + g * 330;
            String n = COACHES[g];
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
            // сесть/лечь и посмотреть со стороны
            boolean sleeper = g < 2;
            plan.put(t + 190, () -> at(server, 0.2, 1.6, c, 90, 12, false));
            plan.put(t + 200, () -> sitOn(server, client, sleeper ? 1 : 0, false, n));
            plan.put(t + 215, () -> { if (sleeper) sitOn(server, client, 1, true, n + " lie"); });
            plan.put(t + 240, () -> shot(client, "in_" + n + (sleeper ? "_lie.png" : "_sit.png")));
            plan.put(t + 250, () -> { if (sleeper) sitOn(server, client, 2, true, n + " top"); });
            plan.put(t + 290, () -> { if (sleeper) shot(client, "in_" + n + "_top.png"); });
        }
        plan.put(80 + COACHES.length * 330, () -> {
            System.out.println("SMOKE inside done");
            client.scheduleStop();
        });
    }
}
