package rail.fyevul;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static rail.fyevul.TrainShapes.*;

/** Пассажирские вагоны с настоящим салоном: стены с окнами, двери, купе, койки, столы, кресла. */
final class CoachShapes {
    private CoachShapes() {}

    static final double FLOOR = 1.0, WALL_TOP = 3.9;
    /** Поправка курса лежащего: подбирается по картинке. */
    static final double LIE = 90;

    private static double[] seq(double start, double step, int n) {
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = start + i * step;
        return out;
    }

    static int doorIndex(int side, int end) { return side < 0 ? (end > 0 ? 0 : 1) : (end > 0 ? 2 : 3); }

    static void build(B b, TrainModels.Model m) {
        String id = m.id();
        double h = m.length() / 2, bz = m.pivot() / 2, zd = h - 1.1;
        boolean rest = id.equals("rest");
        double[] zc;
        double ww;
        switch (id) {
            case "platz" -> { zc = seq(-8.8, 2.2, 9); ww = 1.0; }
            case "lux" -> { zc = seq(-8.4, 2.4, 8); ww = 1.6; }
            case "rest" -> { zc = seq(-8.4, 2.6, 5); ww = 1.5; }
            default -> { zc = seq(-8.4, 2.4, 8); ww = 1.2; }
        }
        List<double[]> wins = new ArrayList<>();
        for (double z : zc) wins.add(new double[] {z - ww / 2, z + ww / 2});
        if (rest) {
            wins.add(new double[] {4.6, 5.6});
            wins.add(new double[] {7.4, 8.4});
        }
        for (int side = -1; side <= 1; side += 2) sideWall(b, side, h, wins, zd);
        endWall(b, 1, h, 4);
        endWall(b, -1, h, 5);
        shell(b, h);
        chassis(b, h, bz);
        doors(b, h, zd);
        switch (id) {
            case "platz" -> platz(b, zc);
            case "lux" -> lux(b, zc);
            case "rest" -> restaurant(b, zc);
            default -> coupe(b, zc);
        }
        // освещение салона
        for (double z = -9.0; z <= 9.1; z += 3.0) b.box(0.62, 4.36, z - 0.3, 0.9, 4.42, z + 0.3, LAMP, PLAIN);
        // снаружи: полосы, крыша, огни, буфера
        stripes(b, id, h, zd);
        for (int i = -1; i <= 1; i++) b.box(-0.55, 4.55, i * 5.0 - 0.9, 0.55, 4.72, i * 5.0 + 0.9, GREY, PLAIN);
        if (rest) b.cyl(1, 0.0, h - 4.5, 4.5, 5.0, 0.25, 8, DARK);
        for (int s = -1; s <= 1; s += 2) {
            b.box(-0.8, 4.52, s * (h - 1.5) - 0.3, 0.8, 4.6, s * (h - 1.5) + 0.3, DARK, PLAIN);
            b.lamp(-1.1, 1.6, s * (h + 0.0), s, 0.12, RED);
            b.lamp(1.1, 1.6, s * (h + 0.0), s, 0.12, RED);
        }
        b.buffers(h, 1, 0.75);
        b.buffers(-h, -1, 0.75);
    }

    // ------------------------------------------------------------------ оболочка

    private static void shell(B b, double h) {
        double[][] p = {{1.5, .9}, {1.5, 3.9}, {1.2, 4.3}, {.6, 4.55}, {-.6, 4.55}, {-1.2, 4.3}, {-1.5, 3.9}, {-1.5, .9}};
        b.loft(p, -h, p, h, new int[] {-1, ROOF, ROOF, ROOF, ROOF, ROOF, -1, -1}, PLAIN);
        double[][] q = {{1.38, .9}, {1.38, 3.9}, {1.1, 4.2}, {.55, 4.42}, {-.55, 4.42}, {-1.1, 4.2}, {-1.38, 3.9}, {-1.38, .9}};
        b.loft(q, -h + 0.12, q, h - 0.12, new int[] {-1, LINEN, LINEN, LINEN, LINEN, LINEN, -1, -1}, PLAIN);
        b.solid(-1.4, 4.0, -h, 1.4, 4.6, h, -1);
    }

