package phone.fyevul;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;

/** Плоская скруглённая кнопка в цвете модели телефона. */
final class PhoneButton extends PressableWidget {
    private static final int[] ACCENT = {0xffff8fb4, 0xff4fb4ff, 0xff5fe0a8, 0xffffa04a, 0xff56c9bd};
    private final int accent;
    private final Runnable action;

    PhoneButton(int x, int y, int width, String label, int model, Runnable action) {
        super(x, y, width, 18, Text.literal(label));
        this.accent = ACCENT[model];
        this.action = action;
    }

    @Override public void onPress() { action.run(); }

    private static void rounded(DrawContext c, int x0, int y0, int x1, int y1, int color) {
        c.fill(x0 + 2, y0, x1 - 2, y1, color);
        c.fill(x0, y0 + 2, x0 + 2, y1 - 2, color);
        c.fill(x1 - 2, y0 + 2, x1, y1 - 2, color);
    }

    @Override protected void renderWidget(DrawContext c, int mx, int my, float delta) {
        int x = getX(), y = getY(), right = x + getWidth(), bottom = y + getHeight();
        rounded(c, x, y, right, bottom, accent);
        rounded(c, x + 1, y + 1, right - 1, bottom - 1, isSelected() ? 0xff33506e : 0xff1b2838);
        c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(),
            x + getWidth() / 2, y + 5, isSelected() ? accent : 0xffffffff);
    }

    @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
    }
}
