package rail.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

public final class RailClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        EntityRendererRegistry.register(Rail.TRACK_TYPE, TrackRenderer::new);
        EntityRendererRegistry.register(Rail.TRAIN_TYPE, TrainRenderer::new);
        EntityRendererRegistry.register(Rail.SEAT_TYPE, SeatRenderer::new);
        for (TrainStation.Kind kind : TrainStation.Kind.values()) HandledScreens.register(Rail.MENUS.get(kind), TrainScreen::new);
        Rolling.local = t -> {
            PlayerEntity p = MinecraftClient.getInstance().player;
            return p != null && Interior.inside(t, p.getPos().add(0, 0.9, 0));
        };
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world == null || client.player == null) return;
            // сидящие и лежащие: корпус по месту, а не по взгляду
            for (PlayerEntity p : client.world.getPlayers()) {
                if (p.getVehicle() instanceof SeatEntity seat) {
                    p.setBodyYaw(seat.getYaw());
                    p.prevBodyYaw = seat.getYaw();
                }
            }
            PlayerEntity me = client.player;
            if (me.hasVehicle() || me.isSpectator()) return;
            for (TrainEntity t : client.world.getEntitiesByClass(TrainEntity.class, me.getBoundingBox().expand(3), e -> e.hasInterior())) {
                Vec3d fix = Interior.unstick(t, me);
                if (fix != null) {
                    me.setPosition(fix);
                    me.setVelocity(me.getVelocity().multiply(0, 0, 0));
                }
            }
        });
    }
}
