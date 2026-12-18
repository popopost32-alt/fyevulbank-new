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
        field(c, x + 14, y + 40, "Имя", data.getString("name"));
        int px = x + 14, py = y + 62;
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
            PlayerSkinDrawer.draw(c, entry.getSkinTextures(), px + 4, py + 10, 48);
        } else {
            c.drawCenteredTextWithShadow(textRenderer, Text.literal("ФОТО"), px + 28, py + 30, 0xff8a8576);
        }
        int tx = x + 78;
        field(c, tx, py, "Пол", data.getBoolean("female") ? "женский" : "мужской");
        field(c, tx, py + 19, "Возраст", String.valueOf(data.getInt("age")));
        field(c, tx, py + 38, "Номер", data.getString("number"));
        field(c, tx, py + 57, "Выдан", "день " + (data.getLong("day") + 1));
        field(c, x + 14, y + 138, "Орган выдачи", "Мэрия Фьевулстана");
        c.fill(x + 14, y + 160, x + W - 14, y + 161, INK);
        c.drawText(textRenderer, Text.literal("Подпись"), x + 14, y + 164, FAINT, false);
        c.drawText(textRenderer, Text.literal("§o" + data.getString("name")), x + 62, y + 164, 0xff1c3b8f, false);
    }

    private void field(DrawContext c, int x, int y, String label, String value) {
        c.drawText(textRenderer, Text.literal(label), x, y, FAINT, false);
        int room = W - (x - left()) - 14;
        String shown = value.isEmpty() ? "—" : textRenderer.trimToWidth(value, room);
        c.drawText(textRenderer, Text.literal(shown), x, y + 10, INK, false);
    }

    private static final int GREY = 0xffa39d8c;

    private static net.minecraft.util.Identifier iconId(String name) {
        return net.minecraft.util.Identifier.of("fyevulpass", "textures/gui/icon_" + name + ".png");
    }

    private void icon(DrawContext c, String name, int x, int y, int size) {
        c.drawTexture(iconId(name), x, y, size, size, 0f, 0f, 16, 16, 16, 16);
    }

    /** Место под запись: серая иконка и название; когда запись появится — вместо названия её текст. */
    private void slot(DrawContext c, int x, int y, int w, int h, String icon, String label, String filled) {
        int edge = 0x30000000;
        c.fill(x, y, x + w, y + h, 0x18000000);
        c.fill(x, y, x + w, y + 1, edge);
        c.fill(x, y + h - 1, x + w, y + h, edge);
        c.fill(x, y, x + 1, y + h, edge);
        c.fill(x + w - 1, y, x + w, y + h, edge);
        int size = Math.min(16, h - 4);
        icon(c, icon, x + 3, y + (h - size) / 2, size);
        String text = filled != null ? filled : label;
        c.drawText(textRenderer, Text.literal(textRenderer.trimToWidth(text, w - size - 9)), x + size + 7,
            y + (h - 8) / 2, filled != null ? INK : GREY, false);
    }

    private void strip(DrawContext c, int x, int y, int w, String text, int color) {
        c.fill(x, y, x + w, y + 11, color);
        c.drawCenteredTextWithShadow(textRenderer, Text.literal(text), x + w / 2, y + 2, 0xffffffff);
    }

    private static String at(List<String> lines, int i) { return i < lines.size() ? lines.get(i) : null; }

    private void drawRecords(DrawContext c, int x, int y, Docs.Page page) {
        int lx = x + 12, w = W - 24, top = y + 42;
        switch (page.key()) {
            case "edu1" -> {
                List<String> lines = Docs.lines(data, "edu1");
                String[][] rows = {{"school", "Начальная школа"}, {"school", "Основная школа"},
                    {"scroll", "Аттестат о среднем образовании"}, {"cap", "Колледж, училище"}, {"book", "Курсы и кружки"}};
                for (int i = 0; i < rows.length; i++) slot(c, lx, top + i * 25, w, 22, rows[i][0], rows[i][1], at(lines, i));
            }
            case "edu2" -> {
                List<String> lines = Docs.lines(data, "edu2");
                String[][] rows = {{"cap", "Бакалавриат"}, {"cap", "Магистратура"}, {"scroll", "Аспирантура"},
                    {"medal", "Учёная степень"}, {"book", "Стажировки и практика"}};
                for (int i = 0; i < rows.length; i++) slot(c, lx, top + i * 25, w, 22, rows[i][0], rows[i][1], at(lines, i));
            }
            case "police" -> {
                List<String> lines = Docs.lines(data, "police");
                String[] ranks = {"Рядовой", "Мл. сержант", "Сержант", "Ст. сержант", "Старшина", "Прапорщик",
                    "Мл. лейтенант", "Лейтенант", "Ст. лейтенант", "Капитан", "Майор", "Подполковник", "Полковник", "Генерал"};
                for (int i = 0; i < ranks.length; i++) {
                    int sx = lx + i % 2 * 94, sy = top + i / 2 * 18;
                    slot(c, sx, sy, 90, 17, i < 6 ? "chevron" : i < 13 ? "star" : "badge", ranks[i],
                        lines.contains(ranks[i]) ? ranks[i] : null);
                }
            }
            case "medarmy" -> {
                List<String> med = Docs.lines(data, "med"), army = Docs.lines(data, "army");
                strip(c, lx, top - 2, w, "МЕДИЦИНСКАЯ КАРТА", 0xff9b2d30);
                String[][] a = {{"drop", "Группа крови"}, {"syringe", "Прививки"}, {"cross", "Приёмы врача"}, {"pulse", "Аллергии"}};
                for (int i = 0; i < 4; i++) slot(c, lx + i % 2 * 94, top + 12 + i / 2 * 23, 90, 20, a[i][0], a[i][1], at(med, i));
                strip(c, lx, top + 66, w, "ВОЕННЫЙ БИЛЕТ", 0xff4b5d2a);
                String[][] b = {{"badge", "Воинский учёт"}, {"chevron", "Звание"}, {"helmet", "Служба"}, {"medal", "Награды"}};
                for (int i = 0; i < 4; i++) slot(c, lx + i % 2 * 94, top + 80 + i / 2 * 23, 90, 20, b[i][0], b[i][1], at(army, i));
            }
            case "lic" -> {
                List<String> lines = Docs.lines(data, "lic");
                String[][] a = {{"fish", "Рыбалка"}, {"target", "Охота"}, {"gun", "Оружие"}, {"book", "Преподавание"},
                    {"briefcase", "Коммерция"}, {"dots", "Прочие"}};
                for (int i = 0; i < a.length; i++) slot(c, lx + i % 2 * 94, top + i / 2 * 23, 90, 20, a[i][0], a[i][1], at(lines, i));
                strip(c, lx, top + 74, w, "ВОДИТЕЛЬСКИЕ ПРАВА", 0xff7a4a14);
                String[] cats = {"A", "B", "C", "D", "BE", "CE", "DE", "M"};
                for (int i = 0; i < cats.length; i++) {
                    int cx = lx + i % 4 * 47, cy = top + 88 + i / 4 * 20;
                    c.fill(cx, cy, cx + 43, cy + 17, 0x18000000);
                    c.fill(cx, cy, cx + 43, cy + 1, 0x30000000);
                    c.fill(cx, cy + 16, cx + 43, cy + 17, 0x30000000);
                    c.fill(cx, cy, cx + 1, cy + 17, 0x30000000);
                    c.fill(cx + 42, cy, cx + 43, cy + 17, 0x30000000);
                    icon(c, "car", cx + 3, cy + 1, 15);
                    c.drawText(textRenderer, Text.literal(cats[i]), cx + 22, cy + 5, GREY, false);
                }
            }
            default -> {
                // страницы виз: до четырёх виз, по одной в клетке
                List<String> lines = Docs.lines(data, page.key());
                for (int i = 0; i < 4; i++) {
                    int sx = lx + i % 2 * 94, sy = top + i / 2 * 62;
                    c.fill(sx, sy, sx + 90, sy + 58, 0x14000000);
                    int edge = 0x30000000;
                    c.fill(sx, sy, sx + 90, sy + 1, edge);
                    c.fill(sx, sy + 57, sx + 90, sy + 58, edge);
                    c.fill(sx, sy, sx + 1, sy + 58, edge);
                    c.fill(sx + 89, sy, sx + 90, sy + 58, edge);
                    icon(c, "globe", sx + 4, sy + 4, 16);
                    String entry = at(lines, i);
                    if (entry == null) {
                        c.drawText(textRenderer, Text.literal("Виза"), sx + 24, sy + 8, GREY, false);
                        for (String label : new String[] {"Страна", "Срок", "Цель"}) {
                            int k = java.util.Arrays.asList("Страна", "Срок", "Цель").indexOf(label);
                            c.drawText(textRenderer, Text.literal(label), sx + 6, sy + 24 + k * 11, GREY, false);
                            c.fill(sx + 42, sy + 33 + k * 11 - 9, sx + 84, sy + 33 + k * 11 - 8, 0x30000000);
                        }
                    } else {
                        String[] parts = entry.split("\\|");
                        for (int k = 0; k < parts.length && k < 4; k++) {
                            c.drawText(textRenderer, Text.literal(textRenderer.trimToWidth(parts[k], 80)), sx + 6, sy + 24 + k * 9, INK, false);
                        }
                    }
                }
            }
        }
    }

    @Override public boolean shouldPause() { return false; }
}
