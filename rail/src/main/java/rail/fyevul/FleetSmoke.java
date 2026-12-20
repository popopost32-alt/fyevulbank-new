package rail.fyevul;

import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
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

/** Проверка в живой игре (FLEET=1): все модели поездов на путях, по четыре на снимок, и покраска. */
public final class FleetSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private final Map<Integer, Runnable> plan = new TreeMap<>();
    private volatile double bx, by, bz;

    private static final String[][] GROUPS = {
        {"t3", "hunslet", "d51", "qj"}, {"br01", "p36", "mallard", "v200"}, {"deltic", "class66", "df200", "wdm3a"},
        {"te116", "br101", "re460", "bb26000"}, {"ep20", "e5", "crh380a", "hrcs2"}, {"coupe", "platz", "lux", "rest"},
        {"boxcar", "flat", "gondola", "tanker"}, {"hopper", "reefer", "coupe:1", "coupe:2:red"}};

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "SMOKE ok " : "SMOKE FAIL ") + what);
    }

    private static void shot(MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name, client.getFramebuffer(), text -> {});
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

    private void lay(MinecraftServer server, int group) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            ServerWorld w = p.getServerWorld();
            for (TrainEntity t : w.getEntitiesByClass(TrainEntity.class, new Box(bx - 100, by - 20, bz - 100, bx + 100, by + 20, bz + 100), e -> true)) t.discard();
            for (TrackEntity t : Tracks.near(w, bx, by, bz)) t.discard();
            int placed = 0;
            String[] ids = GROUPS[group];
            for (int i = 0; i < ids.length; i++) {
                double x = bx + i * 8;
                Tracks.Result r = Tracks.build(w, Tracks.snapStart(w, x, by, bz, 0), x, by, bz + 45);
                check(r.ok(), "track " + group + "/" + i + " " + r.message());
                String[] parts = ids[i].split(":");
                int livery = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
                String err = Rolling.place(w, p, TrainParts.data(TrainParts.train(TrainModels.model(parts[0]), "steel", UUID.randomUUID(),
                    livery, -1, -1)), x, by, bz + 22.5);
                check(err == null, "placed " + ids[i] + " " + err);
                if (err == null) placed++;
            }
            for (TrainEntity t : w.getEntitiesByClass(TrainEntity.class, new Box(bx - 100, by - 20, bz - 100, bx + 100, by + 20, bz + 100), e -> true)) {
                if (t.model().id().equals("coupe") && t.livery() == 2) {
                    t.getDataTracker().set(TrainEntity.MAIN, 0xb02e26);
                    t.getDataTracker().set(TrainEntity.STRIPE, 0xfed83d);
                }
            }
            check(placed == ids.length, "group " + group + " placed " + placed);
        });
    }

    @Override public void onInitializeClient() {
        if (System.getenv("FLEET") == null) return;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!started) {
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("fleet",
                    new LevelInfo("fleet", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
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
        for (int g = 0; g < GROUPS.length; g++) {
            int group = g, t = 80 + g * 150;
            plan.put(t, () -> cam(server, bx - 22, by + 12, bz - 12, bx + 12, by + 2, bz + 22));
            plan.put(t + 40, () -> lay(server, group));
            plan.put(t + 100, () -> shot(client, "fleet_" + group + ".png"));
        }
        plan.put(80 + GROUPS.length * 150, () -> {
            System.out.println("SMOKE fleet done");
            client.scheduleStop();
        });
    }
}
