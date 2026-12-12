package phone.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;

public final class PhonesClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        HandledScreens.register(Phones.MENU, PhoneScreen::new);
    }

    private static final class PhoneScreen extends HandledScreen<PhoneMenu> {
        private ButtonWidget insert;

        PhoneScreen(PhoneMenu menu, PlayerInventory inventory, Text title) {
            super(menu, inventory, title);
            backgroundWidth = 128;
            backgroundHeight = 224;
        }

        @Override protected void init() {
            super.init();
            insert = addDrawableChild(ButtonWidget.builder(Text.literal("Вставить сим-карту"), b -> {
                if (client != null && client.interactionManager != null) {
                    client.interactionManager.clickButton(handler.syncId, PhoneMenu.INSERT_SIM);
                }
            }).dimensions(x + 10, y + 102, 108, 20).build());
        }

        @Override protected void drawBackground(DrawContext c, float delta, int mx, int my) {
            // корпус со скруглёнными углами
            c.fill(x + 2, y, x + 126, y + 224, 0xff101014);
            c.fill(x, y + 2, x + 128, y + 222, 0xff101014);
            if (handler.sim() == PhoneMenu.INSERTED) {
                c.drawTexture(Phones.id("textures/gui/wallpaper_" + Phones.MODELS[handler.model()]
                    + ".png"), x + 6, y + 10, 0, 0, 116, 204, 116, 204);
            } else {
                c.fill(x + 6, y + 10, x + 122, y + 214, 0xff1c2430);
            }
            c.fill(x + 50, y + 4, x + 78, y + 7, 0xff2e2e36); // динамик
            insert.visible = handler.sim() != PhoneMenu.INSERTED;
        }

        @Override protected void drawForeground(DrawContext c, int mx, int my) {
            if (handler.sim() == PhoneMenu.NO_CARD) {
                c.drawCenteredTextWithShadow(textRenderer, Text.literal("Нет сим-карты"),
                    backgroundWidth / 2, 130, 0xffff8080);
                c.drawCenteredTextWithShadow(textRenderer, Text.literal("в инвентаре"),
                    backgroundWidth / 2, 141, 0xffff8080);
            }
        }
    }
}
