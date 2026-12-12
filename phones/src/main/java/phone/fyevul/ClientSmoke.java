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
                p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Phones.PHONES.get(4)));
            });
            if (ticks == 160) {
                System.out.println("SMOKE cable frames=" + SocketRenderer.frames);
                server.execute(() -> {
                    ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                    // первый ПКМ подключает кабель, второй открывает экран
                    for (int i = 0; i < 2; i++) {
                        p.interactionManager.interactItem(p, p.getServerWorld(),
                            p.getMainHandStack(), Hand.MAIN_HAND);
                    }
                });
            }
            if (ticks == 240) {
                System.out.println("SMOKE screen=" + (client.currentScreen == null ? "none"
                    : client.currentScreen.getClass().getSimpleName())
                    + " frames=" + SocketRenderer.frames);
                client.scheduleStop();
            }
        });
    }
}
