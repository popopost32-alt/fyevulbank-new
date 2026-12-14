package oil.fyevul;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;

final class MachineScreen extends HandledScreen<MachineMenu> {
    private static final int WHITE = 0xffffffff, GREY = 0xff9aa6b8, ACCENT = 0xffffa23a;

    private FlatButton take;

    MachineScreen(MachineMenu menu, PlayerInventory inventory, Text title) {
        super(menu, inventory, title);
        backgroundWidth = 220;
        backgroundHeight = 176;
    }

    @Override protected void init() {
        super.init();
        addDrawableChild(new FlatButton(x + 10, y + 130, 48, "Огонь −", MachineMenu.LESS));
        addDrawableChild(new FlatButton(x + 61, y + 130, 48, "Огонь +", MachineMenu.MORE));
        addDrawableChild(new FlatButton(x + 112, y + 130, 48, "Клапан", MachineMenu.VALVE));
        addDrawableChild(new FlatButton(x + 163, y + 130, 47, "Старт", MachineMenu.START));
        take = addDrawableChild(new FlatButton(x + 150, y + 2, 60, "Забрать", MachineMenu.TAKE));
        take.visible = false;
    }

    private void click(int id) {
        if (client != null && client.interactionManager != null) {
            client.interactionManager.clickButton(handler.syncId, id);
        }
    }

    @Override protected void drawBackground(DrawContext c, float delta, int mx, int my) {
        c.fill(x - 2, y - 2, x + backgroundWidth + 2, y + backgroundHeight + 2, 0xff101014);
        c.fill(x, y, x + backgroundWidth, y + backgroundHeight, 0xff202a36);
        c.fill(x, y, x + backgroundWidth, y + 3, ACCENT);
    }

    private void line(DrawContext c, String text, int tx, int ty, int color) {
        c.drawTextWithShadow(textRenderer, Text.literal(text), tx, ty, color);
    }

    private void bar(DrawContext c, int ty, int value, int max, int color) {
        c.fill(10, ty, 210, ty + 7, 0xff0c1016);
        c.fill(10, ty, 10 + Math.max(0, Math.min(200, 200 * value / max)), ty + 7, color);
    }

    @Override protected void drawForeground(DrawContext c, int mx, int my) {
        int kind = handler.get(MachineMenu.KIND), temp = handler.get(MachineMenu.TEMP);
        int target = Cooking.TARGET[kind], half = Cooking.HALF[kind];
        line(c, title.getString(), 10, 9, WHITE);
        line(c, "Нефть " + handler.get(MachineMenu.OIL) + " л", 10, 21, GREY);
        take.visible = kind == 5;
        String unit = kind == 5 ? " шт." : " л";
        String out = "Готово " + handler.get(MachineMenu.OUTPUT) + unit;
        line(c, out, 210 - textRenderer.getWidth(out), 21, GREY);

        line(c, "Температура " + temp + "° (нужно " + (target - half) + "–" + (target + half) + "°)", 10, 36, WHITE);
        c.fill(10, 46, 210, 58, 0xff0c1016);
        c.fill(10 + (target - half) * 200 / 560, 46, 10 + (target + half) * 200 / 560, 58, 0xff2f8a45);
        int needle = 10 + Math.max(0, Math.min(198, temp * 200 / 560));
        c.fill(needle, 44, needle + 2, 60, WHITE);

        int pressure = handler.get(MachineMenu.PRESSURE);
        line(c, "Давление " + pressure + "%", 10, 64, pressure > 75 ? 0xffff6060 : WHITE);
        bar(c, 74, pressure, 100, pressure > 75 ? 0xffe04040 : 0xff4f9ad8);
        line(c, "Варка", 10, 86, WHITE);
        bar(c, 96, handler.get(MachineMenu.PROGRESS), Cooking.NEEDED, ACCENT);
        line(c, "Огонь: " + handler.get(MachineMenu.BURNER) + " / " + Cooking.MAX_BURNER, 10, 108, GREY);

        String status = switch (handler.get(MachineMenu.STATE)) {
            case Cooking.COOKING -> "Держи стрелку в зелёной зоне";
            case Cooking.DONE -> "§aГотово: +" + handler.get(MachineMenu.RESULT) / (kind == 5 ? 100 : 1) + unit;
            case Cooking.BURNT -> "§cПерегрел, партия сгорела";
            case Cooking.BURST -> "§cСорвало клапан: давление";
            case Cooking.COLD -> "§cСлишком долго, партия испорчена";
            default -> handler.get(MachineMenu.OIL) < MachineEntity.BATCH
                ? "§eНужно 1000 л нефти: подведи трубу" : "Нажми «Старт»";
        };
        line(c, status, 10, 156, WHITE);
    }

    /** Плоская кнопка в стиле других модов ФьевулБанка. */
    private final class FlatButton extends PressableWidget {
        private final int id;

        FlatButton(int bx, int by, int width, String label, int id) {
            super(bx, by, width, 18, Text.literal(label));
            this.id = id;
        }

        @Override public void onPress() { click(id); }

        @Override protected void renderWidget(DrawContext c, int mx, int my, float delta) {
            int bx = getX(), by = getY();
            c.fill(bx, by, bx + getWidth(), by + getHeight(), ACCENT);
            c.fill(bx + 1, by + 1, bx + getWidth() - 1, by + getHeight() - 1,
                isSelected() ? 0xff33506e : 0xff1b2838);
            c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(),
                bx + getWidth() / 2, by + 5, WHITE);
        }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
