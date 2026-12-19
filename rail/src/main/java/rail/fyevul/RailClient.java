package rail.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public final class RailClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        EntityRendererRegistry.register(Rail.TRACK_TYPE, TrackRenderer::new);
    }
}
