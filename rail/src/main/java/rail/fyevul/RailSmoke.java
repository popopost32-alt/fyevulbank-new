package rail.fyevul;

import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

/** Проверка в живой игре: пути, уклон, стрелка с лампами, перекрёсток — со скриншотами. */
public final class RailSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private final Map<Integer, Runnable> plan = new TreeMap<>();
    private volatile double bx, by, bz;

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "SMOKE ok " : "SMOKE FAIL ") + what);
    }

    private static void shot(MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private void cam(MinecraftServer server, double fx, double fy, double fz, double tx, double ty, double tz) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            double dx = tx - fx, dy = ty - fy, dz = tz - fz;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), fx, fy, fz, yaw, pitch);
        });
    }

    private void build(MinecraftServer server, String what, java.util.function.Consumer<ServerWorld> job) {
        server.execute(() -> {
            try {
                job.accept(server.getOverworld());
            } catch (Throwable t) {
                t.printStackTrace();
                check(false, what + " threw " + t);
            }
        });
    }

    /** Участки только этой сцены (сцены стоят в 40 блоках друг от друга). */
    private static java.util.List<TrackEntity> local(ServerWorld w, double x, double y, double z) {
        return Tracks.near(w, x, y, z).stream()
            .filter(t -> Math.abs(t.getX() - x) < 25).toList();
    }

    private static Tracks.Result lay(ServerWorld w, Tracks.Point from, double x, double y, double z, String what) {
        Tracks.Result r = Tracks.build(w, from, x, y, z);
        check(r.ok(), what + ": " + r.message());
        return r;
    }

    @Override public void onInitializeClient() {
        if (System.getenv("TRAINS") != null || System.getenv("FLEET") != null || System.getenv("INSIDE") != null) return;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!started) {
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("smoke",
                    new LevelInfo("smoke", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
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
                    by = p.getY();
                    bz = Math.floor(p.getZ()) + 0.5;
                });
            }
            Runnable r = plan.get(ticks);
            if (r != null) r.run();
        });
    }

    private void schedule(MinecraftClient client, MinecraftServer server) {
        // сцена 1: прямая, поворот 90°, прямая
        plan.put(60, () -> cam(server, bx + 10, by + 9, bz + 6, bx - 6, by, bz + 36));
        plan.put(110, () -> build(server, "scene1", w -> {
            double x = bx, y = by, z = bz + 8;
            Tracks.Result r = lay(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 24, "s1 straight");
            r = lay(w, r.next(), x - 12, y, z + 36, "s1 curve");
            lay(w, r.next(), x - 30, y, z + 36, "s1 straight 2");
            check(local(w, x, y, z).size() == 3, "s1 three segments");
        }));
        plan.put(190, () -> shot(client, "rail_1_curve.png"));
        // сцена 2: подъём 10%
        plan.put(200, () -> cam(server, bx + 58, by + 8, bz + 16, bx + 44, by + 2, bz + 38));
        plan.put(240, () -> build(server, "scene2", w -> {
            double x = bx + 40, y = by, z = bz + 8;
            Tracks.Result r = lay(w, Tracks.snapStart(w, x, y, z, 0), x, y + 3, z + 30, "s2 climb");
            r = lay(w, r.next(), x + 12, y + 3, z + 42, "s2 curve");
            lay(w, r.next(), x + 36, y + 1, z + 42, "s2 descent");
        }));
        plan.put(320, () -> shot(client, "rail_2_slope.png"));
        // сцена 3: две ветки от середины пути, стрелка
        plan.put(330, () -> cam(server, bx + 96, by + 10, bz + 16, bx + 79, by, bz + 38));
        plan.put(370, () -> build(server, "scene3", w -> {
            double x = bx + 80, y = by, z = bz + 8;
            lay(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 40, "s3 main");
            lay(w, Tracks.snapStart(w, x, y, z + 24, 0), x - 8, y, z + 52, "s3 left branch");
            lay(w, Tracks.snapStart(w, x, y, z + 24, 0), x + 8, y, z + 52, "s3 right branch");
            var segs = local(w, x, y, z);
            int sw = 0, off = 0;
            for (TrackEntity t : segs) {
                if (t.flag(TrackEntity.SWITCH_START)) sw++;
                if (t.flag(TrackEntity.OFF_START)) off++;
            }
            check(segs.size() == 4 && sw == 3 && off == 2, "s3 segments=" + segs.size() + " switch=" + sw + " off=" + off);
        }));
        plan.put(450, () -> shot(client, "rail_3_switch.png"));
        plan.put(452, () -> build(server, "toggle", w -> {
            String m = Tracks.toggleNear(w, bx + 80, by, bz + 32);
            check(m != null, "toggle " + m);
        }));
        plan.put(500, () -> shot(client, "rail_3_switch_toggled.png"));
        // крупно: лампы стрелки
        plan.put(505, () -> cam(server, bx + 84, by + 2.6, bz + 26, bx + 80, by, bz + 34));
        plan.put(560, () -> shot(client, "rail_4_lamps.png"));
        // вид от земли вдоль пути
        plan.put(565, () -> cam(server, bx + 80, by + 1.7, bz + 4, bx + 80, by + 1.2, bz + 44));
        plan.put(620, () -> shot(client, "rail_5_ground.png"));
        // игрок встаёт на путь и поднимается на его уровень
        plan.put(625, () -> server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), bx + 80, by + 1.5, bz + 14, 0, 20);
        }));
        plan.put(645, () -> server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            check(p.isOnGround() && Math.abs(p.getY() - (by + 0.25)) < 0.02, "player stands on the bed y=" + p.getY() + " ground=" + p.isOnGround());
        }));
        // сцена 4: перекрёсток трёх путей
        plan.put(650, () -> cam(server, bx + 146, by + 20, bz + 2, bx + 120, by, bz + 28));
        plan.put(690, () -> build(server, "scene4", w -> {
            double x = bx + 120, y = by, z = bz + 8;
            lay(w, Tracks.snapStart(w, x, y, z, 0), x, y, z + 40, "s4 north-south");
            lay(w, Tracks.snapStart(w, x - 20, y, z + 20, -90), x + 20, y, z + 20, "s4 east-west");
            lay(w, Tracks.snapStart(w, x - 15, y, z, -45), x + 15, y, z + 30, "s4 diagonal");
            check(local(w, x, y, z).size() == 3, "s4 three segments");
            for (TrackEntity t : local(w, x, y, z)) check(t.flags() == 0, "s4 crossing is no switch");
        }));
        plan.put(770, () -> shot(client, "rail_6_crossing.png"));
        plan.put(780, () -> {
            System.out.println("SMOKE rail done");
            client.scheduleStop();
        });
    }
}
