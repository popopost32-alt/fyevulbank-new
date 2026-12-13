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
                p.getAbilities().flying = true;
                p.sendAbilitiesUpdate();
                p.teleport(w, p.getX(), 150, p.getZ(), 0, 10);
                menu = p.getBlockPos().add(0, 0, 6);
                place(w, p, Oil.WELL, menu.add(8, 0, 0));
                place(w, p, Oil.TANK, menu.add(-8, 0, 0));
                place(w, p, Oil.MACHINES[1], menu);
                for (int i = 0; i < 5; i++) place(w, p, Oil.MACHINES[i], menu.add(-16 + 8 * i, 0, 10));
                w.setBlockState(menu.add(-1, 0, 0), Oil.PIPES[0].getDefaultState());
                w.setBlockState(menu.add(1, 0, 0), Oil.PIPES[2].getDefaultState());
                w.setBlockState(menu.add(0, 0, -3), Oil.CHIMNEY.getDefaultState());
                ((MachineEntity) w.getBlockEntity(menu)).accept(Fluid.OIL, 2000);
                p.getInventory().setStack(1, new ItemStack(Oil.WELL));
                p.getInventory().setStack(2, new ItemStack(Oil.TANK));
                p.getInventory().setStack(3, new ItemStack(Oil.REFINERY));
                p.getInventory().setStack(4, new ItemStack(Oil.MACHINES[0]));
                p.getInventory().setStack(5, new ItemStack(Oil.PIPES[2]));
                p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Oil.SCANNER));
            });
            if (ticks == 140) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                ServerWorld w = p.getServerWorld();
                p.getMainHandStack().use(w, p, Hand.MAIN_HAND);
                p.teleport(w, menu.getX() + 0.5, menu.getY() + 1, menu.getZ() - 2, 0, 10);
                w.getBlockState(menu).onUse(w, p, new BlockHitResult(menu.toCenterPos(), Direction.UP, menu, false));
            });
            if (client.currentScreen instanceof MachineScreen screen && ticks % 20 == 0) {
                client.interactionManager.clickButton(screen.getScreenHandler().syncId,
                    clicks++ == 0 ? MachineMenu.START : MachineMenu.MORE);
            }
            if (ticks == 260) {
                int temp = client.currentScreen instanceof MachineScreen screen
                    ? screen.getScreenHandler().get(MachineMenu.TEMP) : -1;
                System.out.println("SMOKE oil well=" + OilClient.wellFrames + " tank=" + OilClient.tankFrames
                    + " machines=" + OilClient.machineFrames + " puffs=" + ChimneyBlock.puffs + " temp=" + temp);
                if (OilClient.wellFrames > 0 && OilClient.tankFrames > 0 && OilClient.machineFrames > 0 && ChimneyBlock.puffs > 0 && temp > 20) {
                    System.out.println("SMOKE oil ok");
                }
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    ServerWorld w = p.getServerWorld();
                    int x = p.getBlockX(), z = p.getBlockZ() + 300;
                    w.getChunk(x >> 4, z >> 4);
                    site = new BlockPos(x, w.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE, x, z) - 1, z);
                    w.setTimeOfDay(5000);
                    Refinery.start(w, site, Direction.SOUTH, null);
                    p.teleport(w, x, site.getY() + 62, z - 22, 0, 36);
                });
            }
            if (ticks > 280 && site != null && !Refinery.building() && built == 0) {
                built = ticks;
                client.options.hudHidden = true;
                client.options.getViewDistance().setValue(14);
                client.setScreen(null);
                view(server, 0, 62, -22, 0, 36);
            }
            if (built > 0 && ticks == built + 300) shot(client, "front.png");
            if (built > 0 && ticks == built + 320) view(server, 105, 66, 185, 139, 30);
            if (built > 0 && ticks == built + 560) shot(client, "back.png");
            if (built > 0 && ticks == built + 580) view(server, 34, 20, 4, 25, 20);
            if (built > 0 && ticks == built + 760) shot(client, "near.png");
            if (built > 0 && ticks == built + 800) {
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
