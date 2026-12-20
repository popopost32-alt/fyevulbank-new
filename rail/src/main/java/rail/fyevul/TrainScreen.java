package rail.fyevul;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

final class TrainScreen extends HandledScreen<TrainStation.Menu> {
    private static final int WHITE = 0xffffffff, GREY = 0xff9aa6b8, ACCENT = 0xffffa23a;

    private TrainGame play;
    private boolean ending;
    static final int GAME_W = TrainGame.WIDTH, GAME_H = TrainGame.HEIGHT;

    TrainScreen(TrainStation.Menu menu, PlayerInventory inventory, Text title) {
        super(menu, inventory, title);
        backgroundWidth = 176;
        backgroundHeight = 212;
    }

    boolean playing() { return play != null; }

    TrainGame game() { return play; }

    /** Для проверок: клик по точке окна игры. */
    boolean clickAt(int gx, int gy, int button) { return mouseClicked(x + gx, y + gy, button); }

    private void click(int id) {
        if (client != null && client.interactionManager != null) client.interactionManager.clickButton(handler.syncId, id);
    }

    @Override protected void init() {
        backgroundWidth = playing() ? TrainGame.WIDTH : 176;
        backgroundHeight = playing() ? TrainGame.HEIGHT : 212;
        handler.hidden = playing();
        super.init();
        if (playing()) {
            addDrawableChild(new Flat(x + 250, y + 3, 64, 13, "Назад", () -> stopGame(), () -> true, () -> false));
            return;
        }
        TrainStation.Kind kind = handler.kind;
        List<TrainModels.Variant> variants = TrainModels.variants(kind);
        if (selector()) {
            // моделей много, поэтому выбор листается стрелками
            int n = variants.size();
            addDrawableChild(new Flat(x + 8, y + 18, 20, 14, "<", () -> click(Math.floorMod(handler.data.get(1) - 1, n)),
                () -> true, () -> false));
            addDrawableChild(new Flat(x + 148, y + 18, 20, 14, ">", () -> click(Math.floorMod(handler.data.get(1) + 1, n)),
                () -> true, () -> false));
        } else {
            for (int i = 0; i < variants.size(); i++) {
                int id = i;
                addDrawableChild(new Flat(x + 8, y + 18 + i * 16, 160, 14, variants.get(i).title(), () -> click(id),
                    () -> true, () -> handler.data.get(1) == id));
            }
        }
        if (kind.assembly()) {
            addDrawableChild(new Flat(x + 104, y + 100, 44, 16, "Сборка", this::startGame,
                () -> TrainStation.ready(handler.items, handler.data.get(1)), () -> false));
        }
    }

    private boolean selector() { return handler.kind == TrainStation.Kind.BODY || handler.kind.assembly(); }

    void startGame() {
        if (!TrainStation.ready(handler.items, handler.data.get(1))) return;
        play = new TrainGame(handler.items, TrainStation.model(handler.data.get(1)));
        clearAndInit();
    }

    void stopGame() {
        play = null;
        clearAndInit();
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (playing()) {
            // HandledScreen.mouseClicked всегда «съедает» клик, поэтому кнопки проверяем сами
            for (var child : children()) {
                if (child.mouseClicked(mouseX, mouseY, button)) return true;
            }
            return play.click((int) mouseX - x, (int) mouseY - y, button);
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return playing() || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override protected void drawBackground(DrawContext c, float delta, int mx, int my) {
        if (playing()) {
            play.draw(c, x, y, mx, my);
            if (play.finished() && !ending) {
                ending = true; // отправить сборку и вернуться в меню, но уже после отрисовки кадра
                client.execute(() -> {
                    click(TrainStation.FINISH);
                    stopGame();
                    ending = false;
                });
            }
            return;
        }
        c.fill(x - 2, y - 2, x + backgroundWidth + 2, y + backgroundHeight + 2, 0xff101014);
        c.fill(x, y, x + backgroundWidth, y + backgroundHeight, 0xff202a36);
        c.fill(x, y, x + backgroundWidth, y + 3, ACCENT);
        for (var slot : handler.slots) {
            if (!slot.isEnabled()) continue;
            c.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xff0c1016);
            c.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xff3a4656);
        }
        if (!handler.kind.assembly()) {
            List<TrainModels.Variant> variants = TrainModels.variants(handler.kind);
            int time = variants.get(Math.min(handler.data.get(1), variants.size() - 1)).time();
            int progress = handler.data.get(0);
            boolean power = handler.kind == TrainStation.Kind.POWER;
            int bar = power ? 104 : 84, len = power ? 42 : 48;
            c.fill(x + bar, y + 104, x + bar + len + 2, y + 112, 0xff0c1016);
            c.fill(x + bar + 1, y + 105, x + bar + 1 + len * Math.min(progress, time) / Math.max(1, time), y + 111, ACCENT);
        }
    }

    private void line(DrawContext c, String text, int tx, int ty, int color) {
        c.drawText(textRenderer, Text.literal(text), tx, ty, color, false);
    }

    private static String need(boolean ok, String text) { return (ok ? "§a" : "§e") + text; }

