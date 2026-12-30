package cars.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

/** Проверочные снимки: салон и вид снаружи у нескольких моделей, асфальтовый полублок. Работает при CHECK=1. */
public final class CarsCheck implements ClientModInitializer {
    private static final String[] IDS = {"zhiguli9", "granta", "patriot", "phantom", "aventador", "bmwm2", "zubr53"};
    private int ticks;
    private boolean started;
    private int idle;
    private volatile BlockPos base;

    private static void shot(net.minecraft.client.MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private void look(net.minecraft.server.MinecraftServer server, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
        p.getAbilities().flying = true;
        p.sendAbilitiesUpdate();
        p.teleport(p.getServerWorld(), base.getX() + x, base.getY() + y, base.getZ() + z, yaw, pitch);
    }

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (System.getenv("CHECK") == null) return;
            if (!started) {
                if (ticks % 50 == 0) System.out.println("SMOKE waiting " + ticks + " overlay=" + client.getOverlay() + " screen=" + client.currentScreen);
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("check",
                    new LevelInfo("check", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(0L, false, false),
                    registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                    client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null || client.getServer() == null) {
                if (++idle % 100 == 0) System.out.println("SMOKE idle " + idle + " world=" + client.world + " player=" + client.player);
                return;
            }
            ticks++;
            if (ticks % 100 == 0) System.out.println("SMOKE tick " + ticks);
            var server = client.getServer();
            if (ticks == 40) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                p.getServerWorld().setTimeOfDay(6000);
                base = p.getBlockPos().add(0, -1, 10);
                var w = p.getServerWorld();
                for (BlockPos q : BlockPos.iterate(base.add(-10, 1, -10), base.add(110, 8, 40))) w.setBlockState(q, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
            });
            // по 170 тиков на модель
            for (int i = 0; i < IDS.length; i++) {
                int t0 = 100 + i * 170;
                String id = IDS[i];
                double x = 6 + i * 14;
                if (ticks == t0 - 1) {
                    Gearbox.chosen = !id.equals("granta");   // у Granta покажем окно выбора
                    Gearbox.manual = id.equals("zubr53");
                    client.execute(() -> { if (Gearbox.chosen) client.setScreen(null); });
                }
                if (ticks == t0) server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    p.getInventory().clear();
                    Models.Model model = Models.model(id);
                    CarEntity car = (model.truck() ? Cars.TRUCK_TYPE : Cars.CAR_TYPE).create(p.getServerWorld());
                    car.refreshPositionAndAngles(base.getX() + x, base.getY() + 1, base.getZ() + 6.5, 0, 0);
                    car.setup(model, model.truck() ? "tank" : "", "steel", java.util.UUID.randomUUID(), 30, 0);
                    p.getServerWorld().spawnEntity(car);
                    p.getInventory().insertStack(Parts.key(model, car.carId));
                    p.getAbilities().flying = false;
                    p.startRiding(car, true);
                    car.command(p, CarEntity.CMD_ENGINE);
                });
                if (ticks == t0 + 5) client.execute(() -> {
                    client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
                    client.player.setYaw(0);
                    client.player.setPitch(10);
                });
                if (ticks == t0 + 35) shot(client, "in_" + id + "_fp.png");
                if (ticks == t0 + 37) client.execute(() -> {
                    CarRenderer.xray = true;
                    client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
                    client.player.setYaw(80);
                    client.player.setPitch(6);
                });
                if (ticks == t0 + 70) shot(client, "in_" + id + "_tp.png");
                if (ticks == t0 + 72) client.execute(() -> {
                    CarRenderer.xray = false;
                    client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
                });
                if (ticks == t0 + 75) server.execute(() -> {
                    server.getPlayerManager().getPlayerList().get(0).stopRiding();
                    look(server, x + 9, 4, 14, x, 1.4, 6.5);
                });
                if (ticks == t0 + 110) shot(client, "ex_" + id + ".png");
                if (ticks == t0 + 112) server.execute(() -> look(server, x - 7, 3.5, -1, x, 1.2, 6.5));
                if (ticks == t0 + 145) shot(client, "ex2_" + id + ".png");
            }
            int tail = 100 + IDS.length * 170;
            if (ticks == tail) server.execute(() -> {
                var w = server.getPlayerManager().getPlayerList().get(0).getServerWorld();
                var slab = net.minecraft.registry.Registries.BLOCK.get(Identifier.of("fyevuloil", "asphalt_slab"));
                var full = net.minecraft.registry.Registries.BLOCK.get(Identifier.of("fyevuloil", "asphalt"));
                IntProperty mark = (IntProperty) slab.getStateManager().getProperty("mark");
                for (int dx = 0; dx < 8; dx++) {
                    for (int dz = 0; dz < 5; dz++) {
                        BlockState st = (dz == 2 ? full : slab).getDefaultState();
                        int m = dz == 2 ? (dx % 7) + 1 : dx % 8;
                        w.setBlockState(base.add(90 + dx, 0, 4 + dz), st.with(mark, m), 3);
                    }
                }
                System.out.println("SMOKE slab " + slab + " " + full);
                look(server, 94, 6, 12, 94, 0, 6);
            });
            if (ticks == tail + 40) shot(client, "asphalt_slab.png");
            String[] kinds = {"timber", "tent", "bulk", "tank"};
            if (ticks == tail + 45) server.execute(() -> {
                var p = server.getPlayerManager().getPlayerList().get(0);
                for (int i = 0; i < kinds.length; i++) {
                    TrailerEntity tr = Cars.TRAILER_TYPE.create(p.getServerWorld());
                    tr.refreshPositionAndAngles(base.getX() + 60, base.getY() + 1, base.getZ() + 6.5 + 20 * i, 0, 0);
                    tr.setup(kinds[i], "steel", 0);
                    p.getServerWorld().spawnEntity(tr);
                    if (i == 3) tr.fuelAdd("DIESEL", 5000);
                }
            });
            for (int i = 0; i < kinds.length; i++) {
                final int n = i;
                int t = tail + 60 + i * 80;
                double zc = 6.5 + 20 * i;
                if (ticks == t) server.execute(() -> look(server, 46, 3.5, zc, 60, 2.2, zc));
                if (ticks == t + 12) shot(client, "tr_" + kinds[n] + "_side.png");
                if (ticks == t + 14) server.execute(() -> look(server, 68, 3.5, zc - 17, 60, 2.2, zc - 5));
                if (ticks == t + 26) shot(client, "tr_" + kinds[n] + "_rear.png");
                if (ticks == t + 28) server.execute(() -> look(server, 52, 1.3, zc - 8.5, 60, 0.7, zc - 3.4));
                if (ticks == t + 40) shot(client, "tr_" + kinds[n] + "_wheels.png");
            }
            if (ticks == tail + 60 + kinds.length * 80 + 20) {
                System.out.println("SMOKE check done");
                client.scheduleStop();
            }
        });
    }
}
