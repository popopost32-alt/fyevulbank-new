package oil.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

public final class OilSmoke implements ClientModInitializer {
    private int ticks, clicks;
    private boolean started;
    private BlockPos menu;
    private volatile BlockPos site;
    private int built;

    private void view(net.minecraft.server.MinecraftServer server, int x, int y, int z, float yaw, float pitch) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), site.getX() + x, site.getY() + y, site.getZ() + z, yaw, pitch);
        });
    }

    private static void shot(net.minecraft.client.MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private static void place(ServerWorld w, ServerPlayerEntity p, Big.Core block, BlockPos at) {
        var state = block.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH);
        w.setBlockState(at, state);
        block.onPlaced(w, at, state, p, ItemStack.EMPTY);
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
                menu = p.getBlockPos().add(0, 0, 8);
                place(w, p, Oil.RUBBER_UNIT, menu);
                p.getInventory().setStack(0, new ItemStack(Oil.RUBBER_UNIT));
                p.getInventory().setStack(1, new ItemStack(Oil.RUBBER, 5));
                p.getInventory().setStack(2, new ItemStack(Oil.MACHINES[1]));
                ((MachineEntity) w.getBlockEntity(menu)).accept(Fluid.OIL, 2000);
                p.getAbilities().flying = true;
                p.sendAbilitiesUpdate();
                p.teleport(w, menu.getX() + 0.5, menu.getY() + 1, menu.getZ() - 2, 0, 10);
            });
            if (ticks == 90) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                p.getServerWorld().getBlockState(menu).onUse(p.getServerWorld(), p,
                    new BlockHitResult(menu.toCenterPos(), Direction.UP, menu, false));
            });
            if (client.currentScreen instanceof MachineScreen screen && ticks % 20 == 0) {
                client.interactionManager.clickButton(screen.getScreenHandler().syncId,
                    clicks++ == 0 ? MachineMenu.START : clicks < 4 ? MachineMenu.MORE : -1);
            }
            if (ticks == 240) shot(client, "menu.png");
            if (ticks == 250) {
                client.player.closeHandledScreen();
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    p.teleport(p.getServerWorld(), menu.getX() + 6.5, menu.getY() + 6, menu.getZ() - 5, 40, 30);
                });
            }
            if (ticks == 330) shot(client, "unit.png");
            if (ticks == 340) {
                System.out.println("SMOKE oil ok");
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
