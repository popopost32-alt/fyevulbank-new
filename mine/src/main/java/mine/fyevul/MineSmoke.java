package mine.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

public final class MineSmoke implements ClientModInitializer {
    private int ticks, stage, mark;
    private boolean started;
    private volatile BlockPos site;

    private void view(net.minecraft.server.MinecraftServer server, int x, int y, int z, float yaw, float pitch) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), site.getX() + x, site.getY() + y, site.getZ() + z, yaw, pitch);
        });
    }

    private void dig(net.minecraft.server.MinecraftServer server, int dx, boolean iron) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            ServerWorld w = p.getServerWorld();
            int x = p.getBlockX() + dx, z = p.getBlockZ();
            w.getChunk(x >> 4, z >> 4);
            site = new BlockPos(x, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
            w.setTimeOfDay(6000);
            System.out.println("SMOKE site " + site);
            Quarry.start(w, site, Direction.SOUTH, iron, null);
        });
    }

    private static void shot(net.minecraft.client.MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!started) {
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("smoke",
                    new LevelInfo("smoke", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(12345L, true, false),
                    registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(WorldPresets.DEFAULT).value().createDimensionsRegistryHolder(),
                    client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null || client.getServer() == null) return;
            ticks++;
            var server = client.getServer();
            if (stage == 0 && ticks > 60) {
                client.options.hudHidden = true;
                client.options.getViewDistance().setValue(14);
                dig(server, 0, false);
                stage = 1;
            }
            if (stage == 1 && site != null && !Quarry.building()) {
                stage = 2;
                mark = ticks;
                client.setScreen(null);
                view(server, 0, 70, -4, 0, 46);
            }
            if (stage == 2 && ticks == mark + 300) shot(client, "coal.png");
            if (stage == 2 && ticks == mark + 320) view(server, -20, -6, 26, -12, 24);
            if (stage == 2 && ticks == mark + 520) shot(client, "coal_in.png");
            if (stage == 2 && ticks == mark + 540) {
                site = null;
                dig(server, 260, true);
                stage = 3;
            }
            if (stage == 3 && site != null && !Quarry.building()) {
                stage = 4;
                mark = ticks;
                view(server, 0, 70, -4, 0, 46);
            }
            if (stage == 4 && ticks == mark + 300) shot(client, "iron.png");
            if (stage == 4 && ticks == mark + 340) {
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
