package cars.fyevul;

import java.util.ArrayList;
import java.util.List;

/**
 * Модель из четырёхугольников с материалами (текстуры повторяются: 1 плитка = 1 блок).
 * Система координат: x влево, y вверх, z вперёд. Цвет 0xRRGGBB или 0xAARRGGBB — он умножается на текстуру.
 */
final class Mesh {
    static final int PAINT = 0, DARK = 1, CHROME = 2, GLASS = 3, TIRE = 5, FABRIC = 6, PLASTIC = 7, CARPET = 8,
        WOOD = 9, CANVAS = 10, GRAVEL = 11, LENS = 12, GRILLE = 13, PLATE = 14, DIAL = 4;
    /** Стекло: снаружи глухое тёмное (материал GLASS), изнутри прозрачное (GLASS_IN, только отрисовка). */
    static final int GLASS_IN = 15, COUNT = 16;
    static final String[] NAMES = {"paint", "dark", "chrome", "glass_out", "dial", "tire", "fabric", "plastic", "carpet",
        "wood", "canvas", "gravel", "lens", "grille", "plate", "glass_in"};

    record Quad(float[] p, float[] uv, float[] n, int mat, int color) {}

    final List<Quad> quads = new ArrayList<>();

    private static double[] sub(double[] a, double[] b) { return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }

    private static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    /** Четырёхугольник; outward — куда он «смотрит» (чтобы нормаль была наружу), можно null. */
    void quad(int mat, int color, double[] a, double[] b, double[] c, double[] d, double[] outward) {
        double[] n = cross(sub(c, a), sub(d, b));
        double length = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        if (length < 1e-9) return;
        for (int i = 0; i < 3; i++) n[i] /= length;
        if (outward != null && n[0] * outward[0] + n[1] * outward[1] + n[2] * outward[2] < 0) {
            for (int i = 0; i < 3; i++) n[i] = -n[i];
        }
        double[][] pts = {a, b, c, d};
        int axis = Math.abs(n[0]) >= Math.abs(n[1]) && Math.abs(n[0]) >= Math.abs(n[2]) ? 0 : Math.abs(n[1]) >= Math.abs(n[2]) ? 1 : 2;
        float[] p = new float[12], uv = new float[8];
        for (int i = 0; i < 4; i++) {
            p[i * 3] = (float) pts[i][0];
            p[i * 3 + 1] = (float) pts[i][1];
            p[i * 3 + 2] = (float) pts[i][2];
            double u = axis == 0 ? pts[i][2] : pts[i][0], v = axis == 0 ? -pts[i][1] : axis == 1 ? pts[i][2] : -pts[i][1];
            uv[i * 2] = (float) u;
            uv[i * 2 + 1] = (float) v;
        }
        quads.add(new Quad(p, uv, new float[] {(float) n[0], (float) n[1], (float) n[2]}, mat, color));
    }

    /** Любой шестигранник по 8 углам (порядок как у коробки: бит 1 — x, бит 2 — y, бит 4 — z). */
    void hex(int mat, int color, double[][] c) {
        double[] centre = new double[3];
        for (double[] p : c) for (int k = 0; k < 3; k++) centre[k] += p[k] / 8;
        int[][] faces = {{2, 6, 7, 3}, {0, 1, 5, 4}, {1, 3, 7, 5}, {0, 4, 6, 2}, {4, 5, 7, 6}, {0, 2, 3, 1}};
        for (int[] f : faces) {
            double[] mid = new double[3];
            for (int i : f) for (int k = 0; k < 3; k++) mid[k] += c[i][k] / 4;
            quad(mat, color, c[f[0]], c[f[1]], c[f[2]], c[f[3]], sub(mid, centre));
        }
    }

