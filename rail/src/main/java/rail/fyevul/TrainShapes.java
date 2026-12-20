package rail.fyevul;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Объёмные модели поездов: собираются из простых тел (параллелепипеды, призмы, цилиндры, штанги).
 * Начало координат — центр кузова на уровне пути, перед — +z, ось пути — x = 0, рельсы на y = 0.36.
 * Каждая грань хранит «роль» (кузов, полоса, крыша, ходовая…): цвета берутся из окраски в момент рисования.
 */
final class TrainShapes {
    private TrainShapes() {}

    static final int BODY = 0, STRIPE = 1, ROOF = 2, UNDER = 3, GLASS = 4, METAL = 5, WHEEL = 6, LAMP = 7, RED = 8,
        COAL = 9, DARK = 10, BRASS = 11, GREY = 12;
    /** Постоянные цвета ролей (для первых четырёх берутся цвета окраски). */
    static final int[] FIXED = {0, 0, 0, 0, 0x1c2a36, 0x6d737c, 0x24262a, 0xfff2c0, 0xff2a20, 0x151515, 0x2a2c30, 0xb8923a, 0x8c9096};
    static final int PLAIN = 0, RIBS = 1, GRILL = 2, PANEL = 3;
    static final double RAIL = 0.36;

    /** Готовая сетка: четырёхугольники по 4 вершины (x, y, z, u, v), нормаль, роль и плитка. */
    static final class Mesh {
        float[] v = new float[2000];
        float[] n = new float[300];
        byte[] role = new byte[100];
        int q;

