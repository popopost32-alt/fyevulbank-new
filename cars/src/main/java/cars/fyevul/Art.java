package cars.fyevul;

import net.minecraft.client.gui.DrawContext;

/** Рисунки деталей сбоку для мини-игры сборки. Локальные координаты: x вправо, h вверх от земли. */
final class Art {
    private Art() {}

    static final int GROUND = 170, CAR_X = 130, TRACTOR_X = 220, TRAILER_X = 100;

    /** mode: 0 обычный, 1 контур места, 2 подсвеченное место. */
    static int tone(int color, int mode) {
        if (mode == 1) return 0x40a8b4c0;
        if (mode == 2) {
            int alpha = 0x50 + (int) ((Math.sin(System.currentTimeMillis() / 180.0) + 1) * 0x24);
            return (alpha << 24) | 0x3cff50;
        }
        return color;
    }

    static void poly(DrawContext c, int ox, int oy, int[][] pts, int color) {
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int[] p : pts) {
            minY = Math.min(minY, oy - p[1]);
            maxY = Math.max(maxY, oy - p[1]);
        }
        for (int y = minY; y < maxY; y++) {
            double mid = y + 0.5, lo = 1e9, hi = -1e9;
            for (int i = 0; i < pts.length; i++) {
                int[] a = pts[i], b = pts[(i + 1) % pts.length];
                double ya = oy - a[1], yb = oy - b[1];
                if ((ya <= mid && mid < yb) || (yb <= mid && mid < ya)) {
                    double x = ox + a[0] + (mid - ya) / (yb - ya) * (b[0] - a[0]);
                    lo = Math.min(lo, x);
                    hi = Math.max(hi, x);
                }
            }
            if (lo <= hi) c.fill((int) Math.round(lo), y, (int) Math.round(hi), y + 1, color);
        }
    }

    static void circle(DrawContext c, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - (dy + 0.5) * (dy + 0.5)));
            c.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    static void ring(DrawContext c, int cx, int cy, int r, int thick, int color) {
        for (int dy = -r; dy < r; dy++) {
            double outer = Math.sqrt(r * r - (dy + 0.5) * (dy + 0.5));
            double in = Math.abs(dy + 0.5) < r - thick ? Math.sqrt((r - thick) * (r - thick) - (dy + 0.5) * (dy + 0.5)) : 0;
            int o = (int) Math.round(outer), i = (int) Math.round(in);
            if (i == 0) {
                c.fill(cx - o, cy + dy, cx + o, cy + dy + 1, color);
            } else {
                c.fill(cx - o, cy + dy, cx - i, cy + dy + 1, color);
                c.fill(cx + i, cy + dy, cx + o, cy + dy + 1, color);
            }
        }
    }

    static void line(DrawContext c, int x0, int y0, int x1, int y1, int color) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            int x = x0 + (n == 0 ? 0 : (x1 - x0) * i / n), y = y0 + (n == 0 ? 0 : (y1 - y0) * i / n);
            c.fill(x, y, x + 1, y + 1, color);
        }
    }

    static void wheel(DrawContext c, int cx, int cy, int r, int mode, boolean far) {
        if (mode != 0) {
            circle(c, cx, cy, r, tone(0, mode));
            if (mode == 2) ring(c, cx, cy, r + 1, 2, 0xff55ff55);
            return;
        }
        circle(c, cx, cy, r, far ? 0xff101113 : 0xff1c1d20);
        circle(c, cx, cy, r * 55 / 100, far ? 0xff7d8590 : 0xffc3c9d2);
        circle(c, cx, cy, Math.max(2, r * 24 / 100), far ? 0xff3d424b : 0xff5a616d);
    }

    /** Центры мест колёс: сначала дальние, потом ближние. {x, y, радиус, дальнее}. */
    static int[][] wheelSpots(Models.Model model) {
        int[] xs = model.truck() ? new int[] {14, 36, 74} : new int[] {26, 102};
        int r = model.truck() ? 12 : 11, x0 = bodyX(model);
        int[][] spots = new int[xs.length * 2][];
        for (int i = 0; i < xs.length; i++) {
            spots[i] = new int[] {x0 + xs[i] + 7, GROUND - r - 4, r, 1};
            spots[xs.length + i] = new int[] {x0 + xs[i], GROUND - r, r, 0};
        }
        return spots;
    }

    static int bodyX(Models.Model model) { return model.truck() ? TRACTOR_X : CAR_X; }

    /** {ширина, нижняя высота, верхняя высота}. */
    static int[] bodyBox(Models.Model model) { return model.truck() ? new int[] {94, 12, 76} : new int[] {130, 12, 52}; }

    static int[] trailerBox() { return new int[] {118, 0, 84}; }

    static void body(DrawContext c, Models.Model model, int ox, int oy, int mode) {
        int paint = tone(model.paint(), mode);
        if (!model.truck()) {
            poly(c, ox, oy, new int[][] {{2, 12}, {128, 12}, {130, 24}, {122, 32}, {6, 34}, {2, 26}}, paint);
            poly(c, ox, oy, new int[][] {{22, 33}, {36, 52}, {84, 52}, {104, 33}}, paint);
            if (mode == 0) {
                poly(c, ox, oy, new int[][] {{28, 36}, {39, 49}, {60, 49}, {60, 36}}, 0xff8fc4e8);
                poly(c, ox, oy, new int[][] {{64, 36}, {64, 49}, {83, 49}, {98, 36}}, 0xff8fc4e8);
                c.fill(ox + 62, oy - 33, ox + 63, oy - 14, 0xff9aa0a8);
                c.fill(ox + 54, oy - 27, ox + 60, oy - 25, 0xff6b7280);
                c.fill(ox + 123, oy - 27, ox + 129, oy - 23, 0xfffff0a0);
                c.fill(ox + 2, oy - 29, ox + 6, oy - 23, 0xffd02020);
                c.fill(ox, oy - 15, ox + 4, oy - 12, 0xff555b66);
                c.fill(ox + 126, oy - 15, ox + 131, oy - 12, 0xff555b66);
            }
        } else {
            poly(c, ox, oy, new int[][] {{0, 18}, {94, 18}, {94, 28}, {0, 28}}, tone(0xff3a3f48, mode));
            poly(c, ox, oy, new int[][] {{8, 28}, {50, 28}, {50, 32}, {8, 32}}, tone(0xff2a2e35, mode));
            poly(c, ox, oy, new int[][] {{56, 28}, {56, 66}, {64, 74}, {86, 74}, {92, 64}, {92, 28}}, paint);
            if (mode == 0) {
                poly(c, ox, oy, new int[][] {{68, 46}, {68, 68}, {84, 68}, {88, 46}}, 0xff8fc4e8);
                c.fill(ox + 52, oy - 76, ox + 55, oy - 28, 0xffc9ced6);
                c.fill(ox + 92, oy - 42, ox + 95, oy - 20, 0xff555b66);
                c.fill(ox + 89, oy - 40, ox + 93, oy - 35, 0xfffff0a0);
                c.fill(ox + 64, oy - 44, ox + 65, oy - 30, 0xff8a2e1e);
            }
        }
    }

    static void trailer(DrawContext c, Models.Trailer type, int ox, int oy, int mode) {
        int color = tone(type.color(), mode), dark = tone(0xff3a3f48, mode);
        wheel(c, ox + 22, oy - 16, 12, mode, true);
        wheel(c, ox + 46, oy - 16, 12, mode, true);
        poly(c, ox, oy, new int[][] {{0, 20}, {118, 20}, {118, 27}, {0, 27}}, dark);
        poly(c, ox, oy, new int[][] {{100, 2}, {104, 2}, {104, 20}, {100, 20}}, dark);
        switch (type.id()) {
            case "timber" -> {
                for (int x : new int[] {6, 38, 70, 104}) c.fill(ox + x, oy - 62, ox + x + 3, oy - 27, tone(0xff4a3a24, mode));
                for (int row = 0; row < 3; row++) {
                    for (int i = 0; i < (row == 1 ? 8 : 9); i++) {
                        int cx = ox + 10 + i * 12 + (row == 1 ? 6 : 0), cy = oy - 33 - row * 10;
                        circle(c, cx, cy, 6, tone(0xff7a5530, mode));
                        if (mode == 0) circle(c, cx, cy, 3, 0xffa57a45);
                    }
                }
            }
            case "tent" -> {
                poly(c, ox, oy, new int[][] {{0, 27}, {0, 72}, {6, 80}, {112, 80}, {118, 72}, {118, 27}}, color);
                if (mode == 0) for (int x = 20; x < 118; x += 20) c.fill(ox + x, oy - 78, ox + x + 1, oy - 28, 0xff2c4f80);
            }
            case "bulk" -> {
                poly(c, ox, oy, new int[][] {{2, 27}, {0, 64}, {118, 64}, {114, 27}}, color);
                poly(c, ox, oy, new int[][] {{6, 64}, {30, 76}, {60, 80}, {90, 76}, {112, 64}}, tone(0xff8a7a5a, mode));
                c.fill(ox, oy - 67, ox + 118, oy - 63, dark);
            }
            default -> {
                c.fill(ox + 20, oy - 70, ox + 98, oy - 30, color);
                circle(c, ox + 20, oy - 50, 20, color);
                circle(c, ox + 98, oy - 50, 20, color);
                if (mode == 0) {
                    for (int x : new int[] {34, 59, 84}) c.fill(ox + x, oy - 70, ox + x + 2, oy - 30, 0xff8a919c);
                    c.fill(ox + 52, oy - 76, ox + 68, oy - 70, 0xff6b7280);
                }
            }
        }
        wheel(c, ox + 16, oy - 12, 12, mode, false);
        wheel(c, ox + 40, oy - 12, 12, mode, false);
    }

    /** Где в рисунке стоит двигатель (центр). */
    static float[] engineSpot(Models.Model model) {
        return model.truck() ? new float[] {TRACTOR_X + 74, GROUND - 40} : new float[] {CAR_X + 100, GROUND - 26};
    }

    /** Двигатель: блок с головками, трубами и шкивом. mode как у остальных. */
    static void engine(DrawContext c, Models.Model model, int cx, int cy, int mode) {
        int w = model.truck() ? 30 : 24, h = model.truck() ? 20 : 15;
        if (mode != 0) {
            c.fill(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, tone(0, mode));
            return;
        }
        c.fill(cx - w / 2, cy - h / 2 + 4, cx + w / 2, cy + h / 2, 0xff4a505a);
        c.fill(cx - w / 2 + 2, cy - h / 2, cx + w / 2 - 2, cy - h / 2 + 5, 0xff7a828f);
        int n = model.truck() ? 6 : 4;
        for (int i = 0; i < n; i++) {
            int x = cx - w / 2 + 3 + i * (w - 6) / n;
            c.fill(x, cy - h / 2 - 3, x + 3, cy - h / 2, 0xffc9ced6);
        }
        c.fill(cx - w / 2 - 4, cy - 2, cx - w / 2, cy + 3, 0xffd07a2a);
        c.fill(cx + w / 2, cy - 4, cx + w / 2 + 3, cy + 4, 0xffd07a2a);
        circle(c, cx + w / 2 + 4, cy + 1, 4, 0xff20242a);
        circle(c, cx + w / 2 + 4, cy + 1, 2, 0xff9aa2ae);
        c.fill(cx - w / 2 + 2, cy + h / 2 - 3, cx + w / 2 - 2, cy + h / 2, 0xff2c3038);
    }
}
