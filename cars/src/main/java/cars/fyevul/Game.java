package cars.fyevul;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/** Мини-игра сборки: кран переносит колёса, кузов и прицеп со склада слева на подсвеченные места. */
final class Game {
    static final int WIDTH = 320, HEIGHT = 190;
    private static final int[][] BINS = {{10, 34, 72, 64}, {10, 68, 72, 98}, {10, 102, 72, 132}, {10, 136, 72, 166}};

    private final StationScreen screen;
    private final Inventory items;
    final Models.Model model;
    final Models.Trailer trailer;
    private final int[][] spots;
    private final int[] bodyBox, trailerBox;
    int wheels;
    boolean body, towed, engine, done;
    private long doneAt, noteAt;
    private String note = "";
    private int hold; // 0 ничего, 1 колесо, 2 кузов, 3 прицеп
    private float px = 160, py = 90;
    private long last = System.nanoTime();
    private float aimX = -1, aimY;

    Game(StationScreen screen, Inventory items, Models.Model model, Models.Trailer trailer) {
        this.screen = screen;
        this.items = items;
        this.model = model;
        this.trailer = trailer;
        this.spots = Art.wheelSpots(model);
        this.bodyBox = Art.bodyBox(model);
        this.trailerBox = Art.trailerBox();
    }

    /** Что нужно положить следующим: 1 колесо, 2 кузов, 3 прицеп, 0 всё готово. */
    int next() {
        if (wheels < model.wheels()) return 1;
        if (!engine) return 4;
        if (!body) return 2;
        if (model.truck() && !towed) return 3;
        return 0;
    }

    private static String name(int part) {
        return switch (part) {
            case 1 -> "колёса";
            case 2 -> "кузов";
            case 3 -> "прицеп";
            case 4 -> "двигатель";
            default -> "ничего";
        };
    }

    private void say(String text) {
        note = text;
        noteAt = System.currentTimeMillis();
    }

    private int stock(int part) {
        return switch (part) {
            case 1 -> items.getStack(0).getCount() - wheels;
            case 2 -> items.getStack(1).isEmpty() || body ? 0 : 1;
            case 4 -> items.getStack(3).isEmpty() || engine ? 0 : 1;
            default -> items.getStack(2).isEmpty() || towed ? 0 : 1;
        };
    }

    private float[] target(int part) {
        if (part == 1) return new float[] {spots[wheels][0], spots[wheels][1]};
        if (part == 4) return Art.engineSpot(model);
        if (part == 2) {
            return new float[] {Art.bodyX(model) + bodyBox[0] / 2f, Art.GROUND - (bodyBox[1] + bodyBox[2]) / 2f};
        }
        return new float[] {Art.TRAILER_X + trailerBox[0] / 2f, Art.GROUND - (trailerBox[1] + trailerBox[2]) / 2f};
    }

    private boolean near() {
        float[] t = target(hold);
        float dx = Math.abs(px - t[0]), dy = Math.abs(py - t[1]);
        if (hold == 4) return dx <= 24 && dy <= 20;
        return hold == 1 ? Math.hypot(dx, dy) <= 18 : dx <= (hold == 2 ? 28 : 34) && dy <= (hold == 2 ? 22 : 26);
    }

