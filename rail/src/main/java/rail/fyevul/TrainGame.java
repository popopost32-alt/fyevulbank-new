package rail.fyevul;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/** Мини-игра сборки: кран переносит тележки, силовой агрегат и кузов со склада слева на подсвеченные места. */
final class TrainGame {
    static final int WIDTH = 320, HEIGHT = 190;
    /** Склады по номеру детали: 1 тележки, 2 кузов, 3 силовой агрегат. */
    private static final int[][] BINS = {null, {8, 34, 76, 64}, {8, 102, 76, 132}, {8, 68, 76, 98}};

    private final Inventory items;
    final TrainModels.Model model;
    private final int[][] spots;
    private final int[] size;
    int bogies;
    boolean body, power, done;
    private long doneAt, noteAt;
    private String note = "";
    private int hold; // 0 ничего, 1 тележка, 2 кузов, 3 силовой агрегат
    private float px = 160, py = 90;
    private long last = System.nanoTime();
    private float aimX = -1, aimY;

    TrainGame(Inventory items, TrainModels.Model model) {
        this.items = items;
        this.model = model;
        this.spots = TrainArt.bogieSpots(model);
        this.size = TrainArt.size(model);
    }

    /** Что нужно положить следующим: 1 тележку, 3 силовой агрегат, 2 кузов, 0 всё готово. */
    int next() {
        if (bogies < model.bogies()) return 1;
        if (model.loco() && !power) return 3;
        if (!body) return 2;
        return 0;
    }

    private static String name(int part) {
        return switch (part) {
            case 1 -> "тележки";
            case 2 -> "кузов";
            case 3 -> "силовой агрегат";
            default -> "ничего";
        };
    }

    private void say(String text) {
        note = text;
        noteAt = System.currentTimeMillis();
    }

    private int stock(int part) {
        return switch (part) {
            case 1 -> items.getStack(0).getCount() - bogies;
            case 2 -> items.getStack(1).isEmpty() || body ? 0 : 1;
            default -> items.getStack(2).isEmpty() || power ? 0 : 1;
        };
    }

    private float[] target(int part) {
        if (part == 1) return new float[] {spots[bogies][0], spots[bogies][1]};
        return part == 2 ? TrainArt.bodySpot(model) : TrainArt.powerSpot(model);
    }

    private boolean near() {
        float[] t = target(hold);
        float dx = Math.abs(px - t[0]), dy = Math.abs(py - t[1]);
        return switch (hold) {
            case 1 -> Math.hypot(dx, dy) <= 20;
            case 3 -> dx <= 28 && dy <= 22;
            default -> dx <= 44 && dy <= 30;
        };
    }

    private void placed() {
        if (hold == 1) bogies++;
        else if (hold == 3) power = true;
        else body = true;
        hold = 0;
        if (next() == 0) {
            done = true;
            doneAt = System.currentTimeMillis();
        }
    }

    /** Для проверок: что сейчас держит кран. */
    int holding() { return hold; }

    /** Для проверок: взять нужную деталь и держать кран в точке. */
    void aim(int x, int y, boolean take) {
        aimX = x;
        aimY = y;
        px = x;
        py = y;
        if (take && next() != 0) hold = next();
    }

    /** Для проверок: само ставит несколько деталей по порядку. */
    void auto(int steps) {
        for (int i = 0; i < steps && next() != 0; i++) {
            hold = next();
            placed();
        }
    }

    boolean click(int mx, int my, int button) {
        if (done) return true;
        if (button == 1) {
            hold = 0;
            return true;
        }
        if (hold == 0) {
            for (int part = 1; part <= 3; part++) {
                int[] bin = BINS[part];
                if (mx < bin[0] || mx >= bin[2] || my < bin[1] || my >= bin[3]) continue;
                if (part == next() && stock(part) > 0) {
                    hold = part;
                    px = mx;
                    py = my;
                } else {
                    say(next() == 0 ? "Всё поставлено" : "Сейчас нужно: " + name(next()));
                }
                return true;
            }
            return true;
        }
        if (near()) placed();
        else say("Мимо: несите на зелёное место");
        return true;
    }

    /** Закончили ли показывать «Готово» и пора отправлять сборку на сервер. */
    boolean finished() { return done && System.currentTimeMillis() - doneAt > 1100; }