    @Override protected void drawForeground(DrawContext c, int mx, int my) {
        if (playing()) return;
        TrainStation.Kind kind = handler.kind;
        line(c, kind.title, 8, 6, WHITE);
        TrainModels.Model shown = TrainStation.model(handler.data.get(1));
        if (selector()) {
            int index = Math.min(handler.data.get(1), TrainModels.MODELS.size() - 1);
            c.fill(30, 18, 146, 32, ACCENT);
            c.fill(31, 19, 145, 31, 0xff2f6a45);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(textRenderer.trimToWidth(shown.title(), 110)), 88, 22, WHITE);
            line(c, (index + 1) + " / " + TrainModels.MODELS.size() + " · " + shown.country() + ", " + shown.year() + " г., " + shown.tag(),
                8, 36, GREY);
        }
        if (kind.assembly()) {
            line(c, "Тележки", 6, 118, GREY);
            line(c, "Кузов", 34, 118, GREY);
            line(c, "Агрегат", 58, 118, GREY);
            line(c, "Поезд", 150, 118, GREY);
            ItemStack bogies = handler.items.getStack(0), body = handler.items.getStack(1), power = handler.items.getStack(2);
            boolean bogiesOk = bogies.isOf(Rail.BOGIE) && bogies.getCount() >= shown.bogies()
                && TrainParts.data(bogies).getInt("kind") == shown.bogieKind();
            boolean bodyOk = body.isOf(Rail.TRAIN_BODY) && TrainParts.data(body).getString("model").equals(shown.id());
            boolean powerOk = !shown.loco() || power.isOf(Rail.POWER_UNIT)
                && TrainParts.data(power).getString("power").equals(shown.power().name());
            String text = need(bogiesOk, "Тележки " + (bogies.isOf(Rail.BOGIE) ? bogies.getCount() : 0) + "/" + shown.bogies())
                + " §7· " + need(bodyOk, shown.loco() ? "Кузов" : "Вагон");
            if (shown.loco()) text += " §7· " + need(powerOk, "Агрегат: " + shown.power().title.toLowerCase());
            line(c, text, 8, 60, WHITE);
            line(c, "§7Тележки: " + TrainModels.BOGIES[shown.bogieKind()], 8, 72, WHITE);
        } else {
            List<TrainModels.Variant> variants = TrainModels.variants(kind);
            TrainModels.Variant v = variants.get(Math.min(handler.data.get(1), variants.size() - 1));
            ItemStack sheets = handler.items.getStack(0), other = handler.items.getStack(1);
            boolean okSheets = TrainParts.isSheet(sheets) && sheets.getCount() >= v.sheets();
            boolean okSecond = v.second() == TrainModels.Second.NONE
                || TrainParts.matches(v.second(), other) && other.getCount() >= v.count();
            String recipe = need(okSheets, "Листов: " + v.sheets());
            if (v.second() != TrainModels.Second.NONE) {
                recipe += " §7+ " + need(okSecond, v.second().genitive + ": " + v.count());
            }
            if (kind == TrainStation.Kind.POWER) {
                ItemStack third = handler.items.getStack(2);
                boolean okThird = TrainParts.matches(v.third(), third) && third.getCount() >= v.thirdCount();
                int fuel = handler.data.get(2);
                line(c, recipe, 8, 83, WHITE);
                line(c, need(okThird, v.third().genitive + ": " + v.thirdCount())
                    + (v.fuel() > 0 ? " §7+ " + need(fuel >= v.fuel(), "дизеля: " + v.fuel() + " л, в баке " + fuel) : ""), 8, 92, WHITE);
                line(c, "Лист", 8, 118, GREY);
                line(c, "Пр.", 32, 118, GREY);
                line(c, "Топл.", 54, 118, GREY);
                line(c, "Бак", 80, 118, GREY);
                line(c, "Готово", 150, 118, GREY);
            } else {
                line(c, recipe, 8, 86, WHITE);
                line(c, "Лист", 18, 118, GREY);
                line(c, kind == TrainStation.Kind.BOGIE ? "Прутки" : "Ковры", 56, 118, GREY);
                line(c, "Готово", 140, 118, GREY);
            }
        }
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        if (!playing()) drawMouseoverTooltip(c, mx, my);
    }

    /** Плоская кнопка в стиле других модов ФьевулБанка. */
    private final class Flat extends PressableWidget {
        private final Runnable action;
        private final BooleanSupplier enabled, chosen;

        Flat(int bx, int by, int width, int height, String label, Runnable action, BooleanSupplier enabled,
             BooleanSupplier chosen) {
            super(bx, by, width, height, Text.literal(label));
            this.action = action;
            this.enabled = enabled;
            this.chosen = chosen;
        }

        @Override public void onPress() {
            if (enabled.getAsBoolean()) action.run();
        }

        @Override protected void renderWidget(DrawContext c, int mx, int my, float delta) {
            boolean on = enabled.getAsBoolean(), pick = chosen.getAsBoolean();
            int bx = getX(), by = getY();
            c.fill(bx, by, bx + getWidth(), by + getHeight(), on ? ACCENT : 0xff4a4f58);
            c.fill(bx + 1, by + 1, bx + getWidth() - 1, by + getHeight() - 1,
                !on ? 0xff252b33 : pick ? 0xff2f6a45 : isSelected() ? 0xff33506e : 0xff1b2838);
            c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(),
                bx + getWidth() / 2, by + (getHeight() - 8) / 2 + 1, on ? WHITE : 0xff7a828f);
        }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
