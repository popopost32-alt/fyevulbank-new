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
    private volatile BlockPos column;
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

    private static void stand(ServerPlayerEntity p, double x, double y, double z, float yaw, float pitch) {
        p.getAbilities().flying = true;
        p.sendAbilitiesUpdate();
        p.teleport(p.getServerWorld(), x, y, z, yaw, pitch);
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
                place(w, p, Oil.TANK, menu);
                for (int x = 3; x <= 4; x++) {
                    w.setBlockState(menu.add(x, 0, 2), Oil.PIPES[2].getDefaultState());
                    w.setBlockState(menu.add(-x, 0, 2), Oil.PIPES[4].getDefaultState());
                }
                for (int side : new int[] {-1, 1}) {
                    Fuel.Barrel block = side > 0 ? Oil.DIESEL_BARREL : Oil.FUEL_BARREL;
                    w.setBlockState(menu.add(side * 6, 0, 1), block.getDefaultState());
                    block.onPlaced(w, menu.add(side * 6, 0, 1), block.getDefaultState(), p, ItemStack.EMPTY);
                }
                for (int side : new int[] {-1, 1}) {
                    var pipe = Oil.PIPES[side > 0 ? 2 : 4].getDefaultState();
                    for (int y = 1; y <= 3; y++) w.setBlockState(menu.add(side * 3, y, 2), pipe);
                    for (int x = 4; x <= 6; x++) w.setBlockState(menu.add(side * x, 3, 2), pipe);
                    w.removeBlock(menu.add(side * 4, 0, 2), false);
                    BlockPos end = menu.add(side * 6, 3, 2);
                    w.setBlockState(end, ((Pipes.PipeBlock) pipe.getBlock()).connected(w, end));
                }
                ((Big.TankEntity) w.getBlockEntity(menu)).accept(Fluid.DIESEL, 3000);
                BlockPos c = menu.add(2, 0, -6);
                column = c;
                w.setBlockState(c, Oil.COLUMN.getDefaultState());
                Oil.COLUMN.onPlaced(w, c, Oil.COLUMN.getDefaultState(), p, ItemStack.EMPTY);
                ItemStack[] items = {ItemStack.EMPTY, new ItemStack(Oil.CANISTER), new ItemStack(Oil.HOSE),
                    new ItemStack(Oil.COLUMN), new ItemStack(Oil.DIESEL_BARREL), new ItemStack(Oil.FUEL_BARREL)};
                for (int i = 0; i < items.length; i++) p.getInventory().setStack(i, items[i]);
                p.getInventory().selectedSlot = 0;
                stand(p, c.getX() + 0.1, c.getY(), c.getZ() - 1.3, 0, 22);
            });
            if (ticks == 140) shot(client, "nozzle_home.png");
            if (ticks == 150) server.execute(() -> stand(server.getPlayerManager().getPlayerList().get(0),
                column.getX() - 1.1, column.getY(), column.getZ() - 0.7, -50, 22));
            if (ticks == 200) shot(client, "nozzle_angle.png");
            if (ticks == 210) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                stand(p, column.getX() - 1.8, column.getY(), column.getZ() - 0.8, 0, 12);
                ((Fuel.ColumnEntity) p.getServerWorld().getBlockEntity(column)).use(p);
            });
            if (ticks == 270) shot(client, "nozzle_hand.png");
            if (ticks == 280) client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_FRONT);
            if (ticks == 330) shot(client, "nozzle_third.png");
            if (ticks == 332) client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            if (ticks == 333) server.execute(() -> stand(server.getPlayerManager().getPlayerList().get(0),
                column.getX() - 1.8, column.getY(), column.getZ() - 0.8, 75, 15));
            if (ticks == 344) shot(client, "nozzle_back.png");
            if (ticks == 345) {
                client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    p.getInventory().selectedSlot = 0;
                    stand(p, menu.getX() + 0.5, menu.getY() + 4, menu.getZ() - 10, 0, 18);
                });
            }
            if (ticks == 440) shot(client, "barrels.png");
            if (ticks == 450) server.execute(() -> stand(server.getPlayerManager().getPlayerList().get(0),
                menu.getX() + 11.5, menu.getY() + 3, menu.getZ() - 4, 45, 18));
            if (ticks == 520) shot(client, "barrel_side.png");
            if (ticks == 530) server.execute(() -> stand(server.getPlayerManager().getPlayerList().get(0),
                menu.getX() + 6.5, menu.getY() + 2.6, menu.getZ() - 5, 0, 18));
            if (ticks == 600) shot(client, "barrel_front.png");
            if (ticks == 610) {
                System.out.println("SMOKE oil ok");
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