    void draw(DrawContext c, int ox, int oy, int mx, int my) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        float lx = Math.max(12, Math.min(308, aimX >= 0 ? aimX : mx - ox));
        float ly = Math.max(40, Math.min(166, aimX >= 0 ? aimY : my - oy));
        float k = 1 - (float) Math.exp(-dt * 14);
        px += (lx - px) * k;
        py += (ly - py) * k;
        TextRenderer text = MinecraftClient.getInstance().textRenderer;
        MatrixStack matrices = c.getMatrices();
        matrices.push();
        matrices.translate(ox, oy, 0);
        scene(c, text);
        matrices.pop();
    }

    private void scene(DrawContext c, TextRenderer text) {
        c.fill(-2, -2, WIDTH + 2, HEIGHT + 2, 0xff101014);
        c.fill(0, 0, WIDTH, HEIGHT, 0xff202a36);
        c.fill(0, 0, WIDTH, 3, 0xffffa23a);
        c.fill(6, 18, 314, 184, 0xff2a3442);
        for (int x = 86; x < 314; x += 40) c.fill(x, 18, x + 1, 170, 0xff303c4c);
        c.fill(6, 170, 314, 184, 0xff14171c);
        for (int x = 14; x < 314; x += 6) c.fill(x, 171, x + 3, 173, 0xff3a2f24); // шпалы
        c.fill(6, 169, 314, 171, 0xff9aa2ae);                                    // рельс
        c.fill(6, 24, 314, 28, 0xff4a505c);
        for (int x = 6; x < 314; x += 12) c.fill(x, 24, x + 6, 25, 0xffe0b030);
        c.fill(6, 24, 10, 170, 0xff39404c);
        c.fill(310, 24, 314, 170, 0xff39404c);
        c.drawText(text, Text.literal("Сборка: " + model.title()), 8, 6, 0xffffff, false);

        int want = next();
        long ms = System.currentTimeMillis();
        for (int part = 1; part <= 3; part++) { // склад слева
            int[] bin = BINS[part];
            boolean unused = part == 3 && !model.loco();
            int count = unused ? 0 : stock(part);
            c.fill(bin[0] - 1, bin[1] - 1, bin[2] + 1, bin[3] + 1,
                part == want && hold == 0 && ms / 300 % 2 == 0 ? 0xffffd060 : 0xff0c1016);
            c.fill(bin[0], bin[1], bin[2], bin[3], 0xff38424f);
            Item item = part == 1 ? Rail.BOGIE : part == 2 ? Rail.TRAIN_BODY : Rail.POWER_UNIT;
            c.drawItem(new ItemStack(item), bin[0] + 3, bin[1] + 7);
            String label = part == 1 ? "Тележки" : part == 2 ? (model.loco() ? "Кузов" : "Вагон") : "Агрегат";
            c.drawText(text, Text.literal(label), bin[0] + 22, bin[1] + 5, 0xe0e0e0, false);
            if (!unused) c.drawText(text, Text.literal("×" + Math.max(0, count)), bin[0] + 22, bin[1] + 16, 0xffe08a, false);
            if (count <= 0) c.fill(bin[0], bin[1], bin[2], bin[3], 0x90101820);
        }

        for (int[] s : spots) TrainArt.bogie(c, s[0], s[1], 1);             // контуры мест
        if (!body) TrainArt.body(c, model, 1);
        if (model.loco() && !power) {
            float[] p = TrainArt.powerSpot(model);
            TrainArt.power(c, model, Math.round(p[0]), Math.round(p[1]), 1);
        }

        for (int i = 0; i < bogies; i++) TrainArt.bogie(c, spots[i][0], spots[i][1], 0);
        if (body) TrainArt.body(c, model, 0);
        if (power) {
            float[] p = TrainArt.powerSpot(model);
            TrainArt.power(c, model, Math.round(p[0]), Math.round(p[1]), 0);
        }

        if (want == 1) { // подсвеченное место
            TrainArt.bogie(c, spots[bogies][0], spots[bogies][1], 2);
        } else if (want == 3) {
            float[] p = TrainArt.powerSpot(model);
            TrainArt.power(c, model, Math.round(p[0]), Math.round(p[1]), 2);
        } else if (want == 2) {
            TrainArt.body(c, model, 2);
        }

        int px = Math.round(this.px), py = Math.round(this.py); // кран
        int top = hold == 2 ? py - size[1] / 2 : hold == 3 ? py - 10 : hold == 1 ? py - 8 : py - 8;
        if (hold != 2) {
            c.fill(px, 32, px + 1, top, 0xffc0c4cc);
        } else {
            TrainArt.line(c, px, 32, px - 40, top, 0xffc0c4cc);
            TrainArt.line(c, px, 32, px + 40, top, 0xffc0c4cc);
        }
        c.fill(px - 9, 24, px + 9, 32, 0xffe0b030);
        c.fill(px - 9, 31, px + 9, 32, 0xff806010);
        if (hold == 0) { // крюк
            c.fill(px - 1, py - 8, px + 1, py, 0xffd0d4dc);
            c.fill(px - 4, py - 1, px + 1, py + 1, 0xffd0d4dc);
            c.fill(px - 4, py - 4, px - 2, py, 0xffd0d4dc);
        } else if (hold == 1) {
            TrainArt.bogie(c, px, py, 0);
        } else if (hold == 3) {
            TrainArt.power(c, model, px, py, 0);
        } else {
            int[] s = size;
            net.minecraft.client.gui.DrawContext cc = c;
            cc.getMatrices().push();
            cc.getMatrices().translate(px - (TrainArt.X0 + s[0] / 2f), py - (TrainArt.bodyBottom() - s[1] / 2f), 0);
            TrainArt.body(cc, model, 0);
            cc.getMatrices().pop();
        }

        String status;
        int color = 0xd0d0d0;
        if (done) {
            status = "Сборка завершена!";
            color = 0x70ff70;
        } else if (ms - noteAt < 1800 && !note.isEmpty()) {
            status = note;
            color = 0xffb050;
        } else if (hold == 0) {
            status = "Возьмите " + name(want) + " на складе слева (клик)";
        } else {
            status = "Несите на зелёное место и кликните";
        }
        c.fill(74, 171, 313, 183, 0xff14171c);
        c.drawText(text, Text.literal(status), 76, 173, color, false);
    }
}
