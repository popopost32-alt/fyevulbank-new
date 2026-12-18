package cars.fyevul;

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

final class StationScreen extends HandledScreen<Station.Menu> {
    private static final int WHITE = 0xffffffff, GREY = 0xff9aa6b8, ACCENT = 0xffffa23a;

    private Game play;
    private boolean ending;

    StationScreen(Station.Menu menu, PlayerInventory inventory, Text title) {
        super(menu, inventory, title);
        backgroundWidth = 176;
        backgroundHeight = 212;
    }

    boolean playing() { return play != null; }

    Game game() { return play; }

    /** Для проверок: клик по точке окна игры. */
    boolean clickAt(int gx, int gy, int button) { return mouseClicked(x + gx, y + gy, button); }

    private void click(int id) {
        if (client != null && client.interactionManager != null) client.interactionManager.clickButton(handler.syncId, id);
    }

    @Override protected void init() {
        backgroundWidth = playing() ? Game.WIDTH : 176;
        backgroundHeight = playing() ? Game.HEIGHT : 212;
        handler.hidden = playing();
        super.init();
        if (playing()) {
            addDrawableChild(new Flat(x + 250, y + 3, 64, 13, "Назад", () -> stopGame(), () -> true, () -> false));
            return;
        }
        Station.Kind kind = handler.kind;
        List<Models.Variant> variants = Models.variants(kind);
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
            for (int j = 0; j < Models.TRAILERS.size(); j++) {
                int id = Station.TRAILER_BUTTON + j, index = j;
                addDrawableChild(new Flat(x + 8 + j % 2 * 81, y + 52 + j / 2 * 16, 79, 14, Models.TRAILERS.get(j).title(),
                    () -> click(id), () -> truck(), () -> handler.data.get(2) == index));
            }
            addDrawableChild(new Flat(x + 104, y + 100, 44, 16, "Сборка", this::startGame,
                () -> Station.ready(handler.items, handler.data.get(1), handler.data.get(2)), () -> false));
        }
    }

    private boolean selector() { return handler.kind == Station.Kind.BODY || handler.kind.assembly(); }

    private boolean truck() { return Models.MODELS.get(Math.min(handler.data.get(1), Models.MODELS.size() - 1)).truck(); }

    void startGame() {
        if (!Station.ready(handler.items, handler.data.get(1), handler.data.get(2))) return;
        Models.Model model = Models.MODELS.get(Math.min(handler.data.get(1), Models.MODELS.size() - 1));
        Models.Trailer trailer = model.truck()
            ? Models.TRAILERS.get(Math.min(handler.data.get(2), Models.TRAILERS.size() - 1)) : null;
        play = new Game(this, handler.items, model, trailer);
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
                    click(Station.FINISH);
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
            List<Models.Variant> variants = Models.variants(handler.kind);
            int time = variants.get(Math.min(handler.data.get(1), variants.size() - 1)).time();
            int progress = handler.data.get(0);
            int bar = handler.kind == Station.Kind.ENGINE ? 104 : 84, len = handler.kind == Station.Kind.ENGINE ? 42 : 48;
            c.fill(x + bar, y + 104, x + bar + len + 2, y + 112, 0xff0c1016);
            c.fill(x + bar + 1, y + 105, x + bar + 1 + len * Math.min(progress, time) / Math.max(1, time), y + 111, ACCENT);
        }
    }

    private void line(DrawContext c, String text, int tx, int ty, int color) {
        c.drawText(textRenderer, Text.literal(text), tx, ty, color, false);
    }

    @Override protected void drawForeground(DrawContext c, int mx, int my) {
        if (playing()) return;
        Station.Kind kind = handler.kind;
        line(c, kind.title, 8, 6, WHITE);
        if (selector()) {
            int index = Math.min(handler.data.get(1), Models.MODELS.size() - 1);
            Models.Model shown = Models.MODELS.get(index);
            c.fill(30, 18, 146, 32, ACCENT);
            c.fill(31, 19, 145, 31, 0xff2f6a45);
            String name = textRenderer.trimToWidth(shown.title(), 110);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(name), 88, 22, WHITE);
            line(c, (index + 1) + " / " + Models.MODELS.size() + " · " + (shown.truck() ? "грузовик, " : "легковая, ")
                + shown.year() + " г.", 8, 36, GREY);
        }
        if (kind.assembly()) {
            line(c, "Шины", 6, 118, GREY);
            line(c, "Мотор", 32, 118, GREY);
            line(c, "Кузов", 58, 118, GREY);
            line(c, "Прицеп", 84, 118, GREY);
            line(c, "Итог", 152, 118, GREY);
            Models.Model model = Models.MODELS.get(Math.min(handler.data.get(1), Models.MODELS.size() - 1));
            ItemStack wheels = handler.items.getStack(0), body = handler.items.getStack(1),
                engine = handler.items.getStack(3);
            boolean wheelsOk = wheels.isOf(Cars.WHEEL) && wheels.getCount() >= model.wheels()
                && Parts.data(wheels).getInt("size") == model.size();
            boolean engineOk = engine.isOf(Cars.ENGINE) && Parts.data(engine).getInt("kind") == model.engine();
            boolean bodyOk = body.isOf(Cars.BODY) && Parts.data(body).getString("model").equals(model.id());
            String need = (wheelsOk ? "§a" : "§e") + "Шины " + (wheels.isOf(Cars.WHEEL) ? wheels.getCount() : 0) + "/"
                + model.wheels() + " §7· " + (engineOk ? "§a" : "§e") + "Мотор §7· "
                + (bodyOk ? "§a" : "§e") + (model.truck() ? "Кабина" : "Кузов");
            if (model.truck()) {
                boolean ok = Station.ready(handler.items, handler.data.get(1), handler.data.get(2));
                need += " §7· " + (ok ? "§a" : "§e") + "Прицеп";
            }
            line(c, need, 8, 87, WHITE);
        } else if (kind == Station.Kind.ENGINE) {
            Models.Variant v = Models.variants(kind).get(Math.min(handler.data.get(1), 1));
            ItemStack sheets = handler.items.getStack(0), rods = handler.items.getStack(1), coal = handler.items.getStack(2);
            boolean okSheets = Parts.isSheet(sheets) && sheets.getCount() >= v.sheets();
            boolean okRods = Parts.isRod(rods) && rods.getCount() >= v.count();
            boolean okCoal = Parts.isCoal(coal) && coal.getCount() >= v.coal();
            int fuel = handler.data.get(3);
            line(c, (okSheets ? "§a" : "§e") + "Листов: " + v.sheets() + " §7+ " + (okRods ? "§a" : "§e")
                + "прутков: " + v.count(), 8, 56, WHITE);
            line(c, (okCoal ? "§a" : "§e") + "Угля: " + v.coal() + " §7+ " + (fuel >= v.fuel() ? "§a" : "§e")
                + "топлива: " + v.fuel() + " л", 8, 68, WHITE);
            line(c, "§7Бак: " + fuel + " / " + Station.Entity.TANK + " л (канистра в 4-й слот)", 8, 80, WHITE);
            line(c, "Лист", 8, 118, GREY);
            line(c, "Пр.", 32, 118, GREY);
            line(c, "Уг.", 56, 118, GREY);
            line(c, "Бак", 80, 118, GREY);
            line(c, "Готово", 150, 118, GREY);
        } else {
            List<Models.Variant> variants = Models.variants(kind);
            Models.Variant v = variants.get(Math.min(handler.data.get(1), variants.size() - 1));
            ItemStack sheets = handler.items.getStack(0), other = handler.items.getStack(1);
            boolean okSheets = Parts.isSheet(sheets) && sheets.getCount() >= v.sheets();
            boolean okSecond = v.second() == Models.Second.NONE
                || Parts.matches(v.second(), other) && other.getCount() >= v.count();
            String recipe = (okSheets ? "§a" : "§e") + "Листов: " + v.sheets();
            if (v.second() != Models.Second.NONE) {
                recipe += " §7+ " + (okSecond ? "§a" : "§e") + v.second().genitive + ": " + v.count();
            }
            line(c, recipe, 8, 86, WHITE);
            line(c, "Лист", 18, 118, GREY);
            if (kind != Station.Kind.BODY) line(c, kind == Station.Kind.WHEEL ? "Резина" : "Прутки/ковры", 56, 118, GREY);
            line(c, "Готово", 140, 118, GREY);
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
