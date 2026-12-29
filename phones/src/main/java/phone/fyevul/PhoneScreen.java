package phone.fyevul;

import java.util.Objects;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;

final class PhoneScreen extends HandledScreen<PhoneMenu> {
    private static final int WHITE = 0xffffffff, GREY = 0xff9aa6b8, RED = 0xffff7070, GREEN = 0xff80f0a0;
    private int built;
    private int shown = -1;
    private boolean storeGames; // вкладка магазина

    PhoneScreen(PhoneMenu menu, PlayerInventory inventory, Text title) {
        super(menu, inventory, title);
        backgroundWidth = 128;
        backgroundHeight = 224;
    }

    private int state() {
        return Objects.hash(handler.screen(), handler.callState(), handler.number(), handler.apps(), handler.hasPin(), handler.charge() == 0);
    }

    private boolean keypadShown() {
        int screen = handler.screen();
        return screen == PhoneMenu.LOCK || screen == PhoneMenu.PIN_NEW || screen == PhoneMenu.PIN_REPEAT
            || screen == PhoneMenu.APP + 4 && handler.callState() == Calls.NONE;
    }

    private void click(int id) {
        if (client != null && client.interactionManager != null) {
            client.interactionManager.clickButton(handler.syncId, id);
        }
    }

    private void button(String label, int dx, int dy, int width, int id) {
        addDrawableChild(new PhoneButton(x + dx, y + dy, width, label, handler.model(), () -> click(id)));
    }

    /** Номер открытой игры или -1. */
    private int game() {
        int game = handler.screen() - PhoneMenu.APP - PhoneData.FIRST_GAME;
        return handler.charge() > 0 && game >= 0 && game < PhoneData.APPS.length - PhoneData.FIRST_GAME ? game : -1;
    }

    private void icon(int place, String texture, String label, int id) {
        addDrawableChild(new AppIcon(x + 14 + 56 * (place % 2), y + 28 + 46 * (place / 2),
            texture, label, id));
    }