    void box(double x0, double y0, double z0, double x1, double y1, double z1, int mat, int color) {
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) {
            p[i] = new double[] {(i & 1) == 0 ? Math.min(x0, x1) : Math.max(x0, x1),
                (i & 2) == 0 ? Math.min(y0, y1) : Math.max(y0, y1), (i & 4) == 0 ? Math.min(z0, z1) : Math.max(z0, z1)};
        }
        hex(mat, color, p);
    }

    /** Труба или конус между двумя точками (без крышек). */
    void tube(double x0, double y0, double z0, double x1, double y1, double z1, double r0, double r1,
              int sides, int mat, int color) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-6) return;
        dx /= length;
        dy /= length;
        dz /= length;
        double[] up = Math.abs(dy) < 0.99 ? new double[] {0, 1, 0} : new double[] {1, 0, 0};
        double[] a = {dy * up[2] - dz * up[1], dz * up[0] - dx * up[2], dx * up[1] - dy * up[0]};
        double n = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        for (int i = 0; i < 3; i++) a[i] /= n;
        double[] b = {dy * a[2] - dz * a[1], dz * a[0] - dx * a[2], dx * a[1] - dy * a[0]};
        double[] from = {x0, y0, z0}, to = {x1, y1, z1};
        for (int i = 0; i < sides; i++) {
            double s = 2 * Math.PI * i / sides, t = 2 * Math.PI * (i + 1) / sides, m = (s + t) / 2;
            double[][] q = new double[4][3];
            double[] out = new double[3];
            for (int k = 0; k < 3; k++) {
                double first = a[k] * Math.cos(s) + b[k] * Math.sin(s), second = a[k] * Math.cos(t) + b[k] * Math.sin(t);
                q[0][k] = from[k] + first * r0;
                q[1][k] = from[k] + second * r0;
                q[2][k] = to[k] + second * r1;
                q[3][k] = to[k] + first * r1;
                out[k] = a[k] * Math.cos(m) + b[k] * Math.sin(m);
            }
            quad(mat, color, q[0], q[1], q[2], q[3], out);
        }
    }

    /** Круглая крышка: диск радиуса r, смотрящий вдоль оси axis (0 x, 1 y, 2 z) в сторону dir (+1 или −1). */
    void disc(double cx, double cy, double cz, double r, int axis, int dir, int sides, int mat, int color) {
        double[] c = {cx, cy, cz};
        double[] out = new double[3];
        out[axis] = dir;
        for (int i = 0; i < sides; i++) {
            double s = 2 * Math.PI * i / sides, t = 2 * Math.PI * (i + 1) / sides;
            double[] p = c.clone(), q = c.clone();
            int u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2;
            p[u] += Math.cos(s) * r;
            p[v] += Math.sin(s) * r;
            q[u] += Math.cos(t) * r;
            q[v] += Math.sin(t) * r;
            quad(mat, color, c, p, q, c.clone(), out);
        }
    }

    /** Меняет высоту точек: y → base + y·k (подгонка салона под кузов). */
    Mesh squash(double base, double k) {
        for (Quad q : quads) for (int i = 0; i < 4; i++) q.p()[i * 3 + 1] = (float) (base + q.p()[i * 3 + 1] * k);
        return this;
    }

    /** Растягивает модель по высоте и длине (ширина не меняется); нормали пересчитываются. */
    Mesh scale(double sy, double sz) {
        for (Quad q : quads) {
            for (int i = 0; i < 4; i++) {
                q.p()[i * 3 + 1] *= (float) sy;
                q.p()[i * 3 + 2] *= (float) sz;
            }
            float[] n = q.n();
            n[1] /= (float) sy;
            n[2] /= (float) sz;
            float length = (float) Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
            if (length > 1e-6f) {
                n[0] /= length;
                n[1] /= length;
                n[2] /= length;
            }
        }
        return this;
    }

    /** Сдвигает заднюю часть: z от zOld (самый зад) до zFix переходит в диапазон zNew..zFix; что впереди zFix — не трогает. */
    Mesh warpRear(double zOld, double zNew, double zFix) {
        double k = (zFix - zNew) / (zFix - zOld);
        for (Quad q : quads) {
            for (int i = 0; i < 4; i++) {
                double z = q.p()[i * 3 + 2];
                if (z < zFix) q.p()[i * 3 + 2] = (float) (zFix - (zFix - z) * k);
            }
        }
        return this;
    }

    /** Не даёт точкам салона выйти за наклонную заднюю стенку кабины (выше пояса кузова, сзади). */
    Mesh clampRear(Frust f, double margin) {
        for (Quad q : quads) {
            for (int i = 0; i < 4; i++) {
                double y = q.p()[i * 3 + 1], z = q.p()[i * 3 + 2];
                if (y <= f.y0 + 0.02 || z >= -0.9) continue;
                double fr = Math.min(1, (y - f.y0) / (f.y1 - f.y0));
                double wall = f.zb0 + (f.zt0 - f.zb0) * fr + margin;
                if (z < wall) q.p()[i * 3 + 2] = (float) wall;
            }
        }
        return this;
    }

    Mesh add(Mesh other) {
        quads.addAll(other.quads);
        return this;
    }

    /**
     * Усечённая призма (кабина): снизу прямоугольник на высоте y0 (полуширина hw0, z от zb0 до zb1),
     * сверху на высоте y1 (hw1, zt0..zt1). Нужна для наклонных стёкол и крыши.
     */
    static final class Frust {
        final double y0, y1, hw0, hw1, zb0, zb1, zt0, zt1;

        Frust(double y0, double y1, double hw0, double hw1, double zb0, double zb1, double zt0, double zt1) {
            this.y0 = y0;
            this.y1 = y1;
            this.hw0 = hw0;
            this.hw1 = hw1;
            this.zb0 = zb0;
            this.zb1 = zb1;
            this.zt0 = zt0;
            this.zt1 = zt1;
        }

        double[][] corners() {
            double[][] c = new double[8][];
            for (int i = 0; i < 8; i++) {
                boolean top = (i & 2) != 0;
                double hw = top ? hw1 : hw0;
                c[i] = new double[] {(i & 1) != 0 ? hw : -hw, top ? y1 : y0,
                    (i & 4) != 0 ? (top ? zt1 : zb1) : (top ? zt0 : zb0)};
            }
            return c;
        }

        /** Точка на боковой стенке: zf 0 сзади … 1 спереди, yf 0 внизу … 1 вверху; sign +1 левая, −1 правая; off — наружу. */
        double[] side(int sign, double zf, double yf, double off) {
            double zb = zb0 + (zb1 - zb0) * zf, zt = zt0 + (zt1 - zt0) * zf;
            return new double[] {sign * (hw0 + (hw1 - hw0) * yf + off), y0 + (y1 - y0) * yf, zb + (zt - zb) * yf};
        }

        /** Точка на передней (dir +1) или задней (dir −1) стенке: xf −1 … 1. */
        double[] end(int dir, double xf, double yf, double off) {
            double zb = dir > 0 ? zb1 : zb0, zt = dir > 0 ? zt1 : zt0;
            double hw = hw0 + (hw1 - hw0) * yf;
            return new double[] {xf * hw, y0 + (y1 - y0) * yf, zb + (zt - zb) * yf + dir * off};
        }
    }

    /** Окно в боковой стенке призмы. */
    void sideWindow(Frust f, int sign, double z0, double z1, double y0, double y1, int mat, int color) {
        double[] out = {sign, 0, 0};
        quad(mat, color, f.side(sign, z0, y0, 0), f.side(sign, z1, y0, 0), f.side(sign, z1, y1, 0),
            f.side(sign, z0, y1, 0), out);
    }

    /** Окно в передней или задней стенке призмы. */
    void endWindow(Frust f, int dir, double x0, double x1, double y0, double y1, int mat, int color) {
        double[] out = {0, 0.4, dir};
        quad(mat, color, f.end(dir, x0, y0, 0), f.end(dir, x1, y0, 0), f.end(dir, x1, y1, 0),
            f.end(dir, x0, y1, 0), out);
    }

    /** Оболочка кабины: крыша и стенки с проёмами (окна {u0,u1,v0,v1}: по бокам u 0..1, на торцах u −1..1). Стёкла ставятся в проёмы. */
    void cabin(Frust f, int mat, int color, double[][] sides, double[][] front, double[][] back) {
        cabin(f, mat, color, sides, front, back, 0, false);
    }

    /** То же, но сдвинутая внутрь на off (отрицательное) оболочка с нормалями внутрь — обивка салона. */
    void cabin(Frust f, int mat, int color, double[][] sides, double[][] front, double[][] back, double off,
               boolean inward) {
        double[][] c = f.corners();
        double[][] roof = {c[2].clone(), c[3].clone(), c[7].clone(), c[6].clone()};
        for (double[] p : roof) p[1] += off;
        double k = inward ? -1 : 1;
        quad(mat, color, roof[0], roof[1], roof[2], roof[3], new double[] {0, k, 0});
        for (int s : new int[] {-1, 1}) {
            int sign = s;
            panel((u, v) -> f.side(sign, u, v, off), 0, 1, sides, mat, color, new double[] {k * s, 0, 0});
        }
        panel((u, v) -> f.end(1, u, v, off), -1, 1, front, mat, color, new double[] {0, 0.4 * k, k});
        panel((u, v) -> f.end(-1, u, v, off), -1, 1, back, mat, color, new double[] {0, 0.4 * k, -k});
    }

    /** Циферблат: диск, смотрящий вдоль оси z в сторону dir, текстура растянута на весь круг. */
    void dial(double cx, double cy, double cz, double r, int dir, int sides, int color) {
        int from = quads.size();
        disc(cx, cy, cz, r, 2, dir, sides, DIAL, color);
        for (int i = from; i < quads.size(); i++) {
            Quad q = quads.get(i);
            for (int k = 0; k < 4; k++) {
                q.uv()[k * 2] = (float) (0.5 + (q.p()[k * 3] - cx) / (2 * r) * (dir < 0 ? -1 : 1));
                q.uv()[k * 2 + 1] = (float) (0.5 - (q.p()[k * 3 + 1] - cy) / (2 * r));
            }
        }
    }

    private void panel(java.util.function.BiFunction<Double, Double, double[]> map, double lo, double hi,
                       double[][] windows, int mat, int color, double[] outward) {
        java.util.TreeSet<Double> cuts = new java.util.TreeSet<>();
        cuts.add(0.0);
        cuts.add(1.0);
        for (double[] w : windows) {
            cuts.add(w[2]);
            cuts.add(w[3]);
        }
        Double[] vs = cuts.toArray(new Double[0]);
        for (int i = 0; i + 1 < vs.length; i++) {
            double va = vs[i], vb = vs[i + 1], mid = (va + vb) / 2;
            List<double[]> row = new ArrayList<>();
            for (double[] w : windows) if (w[2] <= mid && w[3] >= mid) row.add(w);
            row.sort((a, b) -> Double.compare(a[0], b[0]));
            double cursor = lo;
            for (double[] w : row) {
                if (w[0] > cursor) strip(map, cursor, w[0], va, vb, mat, color, outward);
                cursor = Math.max(cursor, w[1]);
            }
            if (cursor < hi) strip(map, cursor, hi, va, vb, mat, color, outward);
        }
    }

    private void strip(java.util.function.BiFunction<Double, Double, double[]> map, double u0, double u1, double v0,
                       double v1, int mat, int color, double[] outward) {
        quad(mat, color, map.apply(u0, v0), map.apply(u1, v0), map.apply(u1, v1), map.apply(u0, v1), outward);
    }
}