    private void placed() {
        if (hold == 1) wheels++;
        else if (hold == 4) engine = true;
        else if (hold == 2) body = true;
        else towed = true;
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
            for (int part = 1; part <= 4; part++) {
                int[] bin = BINS[part - 1];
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
        scene(c, text, mx - ox, my - oy);
        matrices.pop();
    }

    private void scene(DrawContext c, TextRenderer text, int mx, int my) {
        c.fill(-2, -2, WIDTH + 2, HEIGHT + 2, 0xff101014);
        c.fill(0, 0, WIDTH, HEIGHT, 0xff202a36);
        c.fill(0, 0, WIDTH, 3, 0xffffa23a);
        c.fill(6, 18, 314, 184, 0xff2a3442);
        for (int x = 46; x < 314; x += 40) c.fill(x, 18, x + 1, 170, 0xff303c4c);
        c.fill(6, 170, 314, 184, 0xff14171c);
        for (int x = 14; x < 314; x += 28) c.fill(x, 177, x + 14, 179, 0xffd8b030);
        c.fill(6, 24, 314, 28, 0xff4a505c);
        for (int x = 6; x < 314; x += 12) c.fill(x, 24, x + 6, 25, 0xffe0b030);
        c.fill(6, 24, 10, 170, 0xff39404c);
        c.fill(310, 24, 314, 170, 0xff39404c);
        c.drawText(text, Text.literal("Сборка: " + model.title() + (trailer == null ? "" : " + " + trailer.title())),
            8, 6, 0xffffff, false);

        int want = next();
        long ms = System.currentTimeMillis();
        for (int part = 1; part <= 4; part++) { // склад слева
            int[] bin = BINS[part - 1];
            boolean unused = part == 3 && !model.truck();
            int count = unused ? 0 : stock(part);
            c.fill(bin[0] - 1, bin[1] - 1, bin[2] + 1, bin[3] + 1,
                part == want && hold == 0 && ms / 300 % 2 == 0 ? 0xffffd060 : 0xff0c1016);
            c.fill(bin[0], bin[1], bin[2], bin[3], 0xff38424f);
            Item item = part == 1 ? Cars.WHEEL : part == 2 ? Cars.BODY : part == 3 ? Cars.TRAILER : Cars.ENGINE;
            c.drawItem(new ItemStack(item), bin[0] + 3, bin[1] + 7);
            String label = part == 1 ? "Колёса" : part == 2 ? (model.truck() ? "Кабина" : "Кузов") : part == 3 ? "Прицеп" : "Мотор";
            c.drawText(text, Text.literal(label), bin[0] + 22, bin[1] + 5, 0xe0e0e0, false);
            if (!unused) c.drawText(text, Text.literal("×" + Math.max(0, count)), bin[0] + 22, bin[1] + 16, 0xffe08a, false);
            if (count <= 0) c.fill(bin[0], bin[1], bin[2], bin[3], 0x90101820);
        }

        for (int[] s : spots) Art.wheel(c, s[0], s[1], s[2], 1, s[3] == 1); // контуры мест
        if (!body) Art.body(c, model, Art.bodyX(model), Art.GROUND, 1);
        if (model.truck() && !towed) Art.trailer(c, trailer, Art.TRAILER_X, Art.GROUND, 1);

        if (towed) Art.trailer(c, trailer, Art.TRAILER_X, Art.GROUND, 0);
        for (int i = 0; i < wheels; i++) if (spots[i][3] == 1) Art.wheel(c, spots[i][0], spots[i][1], spots[i][2], 0, true);
        if (body) Art.body(c, model, Art.bodyX(model), Art.GROUND, 0);
        if (engine) {
            float[] e = Art.engineSpot(model);
            Art.engine(c, model, Math.round(e[0]), Math.round(e[1]), 0);
        }
        for (int i = 0; i < wheels; i++) if (spots[i][3] == 0) Art.wheel(c, spots[i][0], spots[i][1], spots[i][2], 0, false);

        if (want == 1) { // подсвеченное место
            int[] s = spots[wheels];
            Art.wheel(c, s[0], s[1], s[2], 2, s[3] == 1);
        } else if (want == 4) {
            float[] e = Art.engineSpot(model);
            Art.engine(c, model, Math.round(e[0]), Math.round(e[1]), 2);
        } else if (want == 2) {
            Art.body(c, model, Art.bodyX(model), Art.GROUND, 2);
        } else if (want == 3) {
            Art.trailer(c, trailer, Art.TRAILER_X, Art.GROUND, 2);
        }

        int px = Math.round(this.px), py = Math.round(this.py); // кран
        int top = py - 8;
        if (hold == 1) top = py - spots[0][2];
        else if (hold == 4) top = py - 10;
        else if (hold == 2) top = py - (bodyBox[2] - bodyBox[1]) / 2;
        else if (hold == 3) top = py - (trailerBox[2] - trailerBox[1]) / 2;
        if (hold == 0 || hold == 1 || hold == 4) {
            c.fill(px, 32, px + 1, top, 0xffc0c4cc);
        } else {
            int half = hold == 2 ? 28 : 34;
            Art.line(c, px, 32, px - half, top, 0xffc0c4cc);
            Art.line(c, px, 32, px + half, top, 0xffc0c4cc);
        }
        c.fill(px - 9, 24, px + 9, 32, 0xffe0b030);
        c.fill(px - 9, 31, px + 9, 32, 0xff806010);
        if (hold == 0) { // крюк
            c.fill(px - 1, py - 8, px + 1, py, 0xffd0d4dc);
            c.fill(px - 4, py - 1, px + 1, py + 1, 0xffd0d4dc);
            c.fill(px - 4, py - 4, px - 2, py, 0xffd0d4dc);
        } else if (hold == 1) {
            Art.wheel(c, px, py, spots[0][2], 0, false);
        } else if (hold == 4) {
            Art.engine(c, model, px, py, 0);
        } else if (hold == 2) {
            Art.body(c, model, px - bodyBox[0] / 2, py + (bodyBox[1] + bodyBox[2]) / 2, 0);
        } else {
            Art.trailer(c, trailer, px - trailerBox[0] / 2, py + (trailerBox[1] + trailerBox[2]) / 2, 0);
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
