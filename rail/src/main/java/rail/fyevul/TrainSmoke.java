package rail.fyevul;

import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.MinecraftServer;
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

/** Проверка в живой игре (запуск с TRAINS=1): цеха поездов снаружи, окна станков и мини-игра сборки. */
public final class TrainSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private final Map<Integer, Runnable> plan = new TreeMap<>();
    private volatile BlockPos base = BlockPos.ORIGIN;

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "SMOKE ok " : "SMOKE FAIL ") + what);
    }

    private static void shot(MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private static int index(String id) {
        for (int i = 0; i < TrainModels.MODELS.size(); i++) if (TrainModels.MODELS.get(i).id().equals(id)) return i;
        return 0;
    }

    private void cam(MinecraftServer server, double fx, double fy, double fz, double tx, double ty, double tz) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            double dx = tx - fx, dy = ty - fy, dz = tz - fz;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
            p.teleport(p.getServerWorld(), fx, fy, fz, yaw, pitch);
        });
    }

    private TrainStation.Entity entity(MinecraftServer server, int hall) {
        ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
        return (TrainStation.Entity) p.getServerWorld().getBlockEntity(base.add(hall * 20, 1, 0));
    }

    /** Ставит игрока у пульта цеха и открывает окно. */
    private void open(MinecraftServer server, int hall) {
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            p.teleport(p.getServerWorld(), base.getX() + hall * 20 + 0.5, base.getY() + 1, base.getZ() - 2, 0, 10);
            p.openHandledScreen(entity(server, hall));
        });
    }

    private TrainScreen screen(MinecraftClient client) { return (TrainScreen) client.currentScreen; }

    @Override public void onInitializeClient() {
        if (System.getenv("TRAINS") == null) return;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!started) {
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("trains",
                    new LevelInfo("trains", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(0L, false, false),
                    registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                    client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null || client.getServer() == null) return;
            ticks++;
            MinecraftServer server = client.getServer();
            if (ticks == 40) {
                schedule(client, server);
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    ServerWorld w = p.getServerWorld();
                    w.setTimeOfDay(6000);
                    base = p.getBlockPos().add(-30, -1, 14);
                    TrainStation.Core[] cores = {Rail.BOGIE_SHOP, Rail.BODY_SHOP, Rail.POWER_SHOP, Rail.ASSEMBLY_HALL};
                    for (int i = 0; i < cores.length; i++) {
                        check(TrainStation.build(w, base.add(i * 20, 0, 0), Direction.SOUTH, cores[i]), "build " + cores[i].kind);
                    }
                });
            }
            Runnable r = plan.get(ticks);
            if (r != null) r.run();
        });
    }

    private void schedule(MinecraftClient client, MinecraftServer server) {
        String[] names = {"bogie_shop", "body_shop", "power_shop", "assembly_hall"};
        plan.put(90, () -> cam(server, base.getX() + 30, base.getY() + 7, base.getZ() - 24, base.getX() + 30, base.getY() + 3, base.getZ() + 6));
        plan.put(150, () -> shot(client, "hall_overview.png"));
        for (int i = 0; i < 4; i++) {
            int hall = i, t = 160 + i * 70;
            plan.put(t, () -> cam(server, base.getX() + hall * 20 + 12.5, base.getY() + 4, base.getZ() + 9,
                base.getX() + hall * 20, base.getY() + 3, base.getZ() + 9));
            plan.put(t + 50, () -> shot(client, "hall_" + names[hall] + ".png"));
        }
        // окна станков
        plan.put(450, () -> server.execute(() -> {
            var shop = entity(server, 0);
            shop.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 4));
            shop.items.setStack(1, new ItemStack(TrainParts.item("fyevulmine", "steel_rod"), 7));
            shop.items.setStack(2, TrainParts.bogie(0, "steel"));
            shop.progress = 60;
        }));
        plan.put(455, () -> open(server, 0));
        plan.put(485, () -> shot(client, "gui_bogie.png"));
        plan.put(490, () -> client.execute(() -> client.setScreen(null)));
        plan.put(495, () -> server.execute(() -> {
            var shop = entity(server, 1);
            shop.choice = index("lux");
            shop.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 30));
            shop.items.setStack(1, new ItemStack(Items.RED_CARPET, 9));
            shop.progress = 200;
        }));
        plan.put(500, () -> open(server, 1));
        plan.put(530, () -> shot(client, "gui_body.png"));
        plan.put(535, () -> client.execute(() -> client.setScreen(null)));
        plan.put(540, () -> server.execute(() -> {
            var shop = entity(server, 2);
            shop.choice = 2;
            shop.fuel = 700;
            shop.items.setStack(0, new ItemStack(TrainParts.steelSheet(), 12));
            shop.items.setStack(1, new ItemStack(TrainParts.item("fyevulmine", "steel_rod"), 20));
            shop.items.setStack(2, new ItemStack(Items.COAL, 5));
        }));
        plan.put(545, () -> open(server, 2));
        plan.put(575, () -> shot(client, "gui_power.png"));
        plan.put(580, () -> client.execute(() -> client.setScreen(null)));
        // сборка тепловоза
        plan.put(585, () -> server.execute(() -> {
            var hall = entity(server, 3);
            hall.choice = index("v200");
            ItemStack bogies = TrainParts.bogie(1, "steel");
            bogies.setCount(2);
            hall.items.setStack(0, bogies);
            hall.items.setStack(1, TrainParts.body(TrainModels.MODELS.get(index("v200")), "steel"));
            hall.items.setStack(2, TrainParts.power(TrainModels.Power.DIESEL));
        }));
        plan.put(590, () -> open(server, 3));
        plan.put(620, () -> shot(client, "gui_assembly.png"));
        plan.put(625, () -> client.execute(() -> screen(client).startGame()));
        plan.put(630, () -> client.execute(() -> {
            var s = screen(client);
            s.clickAt(20, 40, 0);
            check(s.game().holding() == 1, "click on the bogie bin takes a bogie, holding " + s.game().holding());
            s.clickAt(160, 100, 1);
            check(s.game().holding() == 0, "right click lets go");
            s.game().aim(130, 100, true);
        }));
        plan.put(660, () -> shot(client, "game_start.png"));
        plan.put(665, () -> client.execute(() -> {
            var g = screen(client).game();
            g.auto(2);
            g.aim(200, 100, true);
        }));
        plan.put(700, () -> shot(client, "game_mid.png"));
        plan.put(705, () -> client.execute(() -> {
            var g = screen(client).game();
            g.auto(1);
            g.aim(180, 110, true);
        }));
        plan.put(740, () -> shot(client, "game_body.png"));
        plan.put(745, () -> client.execute(() -> screen(client).game().auto(1)));
        plan.put(765, () -> shot(client, "game_done.png"));
        plan.put(820, () -> server.execute(() -> {
            var hall = entity(server, 3);
            check(hall.items.getStack(3).isOf(Rail.TRAIN), "locomotive handed out: " + hall.items.getStack(3));
        }));
        // сборка вагона-купе
        plan.put(825, () -> server.execute(() -> {
            var hall = entity(server, 3);
            hall.items.setStack(3, ItemStack.EMPTY);
            hall.choice = index("coupe");
            ItemStack bogies = TrainParts.bogie(0, "steel");
            bogies.setCount(2);
            hall.items.setStack(0, bogies);
            hall.items.setStack(1, TrainParts.body(TrainModels.MODELS.get(index("coupe")), "steel"));
        }));
        plan.put(830, () -> open(server, 3));
        plan.put(860, () -> client.execute(() -> screen(client).startGame()));
        plan.put(865, () -> client.execute(() -> {
            var g = screen(client).game();
            g.auto(2);
            g.aim(190, 100, true);
        }));
        plan.put(900, () -> shot(client, "game_coach.png"));
        plan.put(910, () -> {
            System.out.println("SMOKE trains done");
            client.scheduleStop();
        });
    }
}
