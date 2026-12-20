package rail.fyevul;

import net.minecraft.client.gui.DrawContext;

/** Рисунки деталей сбоку для мини-игры сборки поезда. Поезд смотрит вправо. */
final class TrainArt {
    private TrainArt() {}

    static final int GROUND = 170, X0 = 92;

    /** mode: 0 обычный, 1 контур места, 2 подсвеченное место. */
    static int tone(int color, int mode) {
        if (mode == 1) return 0x40a8b4c0;
        if (mode == 2) {
            int alpha = 0x50 + (int) ((Math.sin(System.currentTimeMillis() / 180.0) + 1) * 0x24);
            return (alpha << 24) | 0x3cff50;
        }
        return color;
    }

    static void circle(DrawContext c, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - (dy + 0.5) * (dy + 0.5)));
            c.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    static void line(DrawContext c, int x0, int y0, int x1, int y1, int color) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            int x = x0 + (n == 0 ? 0 : (x1 - x0) * i / n), y = y0 + (n == 0 ? 0 : (y1 - y0) * i / n);
            c.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static int shade(int color, float k) {
        int r = Math.min(255, (int) (((color >> 16) & 255) * k)), g = Math.min(255, (int) (((color >> 8) & 255) * k)),
            b = Math.min(255, (int) ((color & 255) * k));
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    /** {длина, высота} кузова. */
    static int[] size(TrainModels.Model m) {
        return switch (m.cls()) {
            case LOCO -> new int[] {m.power() == TrainModels.Power.STEAM || m.power() == TrainModels.Power.COAL ? 180 : 200, 44};
            case COACH -> new int[] {210, 40};
            case FREIGHT -> switch (m.id()) {
                case "flat" -> new int[] {190, 12};
                case "gondola" -> new int[] {190, 24};
                case "tanker" -> new int[] {190, 38};
                case "hopper" -> new int[] {190, 40};
                default -> new int[] {190, 36};
            };
        };
    }

    static int bodyBottom() { return GROUND - 16; }

    /** Центры тележек: {x, y}. */
    static int[][] bogieSpots(TrainModels.Model m) {
        int w = size(m)[0], n = m.bogies();
        double[] at = n == 3 ? new double[] {0.14, 0.5, 0.86} : new double[] {0.18, 0.82};
        int[][] out = new int[n][];
        for (int i = 0; i < n; i++) out[i] = new int[] {X0 + (int) (w * at[i]), GROUND - 8};
        return out;
    }

    static float[] bodySpot(TrainModels.Model m) {
        int[] s = size(m);
        return new float[] {X0 + s[0] / 2f, bodyBottom() - s[1] / 2f};
    }

    static float[] powerSpot(TrainModels.Model m) {
        int[] s = size(m);
        return new float[] {X0 + s[0] * 0.55f, bodyBottom() - Math.min(s[1], 44) / 2f};
    }

    static void bogie(DrawContext c, int cx, int cy, int mode) {
        if (mode != 0) {
            for (int dx : new int[] {-11, 11}) circle(c, cx + dx, cy, 8, tone(0, mode));
            c.fill(cx - 20, cy - 4, cx + 20, cy + 1, tone(0, mode));
            return;
        }
        c.fill(cx - 20, cy - 5, cx + 20, cy, 0xff3a3f48);
        c.fill(cx - 20, cy - 5, cx + 20, cy - 4, 0xff6a717d);
        for (int dx : new int[] {-11, 11}) {
            circle(c, cx + dx, cy, 8, 0xff17181b);
            circle(c, cx + dx, cy, 5, 0xffa9b0ba);
            circle(c, cx + dx, cy, 1, 0xff4a505a);
        }
    }

    static void power(DrawContext c, TrainModels.Model m, int cx, int cy, int mode) {
        int x0 = cx - 28, y0 = cy - 10, x1 = cx + 28, y1 = cy + 10;
        if (mode != 0) {
            c.fill(x0, y0, x1, y1, tone(0, mode));
            return;
        }
        switch (m.power()) {
            case STEAM, COAL -> {
                c.fill(x0 + 2, y0 + 3, x1 - 2, y1 - 3, 0xff23262b);
                c.fill(x0 + 2, y0 + 3, x1 - 2, y0 + 5, 0xff5a606b);
                for (int x = x0 + 8; x < x1 - 4; x += 10) c.fill(x, y0 + 3, x + 2, y1 - 3, 0xffb4b9c2);
                c.fill(x1 - 2, y0 + 5, x1 + 1, y1 - 5, 0xffff9a2a);
            }
            case DIESEL -> {
                c.fill(x0, y0 + 2, x1, y1, 0xff5b6068);
                for (int x = x0 + 4; x < x1 - 6; x += 9) {
                    c.fill(x, y0, x + 5, y0 + 4, 0xffb8bec8);
                    c.fill(x, y0 + 4, x + 5, y1 - 2, 0xff3b3f46);
                }
            }
            default -> {
                c.fill(x0, y0 + 2, x1, y1, 0xff9a5a2a);
                c.fill(x0, y0 + 2, x1, y0 + 4, 0xffd8884a);
                for (int x = x0 + 5; x < x1 - 3; x += 10) c.fill(x, y0 + 6, x + 5, y1 - 3, 0xff6a3a18);
                c.fill(cx - 2, y0 - 4, cx + 2, y0 + 2, 0xffe8c030);
            }
        }
    }

    private static void windows(DrawContext c, int x0, int y, int w, int gap, int wh, int to, int color) {
        for (int x = x0; x + w <= to; x += w + gap) c.fill(x, y, x + w, y + wh, color);
    }

    /** Кузов поезда: слева направо от x = X0. */
    static void body(DrawContext c, TrainModels.Model m, int mode) {
        int[] s = size(m);
        int x0 = X0, w = s[0], h = s[1], yb = bodyBottom(), yt = yb - h, x1 = x0 + w, col = m.color();
        if (mode != 0) {
            c.fill(x0, yt, x1, yb, tone(col, mode));
            return;
        }
        c.fill(x0, yb - 3, x1, yb, 0xff2a2d33); // рама
        int glass = 0xffa8d4ec;
        switch (m.cls()) {
            case LOCO -> {
                if (m.power() == TrainModels.Power.STEAM || m.power() == TrainModels.Power.COAL) {
                    int bx = x0 + (int) (w * 0.30);
                    c.fill(x0, yt + 4, bx, yb - 3, shade(col, 1.2f));      // будка
                    c.fill(x0 - 2, yt, bx + 2, yt + 4, shade(col, 0.8f));
                    c.fill(x0 + 8, yt + 12, x0 + 22, yt + 26, glass);
                    c.fill(bx, yt + 14, x1, yb - 3, col);                  // котёл
                    c.fill(bx, yt + 14, x1, yt + 18, shade(col, 1.6f));
                    for (int x = bx + 12; x < x1 - 6; x += 22) c.fill(x, yt + 14, x + 3, yb - 3, 0xff8a8f98);
                    c.fill(x1 - 26, yt - 2, x1 - 16, yt + 14, shade(col, 0.7f)); // труба
                    c.fill(x1 - 29, yt - 6, x1 - 13, yt - 2, shade(col, 0.7f));
                    circle(c, bx + 40, yt + 11, 5, 0xffb08a2a);            // купол
                    c.fill(x1 - 1, yt + 22, x1 + 3, yt + 28, 0xffffe070);  // фара
                    c.fill(x1 - 8, yb - 6, x1, yb - 3, 0xff9aa0aa);        // скотосбрасыватель
                } else {
                    c.fill(x0, yt, x1, yb - 3, col);
                    c.fill(x0, yt + 22, x1, yt + 26, 0xfff2f2f2);          // полоса
                    c.fill(x0 + 6, yt + 6, x0 + 26, yt + 18, glass);       // кабины
                    c.fill(x1 - 26, yt + 6, x1 - 6, yt + 18, glass);
                    boolean electric = m.power() == TrainModels.Power.ELECTRIC;
                    for (int x = x0 + 40; x < x1 - 40; x += 10) {
                        c.fill(x, yt + 6, x + 6, yt + 18, electric ? shade(col, 0.75f) : 0xff2c3036);
                    }
                    if (electric) {
                        line(c, x0 + 70, yt, x0 + 84, yt - 12, 0xff2a2d33);
                        line(c, x0 + 98, yt, x0 + 84, yt - 12, 0xff2a2d33);
                        c.fill(x0 + 76, yt - 14, x0 + 92, yt - 12, 0xff2a2d33);
                    }
                    c.fill(x1 - 2, yt + 28, x1 + 1, yt + 32, 0xffffe070);
                }
            }
            case COACH -> {
                c.fill(x0, yt, x1, yb - 3, col);
                c.fill(x0, yt + h - 14, x1, yt + h - 11, 0xffe8c84a);      // полоса
                boolean lux = m.id().equals("lux"), rest = m.id().equals("rest");
                windows(c, x0 + 14, yt + 8, lux ? 22 : 14, lux ? 8 : 8, lux ? 16 : 12, x1 - 14, glass);
                if (rest) {
                    for (int x = x0 + 14; x < x1 - 30; x += 22) c.fill(x, yt + 5, x + 14, yt + 8, 0xffd8d8d8);
                }
                c.fill(x0 + 3, yt + 6, x0 + 10, yb - 3, shade(col, 0.7f)); // двери
                c.fill(x1 - 10, yt + 6, x1 - 3, yb - 3, shade(col, 0.7f));
                c.fill(x0, yt - 3, x1, yt, shade(col, 0.6f));              // крыша
            }
            case FREIGHT -> {
                switch (m.id()) {
                    case "flat" -> {
                        c.fill(x0, yt, x1, yb - 3, col);
                        for (int x = x0 + 4; x < x1; x += 30) c.fill(x, yt - 12, x + 2, yt, 0xff8a8f98);
                    }
                    case "gondola" -> {
                        c.fill(x0, yt, x1, yb - 3, col);
                        c.fill(x0, yt, x1, yt + 3, shade(col, 1.4f));
                        for (int x = x0 + 10; x < x1; x += 18) c.fill(x, yt + 3, x + 2, yb - 3, shade(col, 0.7f));
                    }
                    case "tanker" -> {
                        c.fill(x0 + 8, yt + 4, x1 - 8, yb - 8, col);
                        circle(c, x0 + 12, (yt + yb - 4) / 2, (yb - 8 - yt - 4) / 2, col);
                        circle(c, x1 - 12, (yt + yb - 4) / 2, (yb - 8 - yt - 4) / 2, col);
                        c.fill(x0 + 12, yt + 6, x1 - 12, yt + 9, shade(col, 1.6f));
                        c.fill(x0 + w / 2 - 6, yt, x0 + w / 2 + 6, yt + 4, 0xff7a808a);
                        c.fill(x0 + 6, yb - 8, x1 - 6, yb - 3, 0xff2a2d33);
                    }
                    case "hopper" -> {
                        c.fill(x0, yt, x1, yb - 14, col);
                        for (int i = 0; i < 3; i++) {
                            int hx = x0 + 14 + i * 58;
                            for (int k = 0; k < 11; k++) c.fill(hx + k, yb - 14 + k, hx + 44 - k, yb - 13 + k, shade(col, 0.8f));
                            c.fill(hx + 8, yt - 3, hx + 36, yt, 0xff8a8f98);
                        }
                    }
                    case "reefer" -> {
                        c.fill(x0, yt, x1, yb - 3, col);
                        c.fill(x0, yt + 14, x1, yt + 16, 0xff6aa0c8);
                        c.fill(x0 + 4, yt + 4, x0 + 28, yb - 8, 0xff9aa2ac);
                        for (int y = yt + 8; y < yb - 10; y += 6) c.fill(x0 + 7, y, x0 + 25, y + 2, 0xff4a505a);
                    }
                    default -> {
                        c.fill(x0, yt, x1, yb - 3, col);
                        c.fill(x0 + 60, yt + 6, x0 + 120, yb - 6, shade(col, 0.7f)); // дверь
                        c.fill(x0 + 90, yt + 6, x0 + 91, yb - 6, shade(col, 1.4f));
                        c.fill(x0, yt - 3, x1, yt, shade(col, 0.6f));
                    }
                }
            }
        }
    }
}