    private static void chassis(B b, double h, double bz) {
        b.box(-1.5, 0.6, -h, 1.5, FLOOR, h, UNDER, PLAIN);
        b.box(-1.38, FLOOR, -h + 0.12, 1.38, FLOOR + 0.012, h - 0.12, WOOD, PLAIN);
        b.box(0.55, FLOOR + 0.012, -h + 0.2, 1.35, FLOOR + 0.02, h - 0.2, RUG, PLAIN);
        b.solid(-1.5, 0.25, -h, 1.5, FLOOR, h, -1);
        b.box(-1.1, .45, -h + 2.5, 1.1, .6, h - 2.5, UNDER, PLAIN);
        b.box(-0.5, 0.35, -h + 4, 0.5, .45, h - 4, UNDER, PLAIN);
        for (int s = -1; s <= 1; s += 2) b.truck(s * bz, 2, 2.4, 0.45, METAL);
    }

    private static void wall(B b, int side, double za, double zb, double[] op) {
        if (zb - za < 1e-6) return;
        double x0 = side * 1.38, x1 = side * 1.44, x2 = side * 1.5;
        if (op == null) {
            span(b, x0, x1, x2, FLOOR, WALL_TOP, za, zb);
            b.solid(x0, FLOOR, za, x2, 4.0, zb, -1);
            return;
        }
        if (op[2] > FLOOR + 1e-6) span(b, x0, x1, x2, FLOOR, op[2], za, zb);
        span(b, x0, x1, x2, op[3], WALL_TOP, za, zb);
        if (op[4] < 0) {
            b.box(side * 1.445, op[2], za, side * 1.455, op[3], zb, PANE, PLAIN);
            b.solid(x0, FLOOR, za, x2, 4.0, zb, -1);
        } else {
            b.solid(x0, op[3], za, x2, 4.0, zb, -1);
            b.solid(x0, FLOOR, za, x2, op[3], zb, (int) op[4]);
        }
    }

    private static void span(B b, double x0, double x1, double x2, double y0, double y1, double za, double zb) {
        b.box(x1, y0, za, x2, y1, zb, BODY, PLAIN);
        b.box(x0, y0, za, x1, y1, zb, LINEN, PLAIN);
    }

    private static void sideWall(B b, int side, double h, List<double[]> wins, double zd) {
        List<double[]> ops = new ArrayList<>();
        for (double[] w : wins) ops.add(new double[] {w[0], w[1], 2.15, 3.45, -1});
        for (int e = -1; e <= 1; e += 2) ops.add(new double[] {e * zd - 0.45, e * zd + 0.45, FLOOR, 3.3, doorIndex(side, e)});
        ops.sort(Comparator.comparingDouble(o -> o[0]));
        double z = -h;
        for (double[] o : ops) {
            wall(b, side, z, o[0], null);
            wall(b, side, o[0], o[1], o);
            z = o[1];
        }
        wall(b, side, z, h, null);
    }

    private static void endWall(B b, int dir, double h, int idx) {
        double zo = dir * h, zi = dir * (h - 0.06), zl = dir * (h - 0.12);
        for (int s = -1; s <= 1; s += 2) {
            double xa = s * 0.5, xb = s * 1.5;
            b.box(xa, FLOOR, zi, xb, WALL_TOP, zo, BODY, PLAIN);
            b.box(xa, FLOOR, zl, xb, WALL_TOP, zi, LINEN, PLAIN);
            b.solid(xa, FLOOR, zl, xb, 4.0, zo, -1);
        }
        b.box(-0.5, 3.3, zi, 0.5, WALL_TOP, zo, BODY, PLAIN);
        b.box(-0.5, 3.3, zl, 0.5, WALL_TOP, zi, LINEN, PLAIN);
        b.solid(-0.5, 3.3, zl, 0.5, 4.0, zo, -1);
        b.solid(-0.5, FLOOR, zl, 0.5, 3.3, zo, idx);
        double[][] arch = {{1.5, 3.9}, {1.2, 4.3}, {.6, 4.55}, {-.6, 4.55}, {-1.2, 4.3}, {-1.5, 3.9}};
        b.cap(arch, zo, zl, BODY);
        double[][] in = {{1.38, 3.9}, {1.1, 4.2}, {.55, 4.42}, {-.55, 4.42}, {-1.1, 4.2}, {-1.38, 3.9}};
        b.cap(in, zl, zo, LINEN);
    }

