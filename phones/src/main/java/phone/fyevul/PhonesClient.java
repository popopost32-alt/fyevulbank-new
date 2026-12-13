package phone.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public final class PhonesClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        VoiceClient.register();
        TowerRenderer.register();
        HandledScreens.register(Phones.MENU, PhoneScreen::new);
        BlockEntityRendererFactories.register(Phones.SOCKET_ENTITY, context -> new SocketRenderer());
    }
}
