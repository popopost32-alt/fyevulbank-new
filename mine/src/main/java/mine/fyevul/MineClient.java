package mine.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public final class MineClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        Mine.MENUS.values().forEach(type -> HandledScreens.register(type, FurnaceScreen::new));
    }
}
