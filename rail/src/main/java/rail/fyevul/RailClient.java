package rail.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

public final class RailClient implements ClientModInitializer {
    private static int cooldown;

    /** Клик внутри вагона по месту: отправляем на сервер; true — клик израсходован. */
    public static boolean tryUse() {
        MinecraftClient client = MinecraftClient.getInstance();
        PlayerEntity p = client.player;
        if (p == null || client.world == null || p.isSpectator() || cooldown > 0) return false;
        for (TrainEntity t : Interior.trains(client.world, p.getBoundingBox().expand(3))) {
            Object[] pick = Interior.pickSeat(t, p);
            if (pick == null) continue;
            cooldown = 6;
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new SitPayload(t.getId(), (Integer) pick[0]));
            return true;
        }
        return false;
    }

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
            if (cooldown > 0) cooldown--;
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
            for (TrainEntity t : Interior.trains(client.world, me.getBoundingBox().expand(3))) {
                Vec3d fix = Interior.unstick(t, me);
                if (fix != null) {
                    me.setPosition(fix);
                    me.setVelocity(me.getVelocity().multiply(0, 0, 0));
                }
            }
        });
    }
}
