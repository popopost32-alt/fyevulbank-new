package cars.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.item.ItemStack;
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

public final class CarsSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private volatile BlockPos base;

    private static void stand(ServerPlayerEntity p, double x, double y, double z, float yaw, float pitch) {
        p.getAbilities().flying = true;
        p.sendAbilitiesUpdate();
        p.teleport(p.getServerWorld(), x, y, z, yaw, pitch);
    }

    private void view(net.minecraft.server.MinecraftServer server, double x, double y, double z, float yaw, float pitch) {
        server.execute(() -> stand(server.getPlayerManager().getPlayerList().get(0), base.getX() + x, base.getY() + y,
            base.getZ() + z, yaw, pitch));
    }

    private static void shot(net.minecraft.client.MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private Station.Entity entity(net.minecraft.server.MinecraftServer server, int x) {
        ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
        return (Station.Entity) p.getServerWorld().getBlockEntity(base.add(x, 1, 0));
    }

    private void open(net.minecraft.server.MinecraftServer server, int x) {
        server.execute(() -> server.getPlayerManager().getPlayerList().get(0).openHandledScreen(entity(server, x)));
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
                base = p.getBlockPos().add(-30, -1, 14);
                Station.Core[] cores = {Cars.WHEEL_SHOP, Cars.BODY_SHOP, Cars.TRAILER_SHOP, Cars.ASSEMBLY_HALL};
                for (int i = 0; i < cores.length; i++) {
                    System.out.println("SMOKE build " + cores[i].kind + " "
                        + Station.build(w, base.add(i * 20, 0, 0), Direction.SOUTH, cores[i]));
                }
                stand(p, base.getX() + 0.5, base.getY() + 6, base.getZ() - 12, 0, 22);
            });
            if (ticks == 120) shot(client, "wheel_shop.png");
            if (ticks == 125) view(server, 20.5, 7, -14, 0, 24);
            if (ticks == 190) shot(client, "body_shop.png");
            if (ticks == 195) view(server, 40.5, 7, -14, 0, 24);
            if (ticks == 260) shot(client, "trailer_shop.png");
            if (ticks == 265) view(server, 60.5, 9, -16, 0, 26);
            if (ticks == 330) shot(client, "assembly_hall.png");
            if (ticks == 335) view(server, 60.5, 3, -4, 0, 14);
            if (ticks == 400) shot(client, "assembly_desk.png");
            if (ticks == 405) server.execute(() -> {
                var wheel = entity(server, 0);
                wheel.items.setStack(0, new ItemStack(Parts.steelSheet(), 4));
                wheel.items.setStack(1, new ItemStack(Parts.item("fyevuloil", "rubber"), 6));
                wheel.items.setStack(2, Parts.wheel(0, "steel"));
                wheel.progress = 40;
            });
            if (ticks == 407) view(server, 0.5, 1, -2, 0, 10);
            if (ticks == 410) open(server, 0);
            if (ticks == 440) shot(client, "gui_wheel.png");
            if (ticks == 445) client.execute(() -> client.setScreen(null));
            if (ticks == 450) server.execute(() -> {
                var hall = entity(server, 60);
                ItemStack wheels = Parts.wheel(1, "steel");
                wheels.setCount(6);
                hall.items.setStack(0, wheels);
                hall.items.setStack(1, Parts.body(Models.MODELS.get(1), "steel"));
                hall.items.setStack(2, Parts.trailer(Models.TRAILERS.get(2), "steel"));
                hall.choice = 1;
                hall.trailer = 2;
            });
            if (ticks == 452) view(server, 60.5, 1, -2, 0, 10);
            if (ticks == 455) open(server, 60);
            if (ticks == 485) shot(client, "gui_assembly.png");
            if (ticks == 490) client.execute(() -> ((StationScreen) client.currentScreen).startGame());
            if (ticks == 495) client.execute(() -> ((StationScreen) client.currentScreen).game().aim(120, 60, true));
            if (ticks == 520) shot(client, "game_start.png");
            if (ticks == 525) client.execute(() -> {
                var game = ((StationScreen) client.currentScreen).game();
                game.auto(4);
                game.aim(260, 90, true);
            });
            if (ticks == 560) shot(client, "game_mid.png");
            if (ticks == 565) client.execute(() -> {
                var game = ((StationScreen) client.currentScreen).game();
                game.auto(3);
                game.aim(160, 100, true);
            });
            if (ticks == 600) shot(client, "game_trailer.png");
            if (ticks == 605) client.execute(() -> ((StationScreen) client.currentScreen).game().auto(5));
            if (ticks == 625) shot(client, "game_done.png");
            if (ticks == 700) shot(client, "gui_after.png");
            if (ticks == 705) server.execute(() -> {
                var hall = entity(server, 60);
                System.out.println("SMOKE car " + hall.items.getStack(3));
            });
            if (ticks == 710) client.execute(() -> client.setScreen(null));
            if (ticks == 715) server.execute(() -> {
                var hall = entity(server, 60);
                hall.items.setStack(3, ItemStack.EMPTY);
                ItemStack wheels = Parts.wheel(0, "steel");
                wheels.setCount(4);
                hall.items.setStack(0, wheels);
                hall.items.setStack(1, Parts.body(Models.MODELS.get(0), "steel"));
                hall.choice = 0;
            });
            if (ticks == 720) open(server, 60);
            if (ticks == 750) client.execute(() -> ((StationScreen) client.currentScreen).startGame());
            if (ticks == 752) client.execute(() -> {
                var game = ((StationScreen) client.currentScreen).game();
                game.auto(2);
                game.aim(250, 120, true);
            });
            if (ticks == 790) shot(client, "game_car.png");
            if (ticks == 795) {
                System.out.println("SMOKE cars ok");
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
