package pass.fyevul;

import java.util.List;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Книжка-паспорт на 10 страниц: паспорт, мед. карта, военный билет, зачётки, лицензии, визы. */
final class PassportScreen extends Screen {
    private static final int W = 208, H = 216, PAPER = 0xffefe6cf, INK = 0xff2b2a33, FAINT = 0xff8a8576;

    private final NbtCompound data;
    private int page;
    private ButtonWidget prev, next;

    PassportScreen(NbtCompound data) {
        super(Text.literal("Паспорт"));
        this.data = data;
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    @Override protected void init() {
        int x = left(), y = top();
        prev = addDrawableChild(ButtonWidget.builder(Text.literal("<"), button -> turn(-1))
            .dimensions(x + 10, y + H - 26, 24, 16).build());
        next = addDrawableChild(ButtonWidget.builder(Text.literal(">"), button -> turn(1))
            .dimensions(x + W - 34, y + H - 26, 24, 16).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), button -> close())
            .dimensions(x + W / 2 - 30, y + H - 26, 60, 16).build());
        turn(0);
    }

    private void turn(int by) {
        page = Math.max(0, Math.min(Docs.PAGES.size() - 1, page + by));
        prev.active = page > 0;
        next.active = page < Docs.PAGES.size() - 1;
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) { turn(-1); return true; }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) { turn(1); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        turn(vertical > 0 ? -1 : 1);
        return true;
    }

    /** Закладки на правом краю: клик открывает страницу. */
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = left() + W, y = top() + 8;
        for (int i = 0; i < Docs.PAGES.size(); i++) {
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y + i * 19 && mouseY < y + i * 19 + 17) {
                turn(i - page);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public void renderBackground(DrawContext c, int mx, int my, float delta) {
        super.renderBackground(c, mx, my, delta);
        int x = left(), y = top();
        Docs.Page current = Docs.PAGES.get(page);
        for (int i = 0; i < Docs.PAGES.size(); i++) {
            int ty = y + 8 + i * 19;
            int color = Docs.PAGES.get(i).color();
            c.fill(x + W - 2, ty, x + W + 16, ty + 17, 0xff101014);
            c.fill(x + W, ty + 1, x + W + 15, ty + 16, color);
            if (i == page) c.fill(x + W - 2, ty + 1, x + W + 1, ty + 16, color);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(String.valueOf(i + 1 == 10 ? 0 : i + 1)),
                x + W + 8, ty + 5, 0xffffffff);
        }
        c.fill(x - 3, y - 3, x + W + 3, y + H + 3, 0xff0c1224);
        c.fill(x - 1, y - 1, x + W + 1, y + H + 1, 0xff1b3a73);
        c.fill(x + 3, y + 3, x + W - 3, y + H - 3, PAPER);
        int band = current.color();
        c.fill(x + 3, y + 3, x + W - 3, y + 33, band);
        c.fill(x + 3, y + 33, x + W - 3, y + 35, 0xffd8b24a);
        if (page == 0) {
            c.drawCenteredTextWithShadow(textRenderer, Text.literal("ФЬЕВУЛСТАН"), x + W / 2, y + 9, 0xffffe08a);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(current.title()), x + W / 2, y + 21, 0xffffffff);
            drawMain(c, x, y);
        } else {
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(current.title()), x + W / 2, y + 11, 0xffffffff);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal(current.subtitle()), x + W / 2, y + 22, 0xffd9dfee);
            drawRecords(c, x, y, current);
        }
        c.drawCenteredTextWithShadow(textRenderer, Text.literal((page + 1) + " / " + Docs.PAGES.size()),
            x + W / 2, y + H - 40, 0xff6b6759);
    }

    private void drawMain(DrawContext c, int x, int y) {
        int px = x + 14, py = y + 46;
        c.fill(px - 1, py - 1, px + 57, py + 69, 0xff6b6759);
        c.fill(px, py, px + 56, py + 68, 0xffd5cdb4);
        PlayerListEntry entry = null;
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            if (mc.getNetworkHandler() != null) {
                entry = mc.getNetworkHandler().getPlayerListEntry(UUID.fromString(data.getString("owner")));
            }
        } catch (IllegalArgumentException ignored) {
            // нет владельца — пустая рамка
        }
        if (entry != null) {
            PlayerSkinDrawer.draw(c, entry.getSkinTextures(), px + 4, py + 6, 48);
        } else {
            c.drawCenteredTextWithShadow(textRenderer, Text.literal("ФОТО"), px + 28, py + 30, 0xff8a8576);
        }
        int tx = x + 78;
        field(c, tx, py, "Имя", data.getString("name"));
        field(c, tx, py + 17, "Пол", data.getBoolean("female") ? "женский" : "мужской");
        field(c, tx, py + 34, "Возраст", String.valueOf(data.getInt("age")));
        field(c, tx, py + 51, "Номер", data.getString("number"));
        field(c, x + 14, py + 78, "Выдан", "день " + (data.getLong("day") + 1) + " от основания");
        field(c, x + 14, py + 95, "Орган", "Мэрия Фьевулстана");
        c.fill(x + 14, py + 128, x + W - 14, py + 129, INK);
        c.drawText(textRenderer, Text.literal("Подпись"), x + 14, py + 132, FAINT, false);
        c.drawText(textRenderer, Text.literal("§o" + data.getString("name")), x + 62, py + 132, 0xff1c3b8f, false);
    }

    private void field(DrawContext c, int x, int y, String label, String value) {
        c.drawText(textRenderer, Text.literal(label), x, y, FAINT, false);
        var lines = textRenderer.wrapLines(Text.literal(value), W - (x - left()) - 14);
        c.drawText(textRenderer, lines.isEmpty() ? Text.literal("—").asOrderedText() : lines.get(0), x, y + 8, INK, false);
    }

    private void drawRecords(DrawContext c, int x, int y, Docs.Page page) {
        List<String> lines = Docs.lines(data, page.key());
        int top = y + 44;
        for (int i = 0; i < 10; i++) {
            int ly = top + i * 12;
            c.fill(x + 12, ly + 11, x + W - 12, ly + 12, 0x33000000);
            if (i < lines.size()) c.drawText(textRenderer, Text.literal(lines.get(i)), x + 14, ly + 2, INK, false);
        }
        if (lines.isEmpty()) {
            c.drawCenteredTextWithShadow(textRenderer, Text.literal("§7Записей пока нет"), x + W / 2, top + 54, 0xff8a8576);
        }
        if (page.key().startsWith("visa")) {
            // рамка под штамп
            int bx = x + W - 70, by = y + 150;
            int stamp = 0x445a3a86;
            c.fill(bx, by, bx + 56, by + 1, stamp);
            c.fill(bx, by + 21, bx + 56, by + 22, stamp);
            c.fill(bx, by, bx + 1, by + 22, stamp);
            c.fill(bx + 55, by, bx + 56, by + 22, stamp);
        }
    }

    @Override public boolean shouldPause() { return false; }
}
