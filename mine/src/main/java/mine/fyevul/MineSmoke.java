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
                Furnace.build(w, ground, Direction.SOUTH, Mine.FURNACE);
                Furnace.build(w, ground.add(70, 0, 0), Direction.SOUTH, Mine.ALU_FURNACE);
                p.getInventory().setStack(0, new ItemStack(Mine.STEEL_FURNACE));
                p.getInventory().setStack(1, new ItemStack(Mine.ALU_FURNACE_ITEM));
                var furnace = (Furnace.Entity) w.getBlockEntity(ground.up());
                furnace.items.setStack(0, new ItemStack(Items.RAW_IRON, 40));
                furnace.items.setStack(1, new ItemStack(Items.COAL, 40));
                p.teleport(w, ground.getX() + 0.5, ground.getY() + 1, ground.getZ() - 1.5, 0, 0);
            });
            if (ticks == 100) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                p.openHandledScreen((Furnace.Entity) p.getServerWorld().getBlockEntity(ground.up()));
            });
            if (ticks == 160) shot(client, "menu.png");
            if (ticks == 170) {
                client.player.closeHandledScreen();
                client.options.hudHidden = true;
                view(server, 30, 30, -26, 38, 16);
            }
            if (ticks == 330) shot(client, "blast.png");
            if (ticks == 340) view(server, -36, 28, 38, -124, 18);
            if (ticks == 440) shot(client, "blast_side.png");
            if (ticks == 450) view(server, 98, 30, -20, 33, 24);
            if (ticks == 590) shot(client, "alu.png");
            if (ticks == 610) {
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
