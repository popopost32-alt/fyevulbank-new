package mine.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public final class MineClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        HandledScreens.register(Mine.FURNACE_MENU, FurnaceScreen::new);
        HandledScreens.register(Mine.ALU_MENU, FurnaceScreen::new);
    }
}