    /** Створки дверей, ступени и зоны срабатывания. */
    private static void doors(B b, double h, double zd) {
        for (int side = -1; side <= 1; side += 2) {
            for (int e = -1; e <= 1; e += 2) {
                int i = doorIndex(side, e);
                double z0 = e * zd - 0.45, z1 = e * zd + 0.45;
                B lb = new B();
                lb.box(side * 1.44, FLOOR, z0, side * 1.5, 3.3, z1, BODY, PLAIN);
                lb.box(side * 1.5, 2.1, z0 + 0.2, side * 1.52, 3.0, z1 - 0.2, PANE, PLAIN);
                lb.box(side * 1.5, 1.9, e > 0 ? z0 + 0.05 : z1 - 0.1, side * 1.55, 2.1, e > 0 ? z0 + 0.1 : z1 - 0.05, METAL, PLAIN);
                b.leaves[i] = lb.m;
                b.box(side * 1.5, 0.25, z0, side * 1.95, 0.65, z1, METAL, PLAIN);
                b.solid(side * 1.5, 0.25, z0, side * 1.95, 0.65, z1, -1);
            }
        }
        for (int e = -1; e <= 1; e += 2) {
            B lb = new B();
            lb.box(-0.5, FLOOR, e * (h - 0.06), 0.5, 3.3, e * h, BODY, PLAIN);
            lb.box(-0.4, 2.1, e * h, 0.4, 3.0, e * h + e * 0.02, PANE, PLAIN);
            b.leaves[e > 0 ? 4 : 5] = lb.m;
        }
    }

    /** Окраска полосы по борту с разрывами у дверей. */
    private static void stripes(B b, String id, double h, double zd) {
        double[][] bands = switch (id) {
            case "platz" -> new double[][] {{1.2, 1.45}, {3.55, 3.7}};
            case "lux" -> new double[][] {{1.1, 1.8}};
            case "rest" -> new double[][] {{3.55, 3.85}};
            default -> new double[][] {{1.2, 1.6}};
        };
        double[] cuts = {-h + 0.1, -zd - 0.5, -zd + 0.5, zd - 0.5, zd + 0.5, h - 0.1};
        for (double[] band : bands) {
            for (int side = -1; side <= 1; side += 2) {
                boolean door = band[0] < 3.3;
                if (!door) {
                    b.box(side * 1.5, band[0], cuts[0], side * 1.535, band[1], cuts[5], STRIPE, PLAIN);
                    continue;
                }
                for (int k = 0; k < 6; k += 2) b.box(side * 1.5, band[0], cuts[k], side * 1.535, band[1], cuts[k + 1], STRIPE, PLAIN);
            }
        }
    }

    // ------------------------------------------------------------------ мебель

    private static void fix(B b, int role, double x0, double y0, double z0, double x1, double y1, double z1) {
        b.box(x0, y0, z0, x1, y1, z1, role, PLAIN);
        b.solid(x0, y0, z0, x1, y1, z1, -1);
    }

    private static void table(B b, double x0, double x1, double za, double zb) {
        b.box(x0, 1.7, za, x1, 1.76, zb, WOOD, PLAIN);
        b.box((x0 + x1) / 2 - 0.05, FLOOR, (za + zb) / 2 - 0.05, (x0 + x1) / 2 + 0.05, 1.7, (za + zb) / 2 + 0.05, METAL, PLAIN);
        b.solid(x0, FLOOR, za, x1, 1.76, zb, -1);
    }

    /** Нижняя полка поперёк вагона: сидеть или лежать. face — куда смотрит сидящий (0 или 180). */
    private static void lower(B b, double za, double zb, double x0, double x1, double face) {
        fix(b, WOOD, x0, FLOOR, za, x1, 1.3, zb);
        b.box(x0 + 0.02, 1.3, za + 0.02, x1 - 0.02, 1.45, zb - 0.02, SEAT, PLAIN);
        b.box(x0 + 0.04, 1.45, za + 0.08, x0 + 0.42, 1.55, zb - 0.08, LINEN, PLAIN);
        double zm = (za + zb) / 2;
        b.seats.add(new Interior.Seat(1, -0.45, 1.45, zm, face, LIE, new double[] {x0, FLOOR, za, x1, 1.7, zb}));
    }

