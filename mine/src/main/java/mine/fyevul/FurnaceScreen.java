package mine.fyevul;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;

final class FurnaceScreen extends HandledScreen<Furnace.Menu> {
    FurnaceScreen(Furnace.Menu menu, PlayerInventory inventory, Text title) { super(menu, inventory, title); }

    @Override protected void drawBackground(DrawContext c, float delta, int mx, int my) {
        c.fill(x, y, x + backgroundWidth, y + backgroundHeight, 0xFF101010);
        c.fill(x + 2, y + 2, x + backgroundWidth - 2, y + backgroundHeight - 2, 0xFF3A3D42);
        for (var slot : handler.slots) {
            if (!slot.isEnabled()) continue;
            c.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF15171A);
            c.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF80848C);
        }
        int progress = handler.data.get(0);
        c.fill(x + 66, y + 41, x + 110, y + 49, 0xFF15171A);
        c.fill(x + 67, y + 42, x + 67 + 42 * progress / Furnace.TIME, y + 48, 0xFFFF8C1A);
        if (!handler.kind.fuel) { // катящиеся валки
            int shift = progress == 0 ? 0 : (int) (System.currentTimeMillis() / 60 % 10);
            c.fill(x + 66, y + 62, x + 112, y + 64, 0xFF80848C);
            for (int i = 0; i < 4; i++) c.fill(x + 66 + i * 10 + shift, y + 56, x + 72 + i * 10 + shift, y + 62, 0xFFB8BEC8);
            return;
        }
        for (int i = 0; i < 5; i++) { // пламя под стрелкой
            int high = progress == 0 ? 2 : 4 + (int) ((System.currentTimeMillis() / 90 + i * 3) % 7);
            c.fill(x + 72 + i * 7, y + 68 - high, x + 77 + i * 7, y + 68, progress == 0 ? 0xFF55585E : 0xFFFF5A14);
        }
    }

    @Override protected void drawForeground(DrawContext c, int mx, int my) {
        c.drawText(textRenderer, title, 8, 6, 0xFFFFFF, false);
        c.drawText(textRenderer, handler.kind.in, 41 - textRenderer.getWidth(handler.kind.in), handler.kind.fuel ? 26 : 41, 0xD0D0D0, false);
        if (handler.kind.fuel) c.drawText(textRenderer, "Уголь", 10, 56, 0xD0D0D0, false);
        c.drawText(textRenderer, handler.kind.out, 136, 41, 0xD0D0D0, false);
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);
        drawMouseoverTooltip(c, mx, my);
    }
}
