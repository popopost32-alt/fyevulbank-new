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

    private int countKeys(net.minecraft.server.MinecraftServer server) {
        var inv = server.getPlayerManager().getPlayerList().get(0).getInventory();
        int n = 0;
        for (int i = 0; i < inv.size(); i++) if (Cars.isKey(inv.getStack(i))) n++;
        return n;
    }

    /** Ставит машину рядом, сажает игрока за руль, заводит мотор, включает фары, дворники и левый поворотник. */
    private CarEntity drive(ServerPlayerEntity p, Models.Model model, String trailer, double x, double z, double fuel) {
        CarEntity car = (model.truck() ? Cars.TRUCK_TYPE : Cars.CAR_TYPE).create(p.getServerWorld());
        car.refreshPositionAndAngles(base.getX() + x, base.getY() + 1, base.getZ() + z, 0, 0);
        car.setup(model, trailer, "steel", java.util.UUID.randomUUID(), (float) fuel, 0);
        p.getServerWorld().spawnEntity(car);
        p.getInventory().insertStack(Parts.key(model, car.carId));
        p.startRiding(car, true);
        car.command(p, CarEntity.CMD_ENGINE);
        car.command(p, CarEntity.CMD_HEAD);
        car.command(p, CarEntity.CMD_WIPERS);
        car.command(p, CarEntity.CMD_LEFT);
        return car;
    }

    private void spawnTruck(net.minecraft.server.MinecraftServer server, String trailer, double x) {
        var p = server.getPlayerManager().getPlayerList().get(0);
        CarEntity truck = (CarEntity) Cars.TRUCK_TYPE.create(p.getServerWorld());
        truck.refreshPositionAndAngles(base.getX() + x, base.getY() + 1, base.getZ() + 44.5, 0, 0);
        truck.setup(Models.MODELS.get(1), trailer, trailer.equals("tent") ? "alu" : "steel", java.util.UUID.randomUUID(), 100, 0);
        truck.setTrailerYaw(15);
        p.getServerWorld().spawnEntity(truck);
    }

    /** Камера в точке (от начала застройки), смотрит на цель. */
    private void look(net.minecraft.server.MinecraftServer server, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        stand(server.getPlayerManager().getPlayerList().get(0), base.getX() + x, base.getY() + y, base.getZ() + z, yaw, pitch);
    }

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (System.getenv("LINEUP") != null || System.getenv("CHECK") != null) return;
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
                Station.Core[] cores = {Cars.WHEEL_SHOP, Cars.BODY_SHOP, Cars.TRAILER_SHOP, Cars.ASSEMBLY_HALL, Cars.ENGINE_SHOP};
                for (int i = 0; i < cores.length; i++) {
                    System.out.println("SMOKE build " + cores[i].kind + " "
                        + Station.build(w, base.add(i * 20, 0, 0), Direction.SOUTH, cores[i]));
                }
                Station.Core[] row = {Cars.WHEEL_SHOP, Cars.BODY_SHOP, Cars.ENGINE_SHOP, Cars.ASSEMBLY_HALL};
                for (int i = 0; i < row.length; i++) {
                    System.out.println("SMOKE row " + row[i].kind + " "
                        + Station.build(w, base.add(i * 13, 0, -45), Direction.SOUTH, row[i]));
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
                hall.items.setStack(3, Parts.engine(1));
                hall.choice = 1;
                hall.trailer = 2;
            });
            if (ticks == 452) view(server, 60.5, 1, -2, 0, 10);
            if (ticks == 455) open(server, 60);
            if (ticks == 485) shot(client, "gui_assembly.png");
            if (ticks == 490) client.execute(() -> ((StationScreen) client.currentScreen).startGame());
            if (ticks == 492) client.execute(() -> {
                var screen = (StationScreen) client.currentScreen;
                screen.clickAt(20, 40, 0);
                System.out.println("SMOKE click hold " + screen.game().holding());
                screen.clickAt(160, 100, 1);
                System.out.println("SMOKE click cancelled " + screen.game().holding());
            });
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
                System.out.println("SMOKE car " + hall.items.getStack(4) + " keys " + countKeys(server));
            });
            if (ticks == 710) client.execute(() -> client.setScreen(null));
            if (ticks == 715) server.execute(() -> {
                var hall = entity(server, 60);
                hall.items.setStack(4, ItemStack.EMPTY);
                hall.items.setStack(3, Parts.engine(0));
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
            if (ticks == 795) view(server, 80.5, 7, -14, 0, 24);
            if (ticks == 860) shot(client, "engine_shop.png");
            if (ticks == 865) {
                server.execute(() -> {
                    var shop = entity(server, 80);
                    shop.items.setStack(0, new ItemStack(Parts.steelSheet(), 5));
                    shop.items.setStack(1, new ItemStack(Parts.item("fyevulmine", "steel_rod"), 10));
                    shop.items.setStack(2, new ItemStack(net.minecraft.item.Items.COAL, 5));
                    shop.fuel = 340;
                    shop.progress = 90;
                });
                view(server, 80.5, 1, -2, 0, 10);
            }
            if (ticks == 870) open(server, 80);
            if (ticks == 900) shot(client, "gui_engine.png");
            if (ticks == 905) client.execute(() -> client.setScreen(null));
            if (ticks == 910) server.execute(() -> {
                var p = server.getPlayerManager().getPlayerList().get(0);
                p.getInventory().clear();
                CarEntity car = drive(p, Models.MODELS.get(0), "", 0.5, 40.5, 40);
                System.out.println("SMOKE car flags " + car.flags() + " fuel " + car.fuel() + " engine " + car.engineOn());
            });
            if (ticks == 915) client.execute(() -> {
                client.player.setYaw(0);
                client.player.setPitch(18);
            });
            if (ticks == 990) shot(client, "car_interior.png");
            if (ticks == 995) client.execute(() -> client.player.setPitch(40));
            if (ticks == 1020) shot(client, "car_dash.png");
            if (ticks == 1022) client.execute(() -> {
                client.player.setYaw(-65);
                client.player.setPitch(8);
            });
            if (ticks == 1035) shot(client, "car_side.png");
            if (ticks == 1037) client.execute(() -> {
                client.player.setYaw(160);
                client.player.setPitch(8);
            });
            if (ticks == 1050) shot(client, "car_back.png");
            if (ticks == 1052) client.execute(() -> {
                client.player.setYaw(0);
                client.player.setPitch(0);
            });
            if (ticks == 1058) shot(client, "car_front.png");
            if (ticks == 1062) client.execute(() -> {
                client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
                client.player.setYaw(75);
                client.player.setPitch(8);
            });
            if (ticks == 1100) shot(client, "car_occupied.png");
            if (ticks == 1102) client.execute(() -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            if (ticks == 1105) server.execute(() -> {
                server.getPlayerManager().getPlayerList().get(0).stopRiding();
                look(server, 7.5, 3.5, 49, 0.5, 1, 40.5);
            });
            if (ticks == 1130) shot(client, "car_ext.png");
            if (ticks == 1135) server.execute(() -> look(server, 6, 5, 47, 0.5, 1.2, 40.5));
            if (ticks == 1137) client.execute(() -> CarRenderer.xray = true);
            if (ticks == 1160) shot(client, "car_x1.png");
            if (ticks == 1162) server.execute(() -> look(server, -5, 5, 34, 0.5, 1.2, 40.5));
            if (ticks == 1185) shot(client, "car_x2.png");
            if (ticks == 1187) server.execute(() -> look(server, 0.5, 9, 40.0, 0.5, 1, 40.5));
            if (ticks == 1210) shot(client, "car_x3.png");
            if (ticks == 1212) client.execute(() -> CarRenderer.xray = false);
            if (ticks == 1245) server.execute(() -> {
                var p = server.getPlayerManager().getPlayerList().get(0);
                CarEntity truck = drive(p, Models.MODELS.get(1), "tank", 30.5, 44.5, 40);
                truck.setTrailerYaw(28);
                System.out.println("SMOKE truck flags " + truck.flags());
            });
            if (ticks == 1250) client.execute(() -> {
                client.player.setYaw(0);
                client.player.setPitch(15);
            });
            if (ticks == 1320) shot(client, "truck_interior.png");
            if (ticks == 1322) client.execute(() -> {
                client.player.setYaw(-65);
                client.player.setPitch(8);
            });
            if (ticks == 1340) shot(client, "truck_side.png");
            if (ticks == 1342) client.execute(() -> {
                client.player.setYaw(160);
                client.player.setPitch(5);
            });
            if (ticks == 1360) shot(client, "truck_back.png");
            if (ticks == 1362) client.execute(() -> {
                client.player.setYaw(0);
                client.player.setPitch(0);
            });
            if (ticks == 1380) shot(client, "truck_front.png");
            if (ticks == 1402) client.execute(() -> {
                client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK);
                client.player.setYaw(80);
                client.player.setPitch(8);
            });
            if (ticks == 1440) shot(client, "truck_occupied.png");
            if (ticks == 1442) client.execute(() -> client.options.setPerspective(net.minecraft.client.option.Perspective.FIRST_PERSON));
            if (ticks == 1445) server.execute(() -> {
                server.getPlayerManager().getPlayerList().get(0).stopRiding();
                look(server, 40, 5.5, 55, 30.5, 2.5, 40);
            });
            if (ticks == 1480) shot(client, "truck_tank.png");
            if (ticks == 1485) server.execute(() -> look(server, 36, 7, 53, 30.5, 3, 44.5));
            if (ticks == 1487) client.execute(() -> CarRenderer.xray = true);
            if (ticks == 1510) shot(client, "truck_x1.png");
            if (ticks == 1512) server.execute(() -> look(server, 25, 7, 53, 30.5, 3, 44.5));
            if (ticks == 1535) shot(client, "truck_x2.png");
            if (ticks == 1537) server.execute(() -> look(server, 30.5, 12, 45.5, 30.5, 3, 46));
            if (ticks == 1560) shot(client, "truck_x3.png");
            if (ticks == 1562) client.execute(() -> CarRenderer.xray = false);
            if (ticks == 1595) server.execute(() -> {
                spawnTruck(server, "timber", 60.5);
                look(server, 70, 5.5, 55, 60.5, 2.5, 40);
            });
            if (ticks == 1670) shot(client, "truck_timber.png");
            if (ticks == 1675) server.execute(() -> {
                spawnTruck(server, "tent", 90.5);
                look(server, 100, 5.5, 55, 90.5, 2.5, 40);
            });
            if (ticks == 1750) shot(client, "truck_tent.png");
            if (ticks == 1755) server.execute(() -> {
                spawnTruck(server, "bulk", 120.5);
                look(server, 130, 5.5, 55, 120.5, 2.5, 40);
            });
            if (ticks == 1830) shot(client, "truck_bulk.png");
            if (ticks == 1840) server.execute(() -> look(server, 26, 16, -68, 26, 3, -36));
            if (ticks == 1910) shot(client, "row_front.png");
            if (ticks == 1912) server.execute(() -> look(server, 26, 40, -36, 26, 0, -35));
            if (ticks == 1980) shot(client, "row_top.png");
            if (ticks == 1982) server.execute(() -> look(server, -9, 4, -43.5, 40, 1, -43.5));
            if (ticks == 2050) shot(client, "row_belt.png");
            if (ticks == 2052) server.execute(() -> look(server, 46, 7, -52, 46, 2, -36));
            if (ticks == 2120) shot(client, "row_assembly.png");
            if (ticks == 2125) server.execute(() -> {
                var w = server.getPlayerManager().getPlayerList().get(0).getServerWorld();
                BlockPos o = base.add(90, 0, 10);
                for (BlockPos p : BlockPos.iterate(o.add(-2, 0, -4), o.add(12, 6, 12))) w.setBlockState(p, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
                for (BlockPos p : BlockPos.iterate(o.add(-2, -1, -4), o.add(12, -1, 12))) w.setBlockState(p, net.minecraft.block.Blocks.GRASS_BLOCK.getDefaultState(), 2);
                java.util.List<BlockPos> all = new java.util.ArrayList<>();
                for (int i = 0; i <= 5; i++) { all.add(o.east(i)); w.setBlockState(o.east(i), Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, Direction.EAST), 3); }
                for (int i = 1; i <= 3; i++) { all.add(o.east(3).north(i)); w.setBlockState(o.east(3).north(i), Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, Direction.SOUTH), 3); }
                for (int i = 1; i <= 3; i++) { all.add(o.east(3).south(i)); w.setBlockState(o.east(3).south(i), Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, Direction.NORTH), 3); }
                for (int i = 6; i <= 8; i++) { all.add(o.east(i)); w.setBlockState(o.east(i), Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, Direction.EAST), 3); }
                all.add(o.east(9)); w.setBlockState(o.east(9), Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, Direction.SOUTH), 3);
                for (int i = 1; i <= 4; i++) { all.add(o.east(9).south(i)); w.setBlockState(o.east(9).south(i), Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, i == 4 ? Direction.EAST : Direction.SOUTH), 3); }
                for (BlockPos p : all) w.setBlockState(p, Conveyor.shaped(w, p, w.getBlockState(p)), 2);
                for (int i = 0; i < 3; i++) w.spawnEntity(new net.minecraft.entity.ItemEntity(w, o.getX() + 0.5 + i * 0.5, o.getY() + 0.6, o.getZ() + 0.5, new ItemStack(net.minecraft.item.Items.COAL)));
            });
            if (ticks == 2128) server.execute(() -> look(server, 94, 10, 8, 94.5, 0, 10.5));
            if (ticks == 2200) shot(client, "conv_top.png");
            if (ticks == 2202) server.execute(() -> look(server, 88, 3, 18, 93.5, 0, 12));
            if (ticks == 2270) shot(client, "conv_side.png");
            if (ticks == 2126) server.execute(() -> {
                var w = server.getPlayerManager().getPlayerList().get(0).getServerWorld();
                BlockPos o = base.add(90, 0, 30);
                for (BlockPos p : BlockPos.iterate(o.add(-2, 0, -2), o.add(12, 6, 14))) w.setBlockState(p, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
                for (BlockPos p : BlockPos.iterate(o.add(-2, -1, -2), o.add(12, -1, 14))) w.setBlockState(p, net.minecraft.block.Blocks.GRASS_BLOCK.getDefaultState(), 2);
                java.util.List<BlockPos> all = new java.util.ArrayList<>();
                java.util.function.BiConsumer<BlockPos, Object[]> put = (p, v) -> {
                    all.add(p);
                    w.setBlockState(p, Cars.CONVEYOR.getDefaultState().with(Conveyor.FACING, (Direction) v[0]).with(Conveyor.SLOPE, (Conveyor.Slope) v[1]), 3);
                };
                Conveyor.Slope F = Conveyor.Slope.FLAT;
                Direction E = Direction.EAST, S = Direction.SOUTH, W = Direction.WEST;
                put.accept(o, new Object[] {E, F}); put.accept(o.east(1), new Object[] {E, F});
                put.accept(o.east(2), new Object[] {E, Conveyor.Slope.UP});
                put.accept(o.east(3).up(), new Object[] {E, F}); put.accept(o.east(4).up(), new Object[] {E, F});
                put.accept(o.east(5), new Object[] {E, Conveyor.Slope.DOWN_HIGH});
                put.accept(o.east(6), new Object[] {E, Conveyor.Slope.DOWN_LOW});
                put.accept(o.east(7), new Object[] {E, F}); put.accept(o.east(8), new Object[] {E, F});
                BlockPos u = o.south(4);
                for (int i = 0; i <= 2; i++) put.accept(u.east(i), new Object[] {E, F});
                put.accept(u.east(3), new Object[] {S, F}); put.accept(u.east(3).south(1), new Object[] {S, F});
                put.accept(u.east(3).south(2), new Object[] {W, F}); put.accept(u.east(2).south(2), new Object[] {W, F});
                put.accept(u.east(1).south(2), new Object[] {W, F});
                BlockPos c = o.south(10);
                for (int i = 0; i <= 6; i++) put.accept(c.east(i), new Object[] {E, F});
                for (int z = -2; z <= 2; z++) if (z != 0) put.accept(c.east(3).south(z), new Object[] {S, F});
                for (int pass = 0; pass < 2; pass++) for (BlockPos p : all) w.setBlockState(p, Conveyor.shaped(w, p, w.getBlockState(p)), 2);
                for (int i = 0; i < 2; i++) w.spawnEntity(new net.minecraft.entity.ItemEntity(w, o.getX() + 0.5 + i * 0.6, o.getY() + 0.6, o.getZ() + 0.5, new ItemStack(net.minecraft.item.Items.COAL)));
            });
            if (ticks == 2272) server.execute(() -> look(server, 94, 16, 41, 94.5, 0, 41.5));
            if (ticks == 2340) shot(client, "conv2_top.png");
            if (ticks == 2342) server.execute(() -> look(server, 86, 5, 48, 93, 1, 36));
            if (ticks == 2410) shot(client, "conv2_side.png");
            if (ticks == 2412) server.execute(() -> look(server, 96, 3, 28, 93.5, 1, 31));
            if (ticks == 2480) shot(client, "conv2_ramp.png");
            if (ticks == 2485) {
                System.out.println("SMOKE cars ok");
                System.out.println("SMOKE shots done");
                client.scheduleStop();
            }
        });
    }
}
