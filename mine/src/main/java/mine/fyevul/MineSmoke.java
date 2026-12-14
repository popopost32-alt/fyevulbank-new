package mine.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

public final class MineSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private volatile BlockPos ground;

    private static void shot(net.minecraft.client.MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private void view(net.minecraft.server.MinecraftServer server, int x, int y, int z, float yaw, float pitch) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), ground.getX() + x, ground.getY() + y, ground.getZ() + z, yaw, pitch);
        });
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
                    new GeneratorOptions(0L, false, false),
                    registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                    client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null || client.getServer() == null) return;
            ticks++;
            var server = client.getServer();
            if (ticks == 40) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                ServerWorld w = p.getServerWorld();
                w.setTimeOfDay(6000);
                ground = p.getBlockPos().down().add(0, 0, 8);
                Furnace.build(w, ground, Direction.SOUTH, Mine.SHEET_MILL);
                Furnace.build(w, ground.add(60, 0, 0), Direction.SOUTH, Mine.ROD_MILL);
                net.minecraft.item.Item[] items = {Mine.SHEET_MILL_ITEM, Mine.ROD_MILL_ITEM, Mine.STEEL, Mine.ALUMINIUM,
                    Mine.STEEL_SHEET, Mine.ALUMINIUM_SHEET, Mine.STEEL_ROD, Mine.ALUMINIUM_ROD};
                for (int i = 0; i < items.length; i++) p.getInventory().setStack(i, new ItemStack(items[i]));
                var mill = (Furnace.Entity) w.getBlockEntity(ground.up());
                mill.items.setStack(0, new ItemStack(Mine.STEEL, 40));
                p.teleport(w, ground.getX() + 0.5, ground.getY() + 1, ground.getZ() - 1.5, 0, 0);
            });
            if (ticks == 100) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                p.openHandledScreen((Furnace.Entity) p.getServerWorld().getBlockEntity(ground.up()));
            });
            if (ticks == 220) shot(client, "menu.png");
            if (ticks == 230) {
                client.player.closeHandledScreen();
                client.options.hudHidden = true;
                view(server, 16, 18, -14, 34, 34);
            }
            if (ticks == 380) shot(client, "sheet.png");
            if (ticks == 390) view(server, 76, 18, -14, 34, 34);
            if (ticks == 530) shot(client, "rod.png");
            if (ticks == 540) {
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