    private static void upper(B b, double za, double zb, double x0, double x1) {
        b.box(x0, 2.45, za, x1, 2.5, zb, WOOD, PLAIN);
        b.box(x0 + 0.02, 2.5, za + 0.02, x1 - 0.02, 2.65, zb - 0.02, SEAT, PLAIN);
        b.box(x0 + 0.04, 2.65, za + 0.08, x0 + 0.42, 2.75, zb - 0.08, LINEN, PLAIN);
        b.solid(x0, 2.45, za, x1, 2.75, zb, -1);
        double zm = (za + zb) / 2;
        b.seats.add(new Interior.Seat(2, -0.45, 2.65, zm, 0, LIE, new double[] {x0, 2.4, za, x1, 2.95, zb}));
        for (double zz : new double[] {za + 0.03, zb - 0.03}) {
            b.box(x0, 1.45, zz - 0.03, x0 + 0.06, 2.45, zz + 0.03, WOOD, PLAIN);
        }
    }

    private static void partition(B b, double z, double x0, double x1) {
        b.box(x0, FLOOR, z - 0.04, x1, 3.85, z + 0.04, LINEN, PLAIN);
        b.solid(x0, FLOOR, z - 0.04, x1, 3.85, z + 0.04, -1);
    }

    private static void corridorWall(B b, double z0, double z1, double zc) {
        for (double[] seg : new double[][] {{z0, zc - 0.4}, {zc + 0.4, z1}}) {
            b.box(0.47, FLOOR, seg[0], 0.53, 3.85, seg[1], LINEN, PLAIN);
            b.solid(0.47, FLOOR, seg[0], 0.53, 3.85, seg[1], -1);
        }
        b.box(0.47, 3.2, zc - 0.4, 0.53, 3.85, zc + 0.4, LINEN, PLAIN);
        b.solid(0.47, 3.2, zc - 0.4, 0.53, 3.85, zc + 0.4, -1);
        b.box(0.5, FLOOR, zc - 0.43, 0.56, 3.2, zc - 0.4, WOOD, PLAIN);
        b.box(0.5, FLOOR, zc + 0.4, 0.56, 3.2, zc + 0.43, WOOD, PLAIN);
    }

    private static void coupe(B b, double[] zc) {
        for (double c : zc) {
            double z0 = c - 1.2, z1 = c + 1.2;
            partition(b, z0, -1.38, 0.5);
            corridorWall(b, z0, z1, c);
            lower(b, z0 + 0.06, z0 + 0.86, -1.38, 0.47, 0);
            lower(b, z1 - 0.86, z1 - 0.06, -1.38, 0.47, 180);
            upper(b, z0 + 0.06, z0 + 0.86, -1.38, 0.47);
            upper(b, z1 - 0.86, z1 - 0.06, -1.38, 0.47);
            table(b, -1.38, -0.78, c - 0.3, c + 0.3);
            b.box(-1.0, 1.76, c - 0.1, -0.9, 1.9, c + 0.1, METAL, PLAIN);
        }
        partition(b, zc[zc.length - 1] + 1.2, -1.38, 0.5);
    }

    private static void platz(B b, double[] zc) {
        for (double c : zc) {
            double z0 = c - 1.1, z1 = c + 1.1;
            partition(b, z0, -1.38, 0.0);
            lower(b, z0 + 0.06, z0 + 0.82, -1.38, 0.47, 0);
            lower(b, z1 - 0.82, z1 - 0.06, -1.38, 0.47, 180);
            upper(b, z0 + 0.06, z0 + 0.82, -1.38, 0.47);
            upper(b, z1 - 0.82, z1 - 0.06, -1.38, 0.47);
            table(b, -1.38, -0.78, c - 0.28, c + 0.28);
        }
        partition(b, zc[zc.length - 1] + 1.1, -1.38, 0.0);
    }

