package bank.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;

public final class BankClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        HandledScreens.register(Bank.MENU, TerminalScreen::new);
    }

    private static final int ACCENT = 0xff56c9bd;

    private static void rounded(DrawContext c, int x0, int y0, int x1, int y1, int color) {
        c.fill(x0 + 2, y0, x1 - 2, y1, color);
        c.fill(x0, y0 + 2, x0 + 2, y1 - 2, color);
        c.fill(x1 - 2, y0 + 2, x1, y1 - 2, color);
    }

    /** Плоская скруглённая кнопка, такая же, как на телефоне. */
    private static final class BankButton extends PressableWidget {
        private final Runnable action;

        BankButton(int x, int y, int width, String label, Runnable action) {
            super(x, y, width, 19, Text.literal(label));
            this.action = action;
        }

        @Override public void onPress() { action.run(); }

        @Override protected void renderWidget(DrawContext c, int mx, int my, float delta) {
            int x = getX(), y = getY(), right = x + getWidth(), bottom = y + getHeight();
            boolean lit = active && isSelected();
            rounded(c, x, y, right, bottom, active ? ACCENT : 0xff3a4a5c);
            rounded(c, x + 1, y + 1, right - 1, bottom - 1, lit ? 0xff33506e : 0xff1b2838);
            c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(),
                x + getWidth() / 2, y + 6, !active ? 0xff6c7888 : lit ? ACCENT : 0xffffffff);
        }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }

    private static final class TerminalScreen extends HandledScreen<Bank.Menu> {
        TerminalScreen(Bank.Menu menu, PlayerInventory inventory, Text title) {
            super(menu, inventory, title);
            backgroundWidth = 286;
            backgroundHeight = 210;
        }

        @Override protected void init() {
            super.init();
            button("Закончить операцию", 19, 181, 248, Bank.FINISH);
            if (handler.page != Bank.MAIN) {
                button("Вернуться на главный экран", 19, 8, 248, Bank.BACK);
            }
            switch (handler.page) {
                case Bank.MAIN -> {
                    button("Оплатить услуги", 43, 62, 200, -1).active = false;
                    button("Пополнить счёт", 43, 84, 200, Bank.DEPOSIT);
                    button("Снять", 43, 106, 200, Bank.OPEN_WITHDRAW);
                    button("Телефон", 43, 128, 200, Bank.OPEN_PHONE);
                }
                case Bank.PHONE -> {
                    for (int i = 0; i < Bank.TOPUPS.length; i++) {
                        button("+" + Bank.TOPUPS[i] + " фьел", 19 + 63 * i, 125, 59, Bank.TOPUP + i)
                            .active = handler.number != 0 && handler.balance >= Bank.TOPUPS[i] * 100L;
                    }
                }
                case Bank.REVIEW -> {
                    button("Отменить", 19, 120, 121, Bank.CANCEL);
                    button("Подтвердить", 146, 120, 121, Bank.CONFIRM)
                        .active = handler.pending > 0;
                }
                case Bank.WITHDRAW -> {
                    for (int i = 0; i < Bank.denomCount(); i++) {
                        Bank.Denom d = Bank.denom(i);
                        button(d.label(), 16 + 86 * (i % 3), 57 + 20 * (i / 3),
                            82, Bank.TAKE + i).active = handler.balance >= d.value();
                    }
                }
                default -> {}
            }
        }

        private BankButton button(String label, int dx, int dy, int w, int id) {
            return addDrawableChild(new BankButton(x + dx, y + dy, w, label, () -> {
                if (id >= 0 && client != null && client.interactionManager != null) {
                    client.interactionManager.clickButton(handler.syncId, id);
                }
            }));
        }

        @Override protected void drawBackground(DrawContext c, float delta, int mx, int my) {
            rounded(c, x - 2, y - 2, x + backgroundWidth + 2, y + backgroundHeight + 2, 0xff101014);
            rounded(c, x, y, x + backgroundWidth, y + backgroundHeight, 0xff172537);
            c.fill(x + 12, y + 2, x + 274, y + 4, ACCENT);
            c.fill(x + 12, y + 175, x + 274, y + 176, 0xff385977);
        }

        @Override protected void drawForeground(DrawContext c, int mx, int my) {
            if (handler.page == Bank.MAIN) {
                center(c, "Вас приветствует ФьевулБанк", 19, 0xff8ef2dc);
                center(c, "Баланс: " + Bank.format(handler.balance), 41, 0xffffffff);
                if (handler.pending > 0) {
                    center(c, "Не зачислено: " + Bank.format(handler.pending), 152, 0xfff7d686);
                }
            } else if (handler.page == Bank.PHONE) {
                center(c, "Счёт телефона", 44, 0xff8ef2dc);
                if (handler.number == 0) {
                    center(c, "Нет телефона с сим-картой", 70, 0xfff7d686);
                } else {
                    center(c, "Номер: " + handler.number, 64, 0xffffffff);
                    center(c, "На телефоне: " + Bank.format(handler.phoneMoney), 82, 0xffffffff);
                }
                center(c, "Баланс карты: " + Bank.format(handler.balance), 100, 0xffffffff);
            } else if (handler.page == Bank.REVIEW) {
                center(c, "Проверка взноса", 53, 0xff8ef2dc);
                center(c, "К зачислению: " + Bank.format(handler.pending), 78, 0xffffffff);
                center(c, "Баланс: " + Bank.format(handler.balance), 96, 0xffffffff);
            } else if (handler.page == Bank.WITHDRAW) {
                center(c, "Снятие · Баланс: " + Bank.format(handler.balance), 38, 0xff8ef2dc);
            }
        }

        private void center(DrawContext c, String text, int y, int color) {
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(text),
                backgroundWidth / 2, y, color);
        }
    }
}
