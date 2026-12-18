package cars.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

/** Выставка всех моделей: ряды по 6 машин, снимки спереди и сзади. Работает только при LINEUP=1. */
public final class LineupSmoke implements ClientModInitializer {
    private static final int COLS = 2, GAP = 30;
    private int ticks;
    private boolean started;
    private volatile BlockPos base;

    private static void shot(net.minecraft.client.MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private void look(net.minecraft.server.MinecraftServer server, double x, double y, double z, double tx, double ty, double tz) {
        server.execute(() -> {
            double dx = tx - x, dy = ty - y, dz = tz - z;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), base.getX() + x, base.getY() + y, base.getZ() + z, yaw, pitch);
        });
    }

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (System.getenv("LINEUP") == null) return;
            if (!started) {
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("lineup",
                    new LevelInfo("lineup", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(0L, false, false),
                    registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                    client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null || client.getServer() == null) return;
            ticks++;
            var server = client.getServer();
            int rows = (Models.MODELS.size() + COLS - 1) / COLS;
            if (ticks == 40) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                p.getServerWorld().setTimeOfDay(6000);
                base = p.getBlockPos().add(-20, -1, 0);
                for (int i = 0; i < Models.MODELS.size(); i++) {
                    Models.Model model = Models.MODELS.get(i);
                    CarEntity car = (model.truck() ? Cars.TRUCK_TYPE : Cars.CAR_TYPE).create(p.getServerWorld());
                    car.refreshPositionAndAngles(base.getX() + 0.5 + i % COLS * 7.5, base.getY() + 1,
                        base.getZ() + 0.5 + i / COLS * GAP, 0, 0);
                    car.setup(model, "", "steel", java.util.UUID.randomUUID(), 10, 0);
                    p.getServerWorld().spawnEntity(car);
                }
            });
            // для каждого ряда: спереди-справа, затем сзади-слева
            for (int r = 0; r < rows; r++) {
                int front = 80 + r * 80, rear = front + 40;
                double cx = 0.5 + (COLS - 1) * 3.75, rz = 0.5 + r * GAP;
                int row = r;
                if (ticks == front) look(server, cx + 6.5, 2.8, rz + 9, cx, 0.9, rz);
                if (ticks == front + 25) shot(client, "lu_front_" + row + ".png");
                if (ticks == rear) look(server, cx - 6.5, 2.8, rz - 9, cx, 0.9, rz);
                if (ticks == rear + 25) shot(client, "lu_rear_" + row + ".png");
            }
            if (ticks == 80 + rows * 80 + 60) {
                System.out.println("SMOKE lineup done");
                client.scheduleStop();
            }
        });
    }
}