    @Override protected void init() {
        super.init();
        built = state();
        if (handler.charge() == 0) return;
        int screen = handler.screen();
        if (screen != shown) {
            shown = screen;
            if (game() >= 0) GameView.open(game());
        }
        if (game() >= 0) {
            for (GameView.Control control : GameView.controls(game())) {
                addDrawableChild(new PhoneButton(x + control.x(), y + control.y(), control.width(),
                    control.label(), handler.model(), control.action()));
            }
            button("Назад", 7, 190, 55, PhoneMenu.BACK);
            return;
        }
        switch (screen) {
            case PhoneMenu.NO_SIM -> button("Вставить сим-карту", 7, 102, 114, PhoneMenu.INSERT_SIM);
            case PhoneMenu.HOME -> {
                icon(0, "settings", "Настройки", PhoneMenu.OPEN_SETTINGS);
                icon(1, handler.model() == 0 ? "yabshop" : "storshop",
                    PhoneData.store(handler.model()), PhoneMenu.OPEN_STORE);
                int place = 2;
                for (int app = 0; app < PhoneData.FIRST_GAME; app++) {
                    if (PhoneData.installed(handler.apps(), app)) {
                        icon(place++, PhoneData.APP_ICONS[app], PhoneData.APPS[app], PhoneMenu.OPEN_APP + app);
                    }
                }
                if (PhoneData.anyGame(handler.apps())) icon(place, "games", "Игры", PhoneMenu.OPEN_GAMES);
            }
            case PhoneMenu.GAMES -> {
                int place = 0;
                for (int app = PhoneData.FIRST_GAME; app < PhoneData.APPS.length; app++) {
                    if (PhoneData.installed(handler.apps(), app)) {
                        icon(place++, PhoneData.APP_ICONS[app], PhoneData.APPS[app], PhoneMenu.OPEN_APP + app);
                    }
                }
            }
            case PhoneMenu.SETTINGS -> {
                button("Про систему", 7, 46, 114, PhoneMenu.OPEN_ABOUT);
                button("Память", 7, 68, 114, PhoneMenu.OPEN_MEMORY);
                button("Безопасность", 7, 90, 114, PhoneMenu.OPEN_SECURITY);
                button("Вытянуть сим-карту", 7, 112, 114, PhoneMenu.EJECT_SIM);
            }
            case PhoneMenu.SECURITY -> {
                button(handler.hasPin() ? "Изменить пароль" : "Поставить пароль", 7, 66, 114, PhoneMenu.SET_PIN);
                if (handler.hasPin()) button("Убрать пароль", 7, 88, 114, PhoneMenu.REMOVE_PIN);
            }
            case PhoneMenu.STORE -> {
                tab("Приложения", 7, 72, false);
                tab("Игры", 81, 40, true);
                int row = 0;
                for (int app = 0; app < PhoneData.APPS.length; app++) {
                    if (app >= PhoneData.FIRST_GAME != storeGames) continue;
                    boolean has = PhoneData.installed(handler.apps(), app);
                    button((has ? "× " : "+ ") + PhoneData.APPS[app] + " · " + PhoneData.APP_GB[app] + " ГБ",
                        7, 64 + 21 * row++, 114, (has ? PhoneMenu.UNINSTALL : PhoneMenu.INSTALL) + app);
                }
            }
            case PhoneMenu.APP + 3 -> {
                for (int i = 0; i < Account.TARIFFS.length; i++) {
                    button(Account.TARIFFS[i] + " · " + Account.PRICE[i] + " фьел", 7, 112 + 22 * i, 114,
                        PhoneMenu.TARIFF + i);
                }
            }
            case PhoneMenu.APP + 2 -> {
                if (client != null) MapView.update(client);
                addDrawableChild(new PhoneButton(x + 29, y + 172, 70,
                    "1:" + MapView.scale, handler.model(), () -> {
                        MapView.scale = MapView.scale >= 4 ? 1 : MapView.scale * 2;
                        clearAndInit();
                    }));
            }
            case PhoneMenu.APP + 4 -> {
                switch (handler.callState()) {
                    case Calls.NONE -> button("Вызвать", 29, 168, 70, PhoneMenu.CALL);
                    case Calls.INCOMING -> {
                        button("Принять", 7, 112, 114, PhoneMenu.ACCEPT);
                        button("Отклонить", 7, 134, 114, PhoneMenu.HANGUP);
                    }
                    case Calls.ACTIVE -> {
                        addDrawableChild(new PhoneButton(x + 7, y + 112, 114,
                            VoiceClient.muted ? "Включить микр." : "Выключить микр.", handler.model(), () -> {
                                VoiceClient.muted = !VoiceClient.muted;
                                clearAndInit();
                            }));
                        button("Завершить", 7, 134, 114, PhoneMenu.HANGUP);
                    }
                    default -> button("Сбросить", 7, 134, 114, PhoneMenu.HANGUP);
                }
            }
            default -> {}
        }
        if (keypadShown()) {
            for (int digit = 1; digit <= 9; digit++) {
                button(String.valueOf(digit), 16 + 33 * ((digit - 1) % 3), 80 + 22 * ((digit - 1) / 3),
                    30, PhoneMenu.DIGIT + digit);
            }
            button("0", 49, 146, 30, PhoneMenu.DIGIT);
            button("<", 82, 146, 30, PhoneMenu.ERASE);
        }
        if (screen != PhoneMenu.NO_SIM && screen != PhoneMenu.HOME && screen != PhoneMenu.LOCK) {
            button("Назад", 29, 190, 70, PhoneMenu.BACK);
        }
    }

