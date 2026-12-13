package phone.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

public final class ClientSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private int seen;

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
                p.teleport(w, p.getX(), p.getY(), p.getZ(), 0, 10);
                BlockPos pos = p.getBlockPos().add(0, 1, 3);
                w.setBlockState(pos, Phones.SOCKET.getDefaultState()
                    .with(Properties.HORIZONTAL_FACING, Direction.NORTH)
                    .with(SocketBlock.CHARGER, true).with(SocketBlock.CABLE, true));
                ((SocketEntity) w.getBlockEntity(pos)).hold(p.getUuid());
                p.getInventory().setStack(1, new ItemStack(Phones.SOCKET_ITEM));
                p.getInventory().setStack(2, new ItemStack(Phones.CHARGER));
                p.getInventory().setStack(3, new ItemStack(Phones.CABLE));
                for (int kind = 0; kind < 3; kind++) {
                    p.getInventory().setStack(4 + kind, new ItemStack(Towers.ITEMS[kind]));
                    BlockPos base = p.getBlockPos().add(-8 + 8 * kind, 0, 14);
                    w.setBlockState(base, Towers.CORES[kind].getDefaultState());
                    Towers.CORES[kind].onPlaced(w, base, Towers.CORES[kind].getDefaultState(), p, ItemStack.EMPTY);
                }
                p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Phones.PHONES.get(4)));
            });
            if (ticks == 160) {
                System.out.println("SMOKE cable frames=" + SocketRenderer.frames);
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    p.getInventory().insertStack(new ItemStack(Phones.SIM));
                    // первый ПКМ подключает кабель, второй открывает экран
                    for (int i = 0; i < 2; i++) {
                        p.interactionManager.interactItem(p, p.getServerWorld(),
                            p.getMainHandStack(), Hand.MAIN_HAND);
                    }
                });
            }
            int[] clicks = {1, 2, 6, 12, 7, 12, 8, 10, 21, 22, 23, 24, 21, 22, 23, 24, 12, 12,
                3, 30, 31, 12, 50, 12, 51, 12, 3, 32, 12, 52, 12, 3, 33, 12, 53, 60, 12, 3, 34, 12, 54, 21, 22, 23, 70, 13, 12,
                3, 35, 36, 37, 38, 12, 4, 55, 12, 56, 12, 57, 12, 58, 12, 12};
            if (ticks >= 200 && client.currentScreen instanceof PhoneScreen screen) {
                seen |= 1 << screen.getScreenHandler().screen();
                int step = (ticks - 200) / 8;
                if ((ticks - 200) % 8 == 4) screen.keyPressed(262, 0, 0); // стрелка вправо
                if ((ticks - 200) % 8 == 0 && step < clicks.length) {
                    client.interactionManager.clickButton(screen.getScreenHandler().syncId, clicks[step]);
                }
            }
            if (ticks == 200 + 8 * 68) {
                int worst = 0;
                for (int model = 0; model < 5; model++) {
                    int height = 46;
                    String[] info = PhoneData.ABOUT[model];
                    for (int i = 0; i < info.length; i += 2) {
                        height += 9 * client.textRenderer.wrapLines(net.minecraft.text.Text.literal(
                            info[i] + ": " + info[i + 1]), 110).size();
                    }
                    worst = Math.max(worst, height + 9);
                }
                System.out.println("SMOKE aboutBottom=" + worst + " eject="
                    + client.textRenderer.getWidth("Вытянуть сим-карту")
                    + " map=" + MapView.painted + " seen=" + Integer.toBinaryString(seen));
                if ((seen >> 15 & 31) == 31 && GameView.tetris.started && !GameView.cards.mine.isEmpty()) {
                    System.out.println("SMOKE games ok");
                }
                VoiceClient.set(client, true);
                VoiceClient.set(client, false);
                System.out.println("SMOKE voice ok towers=" + TowerRenderer.frames);
                client.scheduleStop();
            }
        });
    }
}
