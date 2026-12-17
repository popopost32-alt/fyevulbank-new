package pass.fyevul;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Окно мэрии: имя, возраст, пол → паспорт. */
final class MayorScreen extends Screen {
    private static final int W = 220, H = 176;

    private final BlockPos pos;
    private TextFieldWidget nameField, ageField;
    private ButtonWidget male, female, submit;
    private boolean isFemale;
    private String name = "", age = "", message = "";
    private int messageColor = 0xffff7b6b;

    MayorScreen(BlockPos pos) {
        super(Text.literal("Мэрия"));
        this.pos = pos;
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }

    @Override protected void init() {
        int x = left(), y = top();
        nameField = new TextFieldWidget(textRenderer, x + 14, y + 48, W - 28, 16, Text.literal("Имя"));
        nameField.setMaxLength(40);
        nameField.setText(name);
        nameField.setPlaceholder(Text.literal("Например: Иван Петров / Ivan Petrov"));
        nameField.setChangedListener(value -> name = value);
        addDrawableChild(nameField);
        ageField = new TextFieldWidget(textRenderer, x + 14, y + 86, 54, 16, Text.literal("Возраст"));
        ageField.setMaxLength(2);
        ageField.setTextPredicate(value -> value.chars().allMatch(Character::isDigit));
        ageField.setText(age);
        ageField.setPlaceholder(Text.literal("14–99"));
        ageField.setChangedListener(value -> age = value);
        addDrawableChild(ageField);
        male = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> setFemale(false))
            .dimensions(x + 84, y + 85, 58, 18).build());
        female = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> setFemale(true))
            .dimensions(x + 148, y + 85, 58, 18).build());
        submit = addDrawableChild(ButtonWidget.builder(Text.literal("Получить паспорт"), button -> send())
            .dimensions(x + 14, y + 130, 120, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), button -> close())
            .dimensions(x + 142, y + 130, 64, 20).build());
        setFemale(isFemale);
        setInitialFocus(nameField);
    }

    private void setFemale(boolean value) {
        isFemale = value;
        male.setMessage(Text.literal(value ? "Мужской" : "§a● Мужской"));
        female.setMessage(Text.literal(value ? "§a● Женский" : "Женский"));
    }

    private void send() {
        int years = 0;
        try {
            years = Integer.parseInt(age.trim());
        } catch (NumberFormatException ignored) {
            // пустой возраст проверит сервер
        }
        String error = Docs.validate(Docs.cleanName(name), years);
        if (error != null) {
            result(false, error);
            return;
        }
        submit.active = false;
        ClientPlayNetworking.send(new Pass.Apply(pos, name, years, isFemale));
    }

    /** Ответ сервера: при успехе окно закрывается. */
    void result(boolean ok, String text) {
        message = text;
        messageColor = ok ? 0xff7bdc8a : 0xffff7b6b;
        if (submit != null) submit.active = true;
        if (ok) {
            if (client != null && client.player != null) client.player.sendMessage(Text.literal("§a" + text), false);
            close();
        }
    }

    @Override public void renderBackground(DrawContext c, int mx, int my, float delta) {
        super.renderBackground(c, mx, my, delta);
        int x = left(), y = top();
        c.fill(x - 2, y - 2, x + W + 2, y + H + 2, 0xff101014);
        c.fill(x, y, x + W, y + H, 0xff202a36);
        c.fill(x, y, x + W, y + 24, 0xff1b3a73);
        c.fill(x, y + 24, x + W, y + 26, 0xffd8b24a);
        c.drawCenteredTextWithShadow(textRenderer, Text.literal("МЭРИЯ ФЬЕВУЛСТАНА"), x + W / 2, y + 4, 0xffffffff);
        c.drawCenteredTextWithShadow(textRenderer, Text.literal("Оформление паспорта гражданина"), x + W / 2, y + 14, 0xffc9d6ee);
        c.drawText(textRenderer, Text.literal("Имя (латиницей или кириллицей)"), x + 14, y + 36, 0xff9aa6b8, false);
        c.drawText(textRenderer, Text.literal("Возраст"), x + 14, y + 74, 0xff9aa6b8, false);
        c.drawText(textRenderer, Text.literal("Пол"), x + 84, y + 74, 0xff9aa6b8, false);
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        int x = left(), y = top();
        if (!message.isEmpty()) {
            var lines = textRenderer.wrapLines(Text.literal(message), W - 28);
            for (int i = 0; i < lines.size() && i < 3; i++) c.drawText(textRenderer, lines.get(i), x + 14, y + 108 + i * 9, messageColor, false);
        }
        var note = textRenderer.wrapLines(Text.literal("Паспорт выдаётся один раз. Потеряете — выдадут дубликат."), W - 28);
        for (int i = 0; i < note.size() && i < 2; i++) c.drawText(textRenderer, note.get(i), x + 14, y + 154 + i * 10, 0xff6d7a8c, false);
    }

    @Override public boolean shouldPause() { return false; }
}