        void add(int r, int tile, double[] a, double[] b, double[] c, double[] d, double ox, double oy, double oz) {
            if (q * 20 + 20 > v.length) v = Arrays.copyOf(v, v.length * 2);
            if (q * 3 + 3 > n.length) n = Arrays.copyOf(n, n.length * 2);
            if (q + 1 > role.length) role = Arrays.copyOf(role, role.length * 2);
            double ex = c[0] - a[0], ey = c[1] - a[1], ez = c[2] - a[2];
            double fx = d[0] - b[0], fy = d[1] - b[1], fz = d[2] - b[2];
            double nx = ey * fz - ez * fy, ny = ez * fx - ex * fz, nz = ex * fy - ey * fx;
            double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1e-12) return;
            nx /= len; ny /= len; nz /= len;
            double mx = (a[0] + b[0] + c[0] + d[0]) / 4 - ox, my = (a[1] + b[1] + c[1] + d[1]) / 4 - oy, mz = (a[2] + b[2] + c[2] + d[2]) / 4 - oz;
            if (nx * mx + ny * my + nz * mz < 0) { nx = -nx; ny = -ny; nz = -nz; }
            float u0 = (tile % 4) * 0.25f + 0.002f, v0 = (tile / 4) * 0.25f + 0.002f, u1 = u0 + 0.246f, v1 = v0 + 0.246f;
            double[][] p = {a, b, c, d};
            float[] us = {u0, u1, u1, u0}, vs = {v0, v0, v1, v1};
            for (int i = 0; i < 4; i++) {
                int at = q * 20 + i * 5;
                v[at] = (float) p[i][0];
                v[at + 1] = (float) p[i][1];
                v[at + 2] = (float) p[i][2];
                v[at + 3] = us[i];
                v[at + 4] = vs[i];
            }
            n[q * 3] = (float) nx;
            n[q * 3 + 1] = (float) ny;
            n[q * 3 + 2] = (float) nz;
            role[q++] = (byte) r;
        }
    }

    // ------------------------------------------------------------------ строитель

    static final class B {
        final Mesh m = new Mesh();

        private static double[] p(double x, double y, double z) { return new double[] {x, y, z}; }

        private static double[] mix(double[] a, double[] b, double[] c, double[] d, double s, double t) {
            double[] r = new double[3];
            for (int i = 0; i < 3; i++) {
                double lo = a[i] + (b[i] - a[i]) * s, hi = d[i] + (c[i] - d[i]) * s;
                r[i] = lo + (hi - lo) * t;
            }
            return r;
        }

        /** Четырёхугольник abcd (a→b по u, a→d по v), поделённый на nu×nv клеток. */
        void quad(int role, int tile, double[] a, double[] b, double[] c, double[] d, int nu, int nv, double ox, double oy, double oz) {
            for (int i = 0; i < nu; i++) {
                for (int j = 0; j < nv; j++) {
                    double s0 = (double) i / nu, s1 = (double) (i + 1) / nu, t0 = (double) j / nv, t1 = (double) (j + 1) / nv;
                    m.add(role, tile, mix(a, b, c, d, s0, t0), mix(a, b, c, d, s1, t0), mix(a, b, c, d, s1, t1),
                        mix(a, b, c, d, s0, t1), ox, oy, oz);
                }
            }
        }

        private static int cells(int tile, double du, double dv, int axis) {
            // axis 0 — вдоль u, 1 — вдоль v
            double len = axis == 0 ? du : dv;
            return switch (tile) {
                case RIBS -> axis == 0 ? clamp((int) Math.round(len / 0.5), 1, 60) : 1;
                case GRILL -> axis == 1 ? clamp((int) Math.round(len / 0.5), 1, 16) : 1;
                case PANEL -> clamp((int) Math.round(len / 2.0), 1, 30);
                default -> 1;
            };
        }

        private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

        void box(double x0, double y0, double z0, double x1, double y1, double z1, int role, int tile) {
            double t;
            if (x0 > x1) { t = x0; x0 = x1; x1 = t; }
            if (y0 > y1) { t = y0; y0 = y1; y1 = t; }
            if (z0 > z1) { t = z0; z0 = z1; z1 = t; }
            double ox = (x0 + x1) / 2, oy = (y0 + y1) / 2, oz = (z0 + z1) / 2;
            double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
            for (int s = 0; s < 2; s++) {
                double x = s == 0 ? x0 : x1;
                quad(role, tile, p(x, y0, z0), p(x, y0, z1), p(x, y1, z1), p(x, y1, z0), cells(tile, dz, dy, 0), cells(tile, dz, dy, 1), ox, oy, oz);
                double z = s == 0 ? z0 : z1;
                quad(role, tile, p(x0, y0, z), p(x1, y0, z), p(x1, y1, z), p(x0, y1, z), cells(tile, dx, dy, 0), cells(tile, dx, dy, 1), ox, oy, oz);
                double y = s == 0 ? y0 : y1;
                quad(role, tile, p(x0, y, z0), p(x1, y, z0), p(x1, y, z1), p(x0, y, z1), 1, 1, ox, oy, oz);
            }
        }

        /** Призма вдоль оси z: сечения A (при za) и B (при zb) с одинаковым числом точек {x, y}. */
        void loft(double[][] a, double za, double[][] b, double zb, int[] roles, int tile) {
            int n = a.length;
            double cx = 0, cy = 0;
            for (int i = 0; i < n; i++) { cx += a[i][0] + b[i][0]; cy += a[i][1] + b[i][1]; }
            cx /= 2 * n;
            cy /= 2 * n;
            double cz = (za + zb) / 2;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                quad(roles[i % roles.length], tile, p(a[i][0], a[i][1], za), p(b[i][0], b[i][1], zb), p(b[j][0], b[j][1], zb),
                    p(a[j][0], a[j][1], za), 1, 1, cx, cy, cz);
            }
        }

        /** Торцевая стенка выпуклого сечения; zIn — точка внутри тела (с какой стороны «внутрь»). */
        void cap(double[][] a, double z, double zIn, int role) {
            int n = a.length;
            double cx = 0, cy = 0;
            for (double[] pt : a) { cx += pt[0]; cy += pt[1]; }
            cx /= n;
            cy /= n;
            for (int i = 1; i < n - 1; i += 2) {
                int k = Math.min(i + 2, n - 1);
                m.add(role, PLAIN, p(a[0][0], a[0][1], z), p(a[i][0], a[i][1], z), p(a[i + 1][0], a[i + 1][1], z),
                    p(a[k][0], a[k][1], z), cx, cy, zIn);
            }
        }

        private static double[] ring(int axis, double a, double b, double along, double r, double ang) {
            double u = a + r * Math.cos(ang), w = b + r * Math.sin(ang);
            return switch (axis) {
                case 0 -> p(along, u, w);
                case 1 -> p(u, along, w);
                default -> p(u, w, along);
            };
        }

        /** Цилиндр или усечённый конус вдоль оси (0 — x, 1 — y, 2 — z) с центром (a, b) в двух остальных осях. */
        void cyl(int axis, double a, double b, double lo, double hi, double r0, double r1, int seg, int role, boolean caps) {
            double[] mid = ring(axis, a, b, (lo + hi) / 2, 0, 0);
            for (int k = 0; k < seg; k++) {
                double a0 = Math.PI * 2 * k / seg, a1 = Math.PI * 2 * (k + 1) / seg;
                quad(role, PLAIN, ring(axis, a, b, lo, r0, a0), ring(axis, a, b, hi, r1, a0), ring(axis, a, b, hi, r1, a1),
                    ring(axis, a, b, lo, r0, a1), 1, 1, mid[0], mid[1], mid[2]);
                if (caps) {
                    double[] c0 = ring(axis, a, b, lo, 0, 0), c1 = ring(axis, a, b, hi, 0, 0);
                    m.add(role, PLAIN, c0, ring(axis, a, b, lo, r0, a0), ring(axis, a, b, lo, r0, a1), ring(axis, a, b, lo, r0, a1), mid[0], mid[1], mid[2]);
                    m.add(role, PLAIN, c1, ring(axis, a, b, hi, r1, a0), ring(axis, a, b, hi, r1, a1), ring(axis, a, b, hi, r1, a1), mid[0], mid[1], mid[2]);
                }
            }
        }

        void cyl(int axis, double a, double b, double lo, double hi, double r, int seg, int role) {
            cyl(axis, a, b, lo, hi, r, r, seg, role, true);
        }

        /** Прямоугольный стержень толщиной w между двумя точками. */
        void bar(double x0, double y0, double z0, double x1, double y1, double z1, double w, int role) {
            double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-9) return;
            dx /= len; dy /= len; dz /= len;
            double ux, uy, uz;
            if (Math.abs(dy) < 0.95) { ux = dz; uy = 0; uz = -dx; } else { ux = 1; uy = 0; uz = 0; }
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul; uy /= ul; uz /= ul;
            double vx = dy * uz - dz * uy, vy = dz * ux - dx * uz, vz = dx * uy - dy * ux;
            double h = w / 2;
            double[][] c = new double[8][];
            for (int i = 0; i < 8; i++) {
                double su = (i & 1) == 0 ? -h : h, sv = (i & 2) == 0 ? -h : h;
                boolean far = (i & 4) != 0;
                double bx = far ? x1 : x0, by = far ? y1 : y0, bz = far ? z1 : z0;
                c[i] = p(bx + ux * su + vx * sv, by + uy * su + vy * sv, bz + uz * su + vz * sv);
            }
            double ox = (x0 + x1) / 2, oy = (y0 + y1) / 2, oz = (z0 + z1) / 2;
            int[][] faces = {{0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 3, 2}, {4, 5, 7, 6}};
            for (int[] f : faces) quad(role, PLAIN, c[f[0]], c[f[1]], c[f[2]], c[f[3]], 1, 1, ox, oy, oz);
        }

        /** Колесо: диск на оси x в точке (x, y, z), снаружи ступица. */
        void wheel(double x, double y, double z, double r, int rim, int hub) {
            int seg = r > 0.6 ? 14 : 10;
            double side = Math.signum(x);
            cyl(0, y, z, x - 0.06, x + 0.06, r, seg, rim);
            cyl(0, y, z, x + side * 0.04, x + side * 0.1, r * 0.55, seg, hub);
            cyl(0, y, z, x + side * 0.1, x + side * 0.14, r * 0.2, 6, METAL);
        }

        /** Тележка: оси с колёсами, боковые рамы, поперечная балка. */
        void truck(double zc, int axles, double spacing, double r, int hub) {
            double wy = RAIL + r;
            double span = (axles - 1) * spacing / 2;
            for (int i = 0; i < axles; i++) {
                double z = zc + (i - (axles - 1) / 2.0) * spacing;
                wheel(0.72, wy, z, r, WHEEL, hub);
                wheel(-0.72, wy, z, r, WHEEL, hub);
                cyl(0, wy, z, -0.8, 0.8, 0.07, 6, METAL);
            }
            box(0.82, wy - 0.1, zc - span - 0.4, 0.97, wy + 0.22, zc + span + 0.4, UNDER, PLAIN);
            box(-0.97, wy - 0.1, zc - span - 0.4, -0.82, wy + 0.22, zc + span + 0.4, UNDER, PLAIN);
            box(-0.9, wy + 0.2, zc - 0.3, 0.9, wy + 0.5, zc + 0.3, UNDER, PLAIN);
        }

        /** Буфера и сцепка на торце z. dir = +1 вперёд, -1 назад. */
        void buffers(double z, int dir, double y) {
            for (int s = -1; s <= 1; s += 2) {
                box(s * 0.9 - 0.14, y, z, s * 0.9 + 0.14, y + 0.28, z + dir * 0.34, METAL, PLAIN);
                box(s * 0.9 - 0.22, y - 0.04, z + dir * 0.34, s * 0.9 + 0.22, y + 0.32, z + dir * 0.4, METAL, PLAIN);
            }
            box(-0.07, y + 0.05, z, 0.07, y + 0.22, z + dir * 0.45, METAL, PLAIN);
        }

        /** Фара или огонь на торце. */
        void lamp(double x, double y, double z, int dir, double size, int role) {
            box(x - size, y - size, z, x + size, y + size, z + dir * 0.1, role, PLAIN);
        }

        /** Токоприёмник (пантограф) на крыше: основание в (0, y, z). */
        void panto(double y, double z) {
            box(-0.55, y, z - 0.6, 0.55, y + 0.1, z + 0.6, UNDER, PLAIN);
            for (int s = -1; s <= 1; s += 2) cyl(1, s * 0.45, z, y, y + 0.22, 0.07, 6, GREY);
            bar(0, y + 0.1, z - 0.5, 0, y + 1.0, z + 0.05, 0.09, METAL);
            bar(0, y + 1.0, z + 0.05, 0, y + 1.75, z - 0.35, 0.09, METAL);
            bar(0, y + 0.1, z + 0.5, 0, y + 1.0, z + 0.1, 0.07, METAL);
            box(-0.85, y + 1.72, z - 0.45, 0.85, y + 1.8, z - 0.25, DARK, PLAIN);
        }
    }

    private static double[][] sect(double w, double top, double y0, double shoulder) {
        return new double[][] {{w, y0}, {w, top - shoulder}, {w - shoulder, top}, {-(w - shoulder), top}, {-w, top - shoulder}, {-w, y0}};
    }

    private static double[][] coachSect() {
        return new double[][] {{1.5, .9}, {1.5, 3.9}, {1.2, 4.3}, {.6, 4.55}, {-.6, 4.55}, {-1.2, 4.3}, {-1.5, 3.9}, {-1.5, .9}};
    }

    // ------------------------------------------------------------------ вагоны

    private static void sides(B b, double x, double y0, double z0, double y1, double z1, int role) {
        b.box(x, y0, z0, x + 0.035, y1, z1, role, PLAIN);
        b.box(-x - 0.035, y0, z0, -x, y1, z1, role, PLAIN);
    }

    private static void coach(B b, TrainModels.Model m) {
        double L = m.length(), h = L / 2, bz = m.pivot() / 2;
        double[][] P = coachSect();
        int[] roles = {TrainShapes.BODY, ROOF, ROOF, ROOF, ROOF, ROOF, TrainShapes.BODY, UNDER};
        b.loft(P, -h, P, h, roles, PLAIN);
        b.cap(P, h, 0, BODY);
        b.cap(P, -h, 0, BODY);
        b.box(-1.1, .55, -h + 2.5, 1.1, .95, h - 2.5, UNDER, PLAIN);
        b.box(-0.5, 0.45, -h + 4, 0.5, .6, h - 4, UNDER, PLAIN);
        for (int s = -1; s <= 1; s += 2) {
            b.box(-1.0, 1.2, s * (h + 0.0), 1.0, 3.8, s * (h + 0.14), DARK, PLAIN);
            b.truck(s * bz, 2, 2.4, 0.45, METAL);
        }
        String id = m.id();
        int n = id.equals("platz") ? 9 : id.equals("lux") ? 8 : id.equals("rest") ? 5 : 9;
        double w = id.equals("platz") ? 0.95 : id.equals("lux") ? 1.45 : id.equals("rest") ? 2.5 : 1.15;
        double span = L - 6.0;
        double y0 = id.equals("lux") ? 2.1 : 2.15, y1 = id.equals("rest") ? 3.5 : 3.4;
        for (int i = 0; i < n; i++) {
            double z = -span / 2 + (i + 0.5) * span / n;
            sides(b, 1.5, y0, z - w / 2, y1, z + w / 2, GLASS);
            if (id.equals("platz") && i % 2 == 1) sides(b, 1.5, y0 + 0.3, z - w / 2, y1 - 0.3, z + w / 2, DARK);
        }
        if (id.equals("rest")) {
            for (int s = -1; s <= 1; s += 2) sides(b, 1.5, 2.3, s * (h - 3.4) - 0.4, 3.2, s * (h - 3.4) + 0.4, GLASS);
        }
        // двери
        for (int s = -1; s <= 1; s += 2) sides(b, 1.5, 1.0, s * (h - 1.0) - 0.45, 3.7, s * (h - 1.0) + 0.45, DARK);
        // полоса
        switch (id) {
            case "coupe" -> sides(b, 1.5, 1.2, -h + 0.1, 1.6, h - 0.1, STRIPE);
            case "platz" -> {
                sides(b, 1.5, 1.2, -h + 0.1, 1.45, h - 0.1, STRIPE);
                sides(b, 1.5, 3.55, -h + 0.1, 3.7, h - 0.1, STRIPE);
            }
            case "lux" -> sides(b, 1.5, 1.1, -h + 0.1, 1.8, h - 0.1, STRIPE);
            default -> sides(b, 1.5, 3.55, -h + 0.1, 3.85, h - 0.1, STRIPE);
        }
        // крышевое оборудование
        for (int i = -1; i <= 1; i++) b.box(-0.55, 4.55, i * 5.0 - 0.9, 0.55, 4.72, i * 5.0 + 0.9, GREY, PLAIN);
        if (id.equals("rest")) b.cyl(1, 0.0, h - 4.5, 4.5, 5.0, 0.25, 8, DARK);
        for (int s = -1; s <= 1; s += 2) b.box(-0.8, 4.52, s * (h - 1.5) - 0.3, 0.8, 4.6, s * (h - 1.5) + 0.3, DARK, PLAIN);
        // ступени и торцевые огни
        b.lamp(-1.1, 1.6, h + 0.14, 1, 0.12, RED);
        b.lamp(1.1, 1.6, h + 0.14, 1, 0.12, RED);
        b.lamp(-1.1, 1.6, -h - 0.14, -1, 0.12, RED);
        b.lamp(1.1, 1.6, -h - 0.14, -1, 0.12, RED);
        b.buffers(h, 1, 1.0);
        b.buffers(-h, -1, 1.0);
    }

    private static void freight(B b, TrainModels.Model m) {
        double L = m.length(), h = L / 2, bz = m.pivot() / 2;
        b.truck(bz, 2, 1.8, 0.45, METAL);
        b.truck(-bz, 2, 1.8, 0.45, METAL);
        b.buffers(h, 1, 1.1);
        b.buffers(-h, -1, 1.1);
        switch (m.id()) {
            case "boxcar" -> {
                b.box(-1.3, .6, -h + .3, 1.3, 1.0, h - .3, UNDER, PLAIN);
                b.box(-1.5, 1.0, -h + .2, 1.5, 3.9, h - .2, BODY, RIBS);
                b.box(-1.36, 3.9, -h + .2, 1.36, 4.2, h - .2, ROOF, PLAIN);
                sides(b, 1.5, 1.3, -1.3, 3.6, 1.3, STRIPE);
                sides(b, 1.5, 1.2, -1.4, 3.7, -1.3, DARK);
                sides(b, 1.5, 1.2, 1.3, 3.7, 1.4, DARK);
                for (int i = -1; i <= 1; i += 2) b.box(-0.3, 4.2, i * 3.5 - 0.5, 0.3, 4.3, i * 3.5 + 0.5, DARK, PLAIN);
            }
            case "flat" -> {
                b.box(-1.3, .6, -h + .3, 1.3, 1.0, h - .3, UNDER, PLAIN);
                b.box(-1.5, 1.0, -h + .1, 1.5, 1.2, h - .1, BODY, PLAIN);
                for (int i = 0; i < 7; i++) {
                    double z = -h + 0.6 + i * (L - 1.2) / 6;
                    sides(b, 1.5, 1.2, z - 0.05, 1.8, z + 0.05, UNDER);
                }
                double cl = (L - 1.2) / 2 - 0.1;
                for (int s = -1; s <= 1; s += 2) {
                    double z = s * (cl / 2 + 0.05);
                    b.box(-1.25, 1.2, z - cl / 2, 1.25, 3.7, z + cl / 2, STRIPE, RIBS);
                    b.box(-1.0, 3.7, z - cl / 2 + 0.2, 1.0, 3.8, z + cl / 2 - 0.2, UNDER, PLAIN);
                }
            }
            case "gondola" -> {
                b.box(-1.3, .6, -h + .3, 1.3, 1.0, h - .3, UNDER, PLAIN);
                b.box(-1.5, 1.0, -h + .1, 1.5, 1.15, h + -.1, UNDER, PLAIN);
                b.box(1.38, 1.15, -h + .1, 1.5, 3.5, h - .1, BODY, RIBS);
                b.box(-1.5, 1.15, -h + .1, -1.38, 3.5, h - .1, BODY, RIBS);
                b.box(-1.5, 1.15, h - .22, 1.5, 3.5, h - .1, BODY, RIBS);
                b.box(-1.5, 1.15, -h + .1, 1.5, 3.5, -h + .22, BODY, RIBS);
                b.box(-1.38, 1.15, -h + .22, 1.38, 2.9, h - .22, COAL, PLAIN);
                sides(b, 1.5, 3.4, -h + 0.1, 3.5, h - 0.1, STRIPE);
            }
            case "tanker" -> {
                b.box(-1.3, .6, -h + .2, 1.3, 1.0, h - .2, UNDER, PLAIN);
                double len = L - 1.6;
                b.cyl(2, 0.0, 2.3, -len / 2, len / 2, 1.3, 1.3, 16, BODY, true);
                b.cyl(2, 0.0, 2.3, -0.5, 0.5, 1.33, 1.33, 16, STRIPE, false);
                for (int s = -1; s <= 1; s += 2) {
                    b.box(-1.0, 1.0, s * (len / 2 - 1.6) - 0.15, 1.0, 1.5, s * (len / 2 - 1.6) + 0.15, UNDER, PLAIN);
                    b.cyl(2, 0.0, 2.3, s * (len / 2 - 0.5) - 0.2, s * (len / 2 - 0.5) + 0.2, 1.36, 1.36, 16, STRIPE, false);
                }
                b.cyl(1, 0.0, 0.0, 3.5, 3.9, 0.45, 10, METAL);
                b.box(-0.35, 3.9, -0.35, 0.35, 4.0, 0.35, DARK, PLAIN);
                b.box(-0.2, 3.55, -len / 2, 0.2, 3.62, len / 2, UNDER, PLAIN);
                b.bar(1.35, 1.1, h - 1.2, 1.35, 3.4, h - 1.2, 0.08, METAL);
            }
            case "hopper" -> {
                b.box(-1.3, .6, -h + .3, 1.3, 1.0, h - .3, UNDER, PLAIN);
                double[][] P = {{1.45, 2.3}, {1.45, 3.7}, {1.0, 4.0}, {-1.0, 4.0}, {-1.45, 3.7}, {-1.45, 2.3}, {-.45, 1.25}, {.45, 1.25}};
                b.loft(P, -h + 0.4, P, h - 0.4, new int[] {BODY, ROOF, ROOF, ROOF, BODY, BODY, UNDER, UNDER}, PLAIN);
                b.cap(P, h - 0.4, 0, BODY);
                b.cap(P, -h + 0.4, 0, BODY);
                sides(b, 1.45, 2.4, -h + 1, 3.6, h - 1, STRIPE);
                for (int i = -1; i <= 1; i++) {
                    b.box(-0.4, 1.0, i * 3.2 - 0.4, 0.4, 1.3, i * 3.2 + 0.4, DARK, PLAIN);
                    b.cyl(1, 0.0, i * 3.2, 4.0, 4.2, 0.35, 8, METAL);
                }
                b.box(-1.2, 1.0, h - 0.3, 1.2, 1.1, h - 0.1, UNDER, PLAIN);
            }
            default -> { // reefer
                b.box(-1.3, .6, -h + .3, 1.3, 1.0, h - .3, UNDER, PLAIN);
                b.box(-1.5, 1.0, -h + .2, 1.5, 3.9, h - .6, BODY, PLAIN);
                b.box(-1.36, 3.9, -h + .2, 1.36, 4.15, h - .6, ROOF, PLAIN);
                b.box(-1.5, 1.0, h - 2.2, 1.5, 3.4, h - .2, STRIPE, GRILL);
                b.box(-1.5, 3.4, h - 2.2, 1.5, 3.9, h - .2, STRIPE, PLAIN);
                b.box(-1.3, 3.9, h - 2.0, 1.3, 4.15, h - .3, GREY, PLAIN);
                sides(b, 1.5, 1.25, -1.3, 3.5, 1.3, ROOF);
                sides(b, 1.5, 1.2, -1.4, 3.6, -1.3, DARK);
                sides(b, 1.5, 1.2, 1.3, 3.6, 1.4, DARK);
            }
        }
    }

    // ------------------------------------------------------------------ тепловозы и электровозы

    /** Описание кузова-ящика. cabs: 1 или 2 кабины; nose/drop — скошенный нос; trucks — положения тележек. */
    private record Box(double hm, double hc, double cabLen, int cabs, double nose, double drop, double w, int pantos,
                       int fans, int axles, double wheel, boolean grills, double[] trucks) {}

    private static void boxLoco(B b, TrainModels.Model m, Box p) {
        double L = m.length(), h = L / 2, w = p.w();
        int[] bodyRoles = {BODY, ROOF, ROOF, ROOF, BODY, UNDER};
        int[] noseRoles = {BODY, BODY, GLASS, BODY, BODY, UNDER};
        double[][] hood = sect(w, p.hm(), .95, .3), cab = sect(w, p.hc(), .95, .3);
        double zFrontCab = h - p.nose();
        double zBackCab = zFrontCab - p.cabLen();
        // передняя кабина
        b.loft(cab, zBackCab, cab, zFrontCab, bodyRoles, PLAIN);
        b.cap(cab, zBackCab, zFrontCab, BODY);
        if (p.nose() > 0) {
            double[][] tip = sect(w - 0.08, p.hc() - p.drop(), .95, .3);
            b.loft(cab, zFrontCab, tip, h, noseRoles, PLAIN);
            b.cap(tip, h, zFrontCab, BODY);
        } else {
            b.cap(cab, zFrontCab, zBackCab, BODY);
        }
        double hoodFrom = -h, hoodTo = zBackCab;
        if (p.cabs() == 2) {
            double rb = -h + p.nose();
            double rf = rb + p.cabLen();
            b.loft(cab, rb, cab, rf, bodyRoles, PLAIN);
            b.cap(cab, rf, rb, BODY);
            if (p.nose() > 0) {
                double[][] tip = sect(w - 0.08, p.hc() - p.drop(), .95, .3);
                b.loft(cab, rb, tip, -h, noseRoles, PLAIN);
                b.cap(tip, -h, rb, BODY);
            } else {
                b.cap(cab, rb, rf, BODY);
            }
            hoodFrom = rf;
        }
        if (hoodTo > hoodFrom) {
            b.loft(hood, hoodFrom, hood, hoodTo, bodyRoles, PLAIN);
            if (p.cabs() == 1) b.cap(hood, hoodFrom, hoodTo, BODY);
        }
        // окна кабин
        double fc = (zBackCab + zFrontCab) / 2, rc = -h + p.nose() + p.cabLen() / 2;
        sides(b, w, p.hc() - 1.45, fc - 0.7, p.hc() - 0.5, fc + 0.7, GLASS);
        if (p.cabs() == 2) sides(b, w, p.hc() - 1.45, rc - 0.7, p.hc() - 0.5, rc + 0.7, GLASS);
        // боковые решётки и вентиляция по капоту
        double gz0 = hoodFrom + 0.9, gz1 = hoodTo - 0.9;
        if (p.grills() && gz1 - gz0 > 2) {
            int n = Math.max(1, (int) ((gz1 - gz0) / 3.0));
            double step = (gz1 - gz0) / n;
            for (int i = 0; i < n; i++) {
                sides(b, w, 1.5, gz0 + i * step + 0.2, Math.min(p.hm() - 0.7, 3.4), gz0 + (i + 1) * step - 0.2, GREY);
            }
        } else if (gz1 - gz0 > 2) {
            // современные электровозы: вентрешётки полосой
            sides(b, w, p.hm() - 1.2, hoodFrom + 0.8, p.hm() - 0.5, hoodTo - 0.8, GREY);
        }
        // полоса по борту
        sides(b, w, 1.3, -h + p.nose() + 0.2, 1.55, h - p.nose() - 0.2, STRIPE);
        // крыша
        for (int i = 0; i < p.fans(); i++) {
            double z = hoodFrom + (hoodTo - hoodFrom) * (i + 1) / (p.fans() + 1);
            b.cyl(1, 0.0, z, p.hm(), p.hm() + 0.16, 0.55, 10, GREY);
        }
        for (int i = 0; i < p.pantos(); i++) {
            double z = p.pantos() == 1 ? (hoodFrom + hoodTo) / 2 : (i == 0 ? 1 : -1) * (hoodTo - hoodFrom) * 0.3 + (hoodFrom + hoodTo) / 2;
            b.panto(p.hm(), z);
        }
        if (p.cabs() == 2 && L > 30) {
            b.box(-1.1, 1.3, -0.3, 1.1, 3.4, 0.3, DARK, PLAIN);
        }
        // ходовая часть
        b.box(-1.2, .6, -h + 1.6, 1.2, .95, h - 1.6, UNDER, PLAIN);
        for (double z : p.trucks()) b.truck(z, p.axles(), p.axles() == 3 ? 1.85 : 2.6, p.wheel(), METAL);
        // огни и буфера
        b.lamp(-0.95, 1.5, h, 1, 0.17, LAMP);
        b.lamp(0.95, 1.5, h, 1, 0.17, LAMP);
        b.lamp(0.0, p.hc() - p.drop() - 0.25, h, 1, 0.14, LAMP);
        b.buffers(h, 1, 1.05);
        b.lamp(-0.95, 1.5, -h, -1, 0.17, RED);
        b.lamp(0.95, 1.5, -h, -1, 0.17, RED);
        b.buffers(-h, -1, 1.05);
    }

    /** Обтекаемый моторвагонный состав (скоростной поезд): носовая часть сужается. */
    private static void bullet(B b, TrainModels.Model m, double height, double nose, double mid, double tipW, double tipH, double slope) {
        double L = m.length(), h = L / 2, bz = m.pivot() / 2;
        double[][] P = coachSect();
        for (double[] pt : P) pt[1] = pt[1] >= 3.9 ? pt[1] - (4.55 - height) : pt[1];
        double[][] M = scaled(P, 0.88, mid), T = scaled(P, tipW, tipH);
        int[] roles = {BODY, ROOF, ROOF, ROOF, ROOF, ROOF, BODY, UNDER};
        int[] glass = {BODY, BODY, GLASS, GLASS, GLASS, BODY, BODY, UNDER};
        double zBody = h - nose;
        b.loft(P, -h, P, zBody, roles, PLAIN);
        b.cap(P, -h, 0, BODY);
        b.loft(P, zBody, M, zBody + nose * 0.55, roles, PLAIN);
        b.loft(M, zBody + nose * 0.55, T, h, glass, PLAIN);
        b.cap(T, h, zBody, BODY);
        double top = height - 0.3;
        for (int i = 0; i < 7; i++) {
            double z = -h + 2.2 + i * ((zBody - 1.0) - (-h + 2.2)) / 6.0;
            sides(b, 1.5, 2.3, z - 0.55, Math.min(3.5, top - 0.5), z + 0.55, GLASS);
        }
        sides(b, 1.5, 1.5, -h + 0.1, 1.85, zBody, STRIPE);
        sides(b, 1.5, 1.0, -h + 0.9, 3.5, -h + 1.8, DARK);
        b.box(-1.1, .55, -h + 2, 1.1, .95, zBody, UNDER, PLAIN);
        b.box(-1.0, 1.2, -h, 1.0, 3.6, -h - 0.14, DARK, PLAIN);
        b.truck(-bz, 2, 2.5, 0.43, METAL);
        b.truck(bz, 2, 2.5, 0.43, METAL);
        double sy = slope;
        b.lamp(-0.9, 1.5 + sy, h - 0.2, 1, 0.14, LAMP);
        b.lamp(0.9, 1.5 + sy, h - 0.2, 1, 0.14, LAMP);
        b.lamp(-1.1, 1.5, -h - 0.14, -1, 0.14, RED);
        b.lamp(1.1, 1.5, -h - 0.14, -1, 0.14, RED);
        b.box(-0.07, 1.05, h - 0.2, 0.07, 1.25, h + 0.25, METAL, PLAIN);
    }

    private static double[][] scaled(double[][] a, double sx, double sy) {
        double[][] out = new double[a.length][];
        for (int i = 0; i < a.length; i++) out[i] = new double[] {a[i][0] * sx, 0.9 + (a[i][1] - 0.9) * sy};
        return out;
    }

    // ------------------------------------------------------------------ паровозы

    /** Параметры паровоза: длина паровозной части, тендера, число движущих осей и их радиус, котёл, признаки. */
    private record Steam(double loco, double tender, int drivers, double rd, double boiler, boolean stream, boolean deflectors,
                         boolean tank, boolean saddle) {}

    private static void steam(B b, TrainModels.Model m, Steam p) {
        double L = m.length(), zf = L / 2, zb = zf - p.loco();
        double by = RAIL + p.rd() * 2 - 0.1 + 0.2;
        by = Math.max(by, 2.3);
        double br = p.boiler();
        double cabZ1 = zb, cabZ2 = zb + 2.7;
        // рама
        b.box(-1.3, 1.0, zb, 1.3, 1.25, zf, UNDER, PLAIN);
        // котёл
        if (p.stream()) {
            double[][] oct = new double[8][];
            for (int i = 0; i < 8; i++) {
                double ang = Math.PI * 2 * i / 8 + Math.PI / 8;
                oct[i] = new double[] {Math.cos(ang) * (br + 0.1), by + Math.sin(ang) * (br + 0.1)};
            }
            double[][] tip = new double[8][];
            for (int i = 0; i < 8; i++) tip[i] = new double[] {oct[i][0] * 0.55, by - 0.55 + (oct[i][1] - by) * 0.45};
            b.loft(oct, cabZ2, oct, zf - 2.8, new int[] {BODY}, PLAIN);
            b.loft(oct, zf - 2.8, tip, zf, new int[] {BODY, BODY, BODY, ROOF, ROOF, BODY, BODY, BODY}, PLAIN);
            b.cap(tip, zf, zf - 2.8, BODY);
            sides(b, 1.25, 1.0, zf - 8.4, 2.0, zf - 3.4, BODY);
        } else {
            b.cyl(2, 0.0, by, cabZ2 - 0.3, zf - 1.2, br, br, 14, BODY, false);
            b.cyl(2, 0.0, by, zf - 1.2, zf, br * 1.03, br * 1.03, 14, DARK, true);
            if (p.saddle()) b.cyl(2, 0.0, by + 0.1, zf - 6.0, zf - 1.4, br + 0.28, br + 0.28, 14, BODY, true);
            b.cyl(2, 0.0, by, zf - 5.5, zf - 5.35, br + 0.06, br + 0.06, 14, BRASS, false);
            b.cyl(2, 0.0, by, zf - 3.5, zf - 3.35, br + 0.06, br + 0.06, 14, BRASS, false);
        }
        // дымовая труба, купол, фара
        double top = by + br + (p.saddle() ? 0.3 : 0.0);
        b.cyl(1, 0.0, zf - 0.8, top - 0.1, top + 0.7, 0.2, 0.34, 10, DARK, true);
        b.cyl(1, 0.0, zf - p.loco() * 0.5, top - 0.1, top + 0.3, 0.32, 10, BRASS);
        b.cyl(1, 0.0, zf - p.loco() * 0.5 + 1.6, top - 0.1, top + 0.22, 0.22, 8, BODY);
        b.lamp(0.0, by + 0.05, zf, 1, 0.25, LAMP);
        b.lamp(0.0, top + 0.05, zf - 1.5, 1, 0.15, LAMP);
        if (p.deflectors()) {
            for (int s = -1; s <= 1; s += 2) b.box(s * 0.62 - 0.03, top - 0.2, zf - 1.9, s * 0.62 + 0.03, top + 1.0, zf - 0.5, BODY, PLAIN);
        }
        // будка машиниста
        b.box(-1.4, 1.25, cabZ1, 1.4, 3.7, cabZ2, BODY, PLAIN);
        b.box(-1.5, 3.7, cabZ1 - 0.2, 1.5, 3.85, cabZ2 + 0.2, ROOF, PLAIN);
        sides(b, 1.4, 2.35, cabZ1 + 0.4, 3.3, cabZ1 + 1.4, GLASS);
        sides(b, 1.4, 2.35, cabZ2 - 1.1, 3.3, cabZ2 - 0.3, GLASS);
        // цилиндры, ползуны
        for (int s = -1; s <= 1; s += 2) {
            b.cyl(2, s * 1.0, 1.3, zf - 2.3, zf - 0.8, 0.28, 8, METAL);
        }
        // ведущие оси
        double sp = 2 * p.rd() + 0.15, mid = zf - p.loco() * 0.55;
        double wy = RAIL + p.rd();
        double first = mid + (p.drivers() - 1) * sp / 2, last = mid - (p.drivers() - 1) * sp / 2;
        for (int i = 0; i < p.drivers(); i++) {
            double z = mid + ((p.drivers() - 1) / 2.0 - i) * sp;
            b.wheel(0.74, wy, z, p.rd(), WHEEL, STRIPE);
            b.wheel(-0.74, wy, z, p.rd(), WHEEL, STRIPE);
            b.cyl(0, wy, z, -0.8, 0.8, 0.09, 6, METAL);
        }
        for (int s = -1; s <= 1; s += 2) {
            b.bar(s * 0.9, wy + p.rd() * 0.35, last, s * 0.9, wy + p.rd() * 0.35, first, 0.1, METAL);
            b.bar(s * 0.9, wy + p.rd() * 0.35, first, s * 0.9, 1.3, zf - 1.3, 0.08, METAL);
        }
        // бегунковая тележка
        b.wheel(0.72, RAIL + 0.4, zf - 1.25, 0.4, WHEEL, METAL);
        b.wheel(-0.72, RAIL + 0.4, zf - 1.25, 0.4, WHEEL, METAL);
        b.cyl(0, RAIL + 0.4, zf - 1.25, -0.8, 0.8, 0.06, 6, METAL);
        if (!p.tank()) {
            b.wheel(0.72, RAIL + 0.45, zb + 0.9, 0.45, WHEEL, METAL);
            b.wheel(-0.72, RAIL + 0.45, zb + 0.9, 0.45, WHEEL, METAL);
            b.cyl(0, RAIL + 0.45, zb + 0.9, -0.8, 0.8, 0.07, 6, METAL);
        }
        // скотоотбойник
        for (int s = -1; s <= 1; s += 2) b.bar(s * 0.85, 1.3, zf, 0, 0.7, zf + 0.9, 0.12, UNDER);
        b.buffers(zf, 1, 1.0);
        if (p.tank()) {
            // бортовые баки и угольный ящик
            double tz0 = cabZ2, tz1 = zf - 2.2;
            for (int s = -1; s <= 1; s += 2) b.box(s * 0.85 - (s > 0 ? 0 : 0.5), by - 0.45, tz0, s * 0.85 + (s > 0 ? 0.55 : 0), by + 0.75, tz1, BODY, PLAIN);
            b.box(-1.2, 3.7, cabZ1, 1.2, 4.05, cabZ1 + 0.9, COAL, PLAIN);
            b.lamp(-0.9, 1.7, zb, -1, 0.15, RED);
            b.lamp(0.9, 1.7, zb, -1, 0.15, RED);
            b.buffers(zb, -1, 1.0);
            return;
        }
        // тендер
        double tz1 = zb - 0.9, tz0 = -zf;
        b.box(-1.0, 1.1, tz1, 1.0, 1.4, zb, UNDER, PLAIN); // сцепная тяга
        b.box(-1.4, 1.2, tz0, 1.4, 2.7, tz1, BODY, PLAIN);
        b.box(-1.3, 2.7, tz0 + 0.2, 1.3, 3.1, tz1 - 0.1, COAL, PLAIN);
        b.box(-1.45, 2.65, tz0, 1.45, 2.78, tz1, ROOF, PLAIN);
        sides(b, 1.4, 1.8, tz0 + 0.2, 2.05, tz1 - 0.2, STRIPE);
        double tl = tz1 - tz0;
        for (int s = -1; s <= 1; s += 2) {
            b.truck(tz0 + tl / 2 + s * tl * 0.27, 2, 1.8, 0.45, METAL);
        }
        b.lamp(-0.9, 1.7, tz0, -1, 0.15, RED);
        b.lamp(0.9, 1.7, tz0, -1, 0.15, RED);
        b.buffers(tz0, -1, 1.0);
    }

    // ------------------------------------------------------------------ каталог

    private static final Map<String, Mesh> CACHE = new HashMap<>();

    static synchronized Mesh mesh(TrainModels.Model m) {
        return CACHE.computeIfAbsent(m.id(), id -> build(m));
    }

    private static Mesh build(TrainModels.Model m) {
        B b = new B();
        switch (m.id()) {
            case "t3" -> steam(b, m, new Steam(9.6, 0, 3, 0.62, 0.8, false, false, true, false));
            case "hunslet" -> steam(b, m, new Steam(8.8, 0, 3, 0.55, 0.72, false, false, true, true));
            case "mallard" -> steam(b, m, new Steam(13.6, 8.0, 3, 0.92, 1.0, true, false, false, false));
            case "br01" -> steam(b, m, new Steam(12.2, 8.4, 3, 1.0, 0.98, false, true, false, false));
            case "d51" -> steam(b, m, new Steam(11.6, 6.4, 4, 0.7, 0.9, false, false, false, false));
            case "qj" -> steam(b, m, new Steam(12.6, 7.8, 5, 0.75, 0.95, false, false, false, false));
            case "p36" -> steam(b, m, new Steam(12.6, 8.8, 4, 0.92, 1.0, false, false, false, false));
            case "v200" -> boxLoco(b, m, new Box(3.7, 4.0, 2.4, 2, 1.6, 0.5, 1.5, 0, 0, 2, 0.5, true, tr(m, 0)));
            case "deltic" -> boxLoco(b, m, new Box(4.0, 4.0, 2.2, 2, 0.9, 0.7, 1.5, 0, 0, 3, 0.5, true, tr(m, 0)));
            case "class66" -> boxLoco(b, m, new Box(4.0, 4.0, 2.4, 2, 0.6, 0.3, 1.5, 0, 2, 3, 0.5, true, tr(m, 0)));
            case "df200" -> boxLoco(b, m, new Box(4.0, 4.0, 2.4, 2, 1.5, 0.8, 1.5, 0, 2, 2, 0.5, true, tr(m, 0)));
            case "wdm3a" -> boxLoco(b, m, new Box(3.5, 4.1, 3.2, 1, 0.6, 0.3, 1.5, 0, 1, 3, 0.5, true, tr(m, 0)));
            case "te116" -> boxLoco(b, m, new Box(3.9, 4.1, 2.4, 2, 0.5, 0.3, 1.5, 0, 3, 3, 0.5, true, tr(m, 1)));
            case "br101" -> boxLoco(b, m, new Box(4.2, 4.2, 2.3, 2, 1.2, 0.7, 1.5, 2, 0, 2, 0.5, false, tr(m, 0)));
            case "re460" -> boxLoco(b, m, new Box(4.2, 4.2, 2.3, 2, 2.4, 1.1, 1.45, 2, 0, 2, 0.5, false, tr(m, 0)));
            case "bb26000" -> boxLoco(b, m, new Box(4.1, 4.1, 2.3, 2, 1.6, 0.9, 1.45, 1, 0, 2, 0.5, false, tr(m, 0)));
            case "ep20" -> boxLoco(b, m, new Box(4.3, 4.3, 2.4, 2, 1.1, 0.8, 1.5, 2, 0, 2, 0.5, false, tr(m, 1)));
            case "e5" -> bullet(b, m, 4.0, 9.0, 0.78, 0.2, 0.22, 0.0);
            case "crh380a" -> bullet(b, m, 4.1, 10.0, 0.8, 0.15, 0.2, 0.0);
            case "hrcs2" -> bullet(b, m, 4.3, 3.4, 0.9, 0.7, 0.62, 0.0);
            default -> {
                if (m.cls() == TrainModels.Cls.COACH) coach(b, m);
                else freight(b, m);
            }
        }
        return b.m;
    }

    /** Тележки локомотива: две крайние или четыре (двухсекционные). */
    private static double[] tr(TrainModels.Model m, int four) {
        double e = m.pivot() / 2;
        if (four == 0) return new double[] {e, -e};
        return new double[] {e, e - 6.4, -(e - 6.4), -e};
    }
}