    private static void lux(B b, double[] zc) {
        for (double c : zc) {
            double z0 = c - 1.2, z1 = c + 1.2;
            partition(b, z0, -1.38, 0.5);
            corridorWall(b, z0, z1, c);
            b.box(-1.36, FLOOR + 0.012, z0 + 0.06, 0.45, FLOOR + 0.02, z1 - 0.06, RUG, PLAIN);
            lower(b, z0 + 0.06, z0 + 0.96, -1.38, 0.47, 0);
            table(b, -1.38, -0.95, c + 0.1, c + 0.5);
            // кресло у окна
            fix(b, SEAT, -1.3, FLOOR, z1 - 0.7, -0.7, 1.4, z1 - 0.1);
            b.box(-1.34, 1.4, z1 - 0.72, -1.2, 2.0, z1 - 0.08, SEAT, PLAIN);
            b.seats.add(new Interior.Seat(0, -0.95, 1.4, z1 - 0.4, 270, LIE, new double[] {-1.34, FLOOR, z1 - 0.72, -0.66, 2.0, z1 - 0.08}));
        }
        partition(b, zc[zc.length - 1] + 1.2, -1.38, 0.5);
    }

    private static void chair(B b, double x0, double x1, double za, double zb, double face, boolean backAtLowZ) {
        fix(b, SEAT, x0, FLOOR, za, x1, 1.4, zb);
        if (backAtLowZ) b.box(x0, 1.4, za, x1, 1.95, za + 0.1, SEAT, PLAIN);
        else b.box(x0, 1.4, zb - 0.1, x1, 1.95, zb, SEAT, PLAIN);
        b.seats.add(new Interior.Seat(0, (x0 + x1) / 2, 1.4, (za + zb) / 2, face, LIE, new double[] {x0, FLOOR, za, x1, 1.95, zb}));
    }

    private static void restaurant(B b, double[] zc) {
        for (double c : zc) {
            for (int side = -1; side <= 1; side += 2) {
                double x0 = side < 0 ? -1.38 : 0.62, x1 = side < 0 ? -0.62 : 1.38;
                table(b, x0, x1, c - 0.4, c + 0.4);
                b.box((x0 + x1) / 2 - 0.1, 1.76, c - 0.1, (x0 + x1) / 2 + 0.1, 1.95, c + 0.1, BRASS, PLAIN);
                chair(b, x0 + 0.1, x1 - 0.1, c - 1.1, c - 0.55, 0, true);
                chair(b, x0 + 0.1, x1 - 0.1, c + 0.55, c + 1.1, 180, false);
            }
        }
        // кухня за перегородкой
        double kz = 3.4;
        for (double[] seg : new double[][] {{-1.38, -0.5}, {0.5, 1.38}}) {
            b.box(seg[0], FLOOR, kz - 0.04, seg[1], 3.85, kz + 0.04, LINEN, PLAIN);
            b.solid(seg[0], FLOOR, kz - 0.04, seg[1], 3.85, kz + 0.04, -1);
        }
        b.box(-0.5, 3.2, kz - 0.04, 0.5, 3.85, kz + 0.04, LINEN, PLAIN);
        b.solid(-0.5, 3.2, kz - 0.04, 0.5, 3.85, kz + 0.04, -1);
        fix(b, WOOD, -1.38, FLOOR, 4.0, -0.75, 1.85, 9.6);
        b.box(-1.38, 1.85, 4.0, -0.75, 1.9, 9.6, METAL, PLAIN);
        fix(b, METAL, 0.85, FLOOR, 4.6, 1.38, 1.9, 5.8);
        b.box(0.9, 1.9, 4.7, 1.3, 1.95, 5.1, DARK, PLAIN);
        b.box(0.9, 1.9, 5.3, 1.3, 1.95, 5.7, DARK, PLAIN);
        fix(b, METAL, 0.85, FLOOR, 7.0, 1.38, 2.4, 8.2);
        fix(b, WOOD, 0.85, FLOOR, 9.0, 1.38, 1.85, 9.7);
        b.box(0.85, 2.2, 8.4, 1.38, 2.25, 9.6, WOOD, PLAIN);
    }
}
