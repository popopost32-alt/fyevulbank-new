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
                        .getOrThrow(WorldPresets.DEFAULT).value().createDimensionsRegistryHolder(),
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
                BlockPos at = p.getBlockPos().add(0, 0, 6);
                for (var block : new Big.Core[] {Oil.WELL, Oil.TANK}) {
                    BlockPos core = block == Oil.WELL ? at.add(3, 0, 0) : at.add(-3, 0, 1);
                    var state = block.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH);
                    w.setBlockState(core, state);
                    block.onPlaced(w, core, state, p, ItemStack.EMPTY);
                }
                for (int x = -3; x <= 2; x++) w.setBlockState(at.add(x, 0, 0), Oil.PIPE.getDefaultState());
                w.setBlockState(at, Oil.MACHINES[1].getDefaultState());
                w.setBlockState(at.add(0, 0, 2), Oil.CHIMNEY.getDefaultState());
                ((MachineBlock.MachineEntity) w.getBlockEntity(at)).accept(Fluid.OIL, 2000);
                p.getInventory().setStack(1, new ItemStack(Oil.WELL));
                p.getInventory().setStack(2, new ItemStack(Oil.TANK));
                p.getInventory().setStack(3, new ItemStack(Oil.REFINERY));
                p.getInventory().setStack(4, new ItemStack(Oil.MACHINES[0]));
                p.getInventory().setStack(5, new ItemStack(Oil.PIPE));
                p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Oil.SCANNER));
            });
            if (ticks == 140) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                ServerWorld w = p.getServerWorld();
                p.getMainHandStack().use(w, p, Hand.MAIN_HAND);
                for (BlockPos pos : BlockPos.iterateOutwards(p.getBlockPos(), 12, 6, 12)) {
                    if (w.getBlockState(pos).isOf(Oil.MACHINES[1])) {
                        BlockPos found = pos.toImmutable();
                        p.teleport(w, found.getX() + 0.5, found.getY() + 1, found.getZ() - 2, 0, 10);
                        w.getBlockState(found).onUse(w, p,
                            new BlockHitResult(found.toCenterPos(), Direction.UP, found, false));
                        break;
                    }
                }
            });
            if (client.currentScreen instanceof MachineScreen screen && ticks % 20 == 0) {
                client.interactionManager.clickButton(screen.getScreenHandler().syncId,
                    clicks++ == 0 ? MachineMenu.START : MachineMenu.MORE);
            }
            if (ticks == 260) {
                int temp = client.currentScreen instanceof MachineScreen screen
                    ? screen.getScreenHandler().get(MachineMenu.TEMP) : -1;
                System.out.println("SMOKE oil well=" + OilClient.wellFrames + " tank=" + OilClient.tankFrames
                    + " puffs=" + ChimneyBlock.puffs + " temp=" + temp);
                if (OilClient.wellFrames > 0 && OilClient.tankFrames > 0 && ChimneyBlock.puffs > 0 && temp > 20) {
                    System.out.println("SMOKE oil ok");
                }
                client.scheduleStop();
            }
        });
    }
}
