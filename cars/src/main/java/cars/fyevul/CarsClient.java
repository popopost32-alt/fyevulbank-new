package cars.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public final class CarsClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        Cars.MENUS.values().forEach(type -> HandledScreens.register(type, StationScreen::new));
    }
}
