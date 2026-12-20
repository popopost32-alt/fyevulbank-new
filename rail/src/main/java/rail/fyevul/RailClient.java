package rail.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public final class RailClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        EntityRendererRegistry.register(Rail.TRACK_TYPE, TrackRenderer::new);
        EntityRendererRegistry.register(Rail.TRAIN_TYPE, TrainRenderer::new);
        for (TrainStation.Kind kind : TrainStation.Kind.values()) HandledScreens.register(Rail.MENUS.get(kind), TrainScreen::new);
    }
}
