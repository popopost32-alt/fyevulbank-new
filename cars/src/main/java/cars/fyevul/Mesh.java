package cars.fyevul;

import java.util.ArrayList;
import java.util.List;

/** Модель из четырёхугольников (без классов Minecraft). x — влево, y — вверх, z — вперёд. Цвет 0xRRGGBB или 0xAARRGGBB. */
final class Mesh {
    record Quad(float[] points, int color) {}

    final List<Quad> quads = new ArrayList<>();

    void quad(int color, double[] a, double[] b, double[] c, double[] d) {
        quads.add(new Quad(new float[] {(float) a[0], (float) a[1], (float) a[2], (float) b[0], (float) b[1],
            (float) b[2], (float) c[0], (float) c[1], (float) c[2], (float) d[0], (float) d[1], (float) d[2]}, color));
    }

    void box(double x0, double y0, double z0, double x1, double y1, double z1, int color) {
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) {
            p[i] = new double[] {(i & 1) == 0 ? Math.min(x0, x1) : Math.max(x0, x1),
                (i & 2) == 0 ? Math.min(y0, y1) : Math.max(y0, y1), (i & 4) == 0 ? Math.min(z0, z1) : Math.max(z0, z1)};
        }
        int[][] faces = {{2, 6, 7, 3}, {0, 1, 5, 4}, {1, 3, 7, 5}, {0, 4, 6, 2}, {4, 5, 7, 6}, {0, 2, 3, 1}};
        for (int[] f : faces) quad(color, p[f[0]], p[f[1]], p[f[2]], p[f[3]]);
    }

    /** Труба или конус между двумя точками. */
    void tube(double x0, double y0, double z0, double x1, double y1, double z1, double r0, double r1,
              int sides, int color) {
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
        for (int i = 0; i < sides; i++) {
            double s = 2 * Math.PI * i / sides, t = 2 * Math.PI * (i + 1) / sides;
            double[][] q = new double[4][3];
            double[] from = {x0, y0, z0}, to = {x1, y1, z1};
            for (int k = 0; k < 3; k++) {
                double first = a[k] * Math.cos(s) + b[k] * Math.sin(s), second = a[k] * Math.cos(t) + b[k] * Math.sin(t);
                q[0][k] = from[k] + first * r0;
                q[1][k] = from[k] + second * r0;
                q[2][k] = to[k] + second * r1;
                q[3][k] = to[k] + first * r1;
            }
            quad(color, q[0], q[1], q[2], q[3]);
        }
    }

    /** Круглая крышка: диск радиуса r с центром в точке, лицом вдоль оси axis (0 x, 1 y, 2 z). */
    void disc(double cx, double cy, double cz, double r, int axis, int sides, int color) {
        double[] c = {cx, cy, cz};
        for (int i = 0; i < sides; i++) {
            double s = 2 * Math.PI * i / sides, t = 2 * Math.PI * (i + 1) / sides;
            double[] p = c.clone(), q = c.clone();
            int u = axis == 0 ? 1 : 0, v = axis == 2 ? 1 : 2;
            p[u] += Math.cos(s) * r;
            p[v] += Math.sin(s) * r;
            q[u] += Math.cos(t) * r;
            q[v] += Math.sin(t) * r;
            quad(color, c, p, q, c);
        }
    }

    Mesh add(Mesh other) {
        quads.addAll(other.quads);
        return this;
    }
}