    private void tab(String label, int dx, int width, boolean games) {
        addDrawableChild(new PhoneButton(x + dx, y + 42, width, storeGames == games ? "• " + label : label,
            handler.model(), () -> {
                storeGames = games;
                clearAndInit();
            }));
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (game() >= 0 && GameView.key(game(), keyCode)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override protected void handledScreenTick() {
        super.handledScreenTick();
        if (state() != built) clearAndInit();
        if (game() >= 0) GameView.tick(game());
        // карта обновляется дважды в секунду
        if (handler.screen() == PhoneMenu.APP + 2 && client != null && client.world != null
            && client.world.getTime() % 10 == 0) MapView.update(client);
    }

    @Override public boolean charTyped(char chr, int modifiers) {
        if (keypadShown() && chr >= '0' && chr <= '9') {
            click(PhoneMenu.DIGIT + chr - '0');
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override protected void drawBackground(DrawContext c, float delta, int mx, int my) {
        c.fill(x + 2, y, x + 126, y + 224, 0xff101014); // корпус
        c.fill(x, y + 2, x + 128, y + 222, 0xff101014);
        if (handler.charge() == 0) {
            c.fill(x + 6, y + 10, x + 122, y + 214, 0xff050506);
        } else if (handler.screen() == PhoneMenu.NO_SIM) {
            c.fill(x + 6, y + 10, x + 122, y + 214, 0xff1c2430);
        } else {
            c.drawTexture(Phones.id("textures/gui/wallpaper_" + Phones.MODELS[handler.model()] + ".png"),
                x + 6, y + 10, 0, 0, 116, 204, 116, 204);
            if (handler.screen() != PhoneMenu.HOME) c.fill(x + 6, y + 26, x + 122, y + 214, 0xea101722);
        }
        if (handler.screen() == PhoneMenu.APP + 2 && handler.charge() > 0) map(c);
        c.fill(x + 50, y + 4, x + 78, y + 7, 0xff2e2e36); // динамик
    }

    private void map(DrawContext c) {
        int left = x + 10, top = y + 28;
        if (client != null && !MapView.ready()) MapView.update(client); // до первого кадра
        if (!MapView.ready()) return;
        c.drawTexture(MapView.ID, left, top, 0, 0, MapView.WIDTH, MapView.HEIGHT, MapView.WIDTH, MapView.HEIGHT);
        if (client == null || client.player == null) return;
        // стрелка в центре показывает, куда смотрит игрок
        c.getMatrices().push();
        c.getMatrices().translate(left + MapView.WIDTH / 2f, top + MapView.HEIGHT / 2f, 0);
        c.getMatrices().multiply(RotationAxis.POSITIVE_Z.rotationDegrees(client.player.getYaw() + 180));
        for (int i = 0; i < 6; i++) c.fill(-i / 2 - 1, i - 4, i / 2 + 1, i - 3, 0xffff3030);
        c.getMatrices().pop();
    }

    private void center(DrawContext c, String text, int ty, int color) {
        c.drawCenteredTextWithShadow(textRenderer, Text.literal(text), 64, ty, color);
    }

    private void line(DrawContext c, String text, int tx, int ty, int color) {
        c.drawTextWithShadow(textRenderer, Text.literal(text), tx, ty, color);
    }

    @Override protected void drawForeground(DrawContext c, int mx, int my) {
        String battery = (handler.charging() ? "⚡ " : "") + handler.charge() + "%";
        line(c, battery, 118 - textRenderer.getWidth(battery), 14, handler.charge() > 20 ? WHITE : RED);
        if (handler.charge() > 0 && handler.screen() != PhoneMenu.NO_SIM && handler.screen() != PhoneMenu.LOCK) {
            for (int i = 0; i < 4; i++) { // палочки связи
                c.fill(10 + 4 * i, 19 - 2 * i, 13 + 4 * i, 21, i < handler.signal() ? WHITE : 0x60ffffff);
            }
        }
        if (handler.charge() == 0) {
            center(c, "Разряжен", 100, RED);
            center(c, "Подключите зарядку", 114, GREY);
            return;
        }
        switch (handler.screen()) {
            case PhoneMenu.NO_SIM -> {
                if (handler.sim() == PhoneMenu.NO_CARD) {
                    center(c, "Нет сим-карты", 130, RED);
                    center(c, "в инвентаре", 141, RED);
                }
            }
            case PhoneMenu.LOCK -> pin(c, "Введите пароль");
            case PhoneMenu.PIN_NEW -> pin(c, "Новый пароль");
            case PhoneMenu.PIN_REPEAT -> pin(c, "Ещё раз");
            case PhoneMenu.SETTINGS -> center(c, "Настройки", 31, WHITE);
            case PhoneMenu.ABOUT -> about(c);
            case PhoneMenu.MEMORY -> memory(c);
            case PhoneMenu.SECURITY -> {
                center(c, "Безопасность", 31, WHITE);
                center(c, handler.hasPin() ? "Пароль стоит" : "Пароля нет", 48, handler.hasPin() ? GREEN : GREY);
                if (handler.message() == PhoneMenu.SAVED) center(c, "Сохранено", 118, GREEN);
            }
            case PhoneMenu.STORE -> {
                center(c, PhoneData.store(handler.model()), 31, WHITE);
                boolean full = handler.message() == PhoneMenu.NO_SPACE;
                center(c, full ? "Мало памяти" : "+ взять  × убрать", 176, full ? RED : GREY);
            }
            case PhoneMenu.APP + 3 -> internet(c);
            case PhoneMenu.APP + 4 -> call(c);
            case PhoneMenu.APP -> clock(c);
            case PhoneMenu.APP + 1 -> compass(c);
            case PhoneMenu.APP + 2 -> {
                if (client != null && client.player != null) {
                    center(c, client.player.getBlockX() + "  " + client.player.getBlockZ(), 162, WHITE);
                }
            }
            case PhoneMenu.GAMES -> center(c, "Игры", 31, WHITE);
            default -> { if (game() >= 0) GameView.draw(c, textRenderer, game()); }
        }
    }

    private void call(DrawContext c) {
        center(c, "Звонок", 31, WHITE);
        center(c, "Мой: " + handler.number(), 45, GREY);
        if (handler.callState() == Calls.NONE) {
            center(c, handler.dialed() == 0 ? "Наберите номер" : String.valueOf(handler.dialed()), 63,
                handler.dialed() == 0 ? GREY : WHITE);
            String error = switch (handler.message()) {
                case PhoneMenu.NO_TARIFF -> "Нет тарифа";
                case PhoneMenu.NO_NET -> "Нет сети";
                case PhoneMenu.UNAVAILABLE -> "Номер не найден";
                case PhoneMenu.OFFLINE -> "Вне сети";
                case PhoneMenu.OFF -> "Телефон выключен";
                case PhoneMenu.SELF -> "Это ваш номер";
                case PhoneMenu.BUSY -> "Занято";
                default -> "";
            };
            center(c, error, 73, RED);
            return;
        }
        String title = switch (handler.callState()) {
            case Calls.OUTGOING -> "Звоним...";
            case Calls.INCOMING -> "Вам звонит";
            default -> "Разговор";
        };
        center(c, title, 68, GREEN);
        center(c, String.valueOf(handler.peer()), 82, WHITE);
        if (handler.callState() == Calls.ACTIVE && VoiceClient.noMicrophone) center(c, "Нет микрофона", 96, RED);
    }

    private void internet(DrawContext c) {
        center(c, "ФьевИн", 31, WHITE);
        center(c, "Номер " + handler.number(), 45, GREY);
        center(c, "Счёт " + handler.money() + " фьел", 58, WHITE);
        center(c, handler.minutes() > 0 ? "Тариф: " + handler.minutes() + " мин" : "Тарифа нет", 71,
            handler.minutes() > 0 ? GREEN : RED);
        center(c, handler.signal() > 0 ? "Связь " + handler.signal() + "/4" : "Нет сети", 84, GREY);
        if (handler.message() == PhoneMenu.NO_MONEY) center(c, "Мало денег", 98, RED);
        if (handler.message() == PhoneMenu.BOUGHT) center(c, "Подключено", 98, GREEN);
    }

    private void pin(DrawContext c, String title) {
        center(c, title, 34, WHITE);
        for (int i = 0; i < PhoneMenu.PIN_LENGTH; i++) {
            c.fill(39 + 14 * i, 52, 47 + 14 * i, 60, i < handler.typedLength() ? WHITE : 0xff48505c);
        }
        if (handler.message() == PhoneMenu.WRONG_PIN) center(c, "Неверный пароль", 66, RED);
        if (handler.message() == PhoneMenu.MISMATCH) center(c, "Не совпали", 66, RED);
    }

    private void about(DrawContext c) {
        center(c, "Про систему", 31, WHITE);
        String[] info = PhoneData.ABOUT[handler.model()];
        int ty = 46;
        for (int i = 0; i <= info.length; i += 2) {
            String text = i < info.length ? "§7" + info[i] + ": §f" + info[i + 1]
                : "§7Память: §f" + PhoneData.CAPACITY[handler.model()] + " ГБ";
            for (OrderedText part : textRenderer.wrapLines(Text.literal(text), 110)) {
                c.drawTextWithShadow(textRenderer, part, 10, ty, WHITE);
                ty += 9;
            }
        }
    }

    private void memory(DrawContext c) {
        int total = PhoneData.CAPACITY[handler.model()];
        int used = PhoneData.usedGb(handler.apps());
        int percent = Math.round(100f * used / total);
        center(c, "Память", 31, WHITE);
        center(c, "Всего " + total + " ГБ", 45, GREY);
        c.fill(10, 58, 118, 66, 0xff48505c);
        c.fill(10, 58, 10 + 108 * used / total, 66, 0xff50c8ff);
        line(c, "Занято " + used + " ГБ (" + percent + "%)", 10, 71, WHITE);
        line(c, "Свободно " + (total - used) + " ГБ", 10, 82, GREEN);
        int ty = 96;
        ty = item(c, "Система", PhoneData.SYSTEM_GB, total, ty);
        ty = item(c, "Настройки", PhoneData.SETTINGS_GB, total, ty);
        ty = item(c, PhoneData.store(handler.model()), PhoneData.STORE_GB, total, ty);
        int games = 0; // игры одной строкой, иначе список не помещается
        for (int app = 0; app < PhoneData.APPS.length; app++) {
            if (!PhoneData.installed(handler.apps(), app)) continue;
            if (app >= PhoneData.FIRST_GAME) games += PhoneData.APP_GB[app];
            else ty = item(c, PhoneData.APPS[app], PhoneData.APP_GB[app], total, ty);
        }
        if (games > 0) item(c, "Игры", games, total, ty);
    }

    private int item(DrawContext c, String name, int gb, int total, int ty) {
        String percent = Math.max(1, Math.round(100f * gb / total)) + "%";
        line(c, name, 10, ty, GREY);
        line(c, percent, 118 - textRenderer.getWidth(percent), ty, WHITE);
        return ty + 10;
    }

    private static final java.time.ZoneId MSK = java.time.ZoneId.of("Europe/Moscow"),
        EASTERN = java.time.ZoneOffset.ofHours(2), KYIV = java.time.ZoneId.of("Europe/Kyiv"),
        CENTRAL = java.time.ZoneId.of("Europe/Berlin");

    /** Настоящее время в четырёх поясах; у Киева и Центральной Европы есть переход на летнее время. */
    private void clock(DrawContext c) {
        center(c, "Часы", 31, WHITE);
        java.time.Instant now = java.time.Instant.now();
        String[] names = {"Москва (МСК)", "Восточная Европа", "Киев", "Центральная Европа"};
        java.time.ZoneId[] zones = {MSK, EASTERN, KYIV, CENTRAL};
        for (int i = 0; i < zones.length; i++) {
            java.time.ZonedDateTime time = now.atZone(zones[i]);
            int offset = time.getOffset().getTotalSeconds() / 3600;
            int top = 42 + 36 * i;
            line(c, names[i], 12, top, GREY);
            String zone = "UTC+" + offset + (i >= 2 && offset > (i == 2 ? 2 : 1) ? " лето" : "");
            line(c, zone, 118 - textRenderer.getWidth(zone), top, GREY);
            c.getMatrices().push();
            c.getMatrices().translate(64, top + 11, 0);
            c.getMatrices().scale(2, 2, 1);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(String.format("%02d:%02d:%02d",
                time.getHour(), time.getMinute(), time.getSecond())), 0, 0, WHITE);
            c.getMatrices().pop();
        }
    }

    private void compass(DrawContext c) {
        if (client == null || client.player == null) return;
        Direction facing = client.player.getHorizontalFacing();
        String side = switch (facing) {
            case NORTH -> "Север";
            case SOUTH -> "Юг";
            case EAST -> "Восток";
            default -> "Запад";
        };
        center(c, "Компас", 31, WHITE);
        center(c, side, 60, GREEN);
        center(c, "X: " + client.player.getBlockX(), 90, WHITE);
        center(c, "Y: " + client.player.getBlockY(), 104, WHITE);
        center(c, "Z: " + client.player.getBlockZ(), 118, WHITE);
    }

    /** Значок приложения с подписью. */
    private final class AppIcon extends PressableWidget {
        private final String texture;
        private final int id;

        AppIcon(int px, int py, String texture, String label, int id) {
            super(px, py, 44, 44, Text.literal(label));
            this.texture = texture;
            this.id = id;
        }

        @Override public void onPress() { click(id); }

        @Override protected void renderWidget(DrawContext c, int mx, int my, float delta) {
            if (isSelected()) c.fill(getX() + 4, getY() - 2, getX() + 40, getY() + 34, 0x60ffffff);
            c.drawTexture(Phones.id("textures/gui/icon_" + texture + ".png"),
                getX() + 6, getY(), 0, 0, 32, 32, 32, 32);
            c.drawCenteredTextWithShadow(textRenderer, getMessage(), getX() + 22, getY() + 35, WHITE);
        }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
