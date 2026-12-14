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
                place(w, p, Oil.TANK, menu);
                for (int x = 3; x <= 4; x++) {
                    w.setBlockState(menu.add(x, 0, 2), Oil.PIPES[2].getDefaultState());
                    w.setBlockState(menu.add(-x, 0, 2), Oil.PIPES[4].getDefaultState());
                }
                w.setBlockState(menu.add(5, 0, 2), Oil.DIESEL_BARREL.getDefaultState());
                w.setBlockState(menu.add(-5, 0, 2), Oil.FUEL_BARREL.getDefaultState());
                ((Big.TankEntity) w.getBlockEntity(menu)).accept(Fluid.DIESEL, 3000);
                BlockPos c = menu.add(5, 0, -2);
                w.setBlockState(c, Oil.COLUMN.getDefaultState());
                Oil.COLUMN.onPlaced(w, c, Oil.COLUMN.getDefaultState(), p, ItemStack.EMPTY);
                ItemStack red = new ItemStack(Oil.CANISTER), yellow = new ItemStack(Oil.CANISTER);
                Fuel.Canister.set(red, Fluid.FUEL, 60);
                Fuel.Canister.set(yellow, Fluid.DIESEL, 100);
                ItemStack[] items = {ItemStack.EMPTY, new ItemStack(Oil.CANISTER), yellow, red, new ItemStack(Oil.HOSE),
                    new ItemStack(Oil.COLUMN), new ItemStack(Oil.DIESEL_BARREL), new ItemStack(Oil.FUEL_BARREL)};
                for (int i = 0; i < items.length; i++) p.getInventory().setStack(i, items[i]);
                p.getInventory().selectedSlot = 0;
                p.teleport(w, c.getX() + 2.5, c.getY(), c.getZ() - 1.5, 20, 15);
                ((Fuel.ColumnEntity) w.getBlockEntity(c)).use(p);
            });
            if (ticks == 60) client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
            if (ticks == 160) shot(client, "hose.png");
            if (ticks == 170) {
                client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON);
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    p.getAbilities().flying = true;
                    p.sendAbilitiesUpdate();
                    p.teleport(p.getServerWorld(), menu.getX() + 0.5, menu.getY() + 4, menu.getZ() - 8, 0, 22);
                });
            }
            if (ticks == 260) shot(client, "barrels.png");
            if (ticks == 270) {
                System.out.println("SMOKE oil ok");
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
