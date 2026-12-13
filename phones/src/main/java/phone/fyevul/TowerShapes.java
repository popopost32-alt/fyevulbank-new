package phone.fyevul;

import java.util.ArrayList;
import java.util.List;

/**
 * Форма вышек из гладких четырёхугольников. Начало координат — середина основания.
 * Класс не зависит от Minecraft: им рисуются и поставленная вышка, и предмет.
 */
final class TowerShapes {
    static final int RED = 0xc4362c, WHITE = 0xe4e6ea, STEEL = 0x8b94a1, DARK = 0x3b414c,
        CONCRETE = 0x9b9a94, PANEL = 0xd5d9df, LAMP = 0xff3020;

    /** 4 вершины по 3 координаты, цвет и признак свечения. */
    record Quad(float[] points, int color, boolean glow) {}

    private final List<Quad> quads = new ArrayList<>();
    private final float thick;

    private TowerShapes(float thick) { this.thick = thick; }

    static List<Quad> build(int kind, float thick) {
        TowerShapes shapes = new TowerShapes(thick);
        switch (kind) {
            case 0 -> shapes.antenna();
            case 1 -> shapes.city();
            default -> shapes.road();
        }
        return shapes.quads;
    }

    private void antenna() {
        tube(0, 0.15, 0, 0, 3.0, 0, 0.11, 0.085, 10, STEEL);
        tube(0, 3.0, 0, 0, 4.7, 0, 0.085, 0.07, 10, WHITE);
        sectors(4.0, 0.34, 1.15, 0.2, 90);
        dish(2.5, 0, 0.1, 0.3);
        tube(0, 4.7, 0, 0, 5.3, 0, 0.025, 0.012, 6, DARK);
        lamp(4.75);
    }

    private void city() {
        // гладкая мачта-монопод из секций с фланцами
        for (int i = 0; i < 4; i++) {
            double y0 = i * 4.75, y1 = y0 + 4.75;
            int color = i < 3 ? STEEL : RED;
            tube(0, y0, 0, 0, y1, 0, 0.42 - y0 * 0.0125, 0.42 - y1 * 0.0125, 16, color);
            tube(0, y1 - 0.08, 0, 0, y1 + 0.08, 0, 0.5 - y1 * 0.0125, 0.5 - y1 * 0.0125, 16, DARK);
        }
        ladder(0.3, 0.2, 13.8, 0.52);
        platform(14.0, 1.05);
        sectors(14.9, 1.15, 2.0, 0.34, 90);
        platform(17.6, 0.8);
        sectors(18.4, 0.9, 1.6, 0.28, 30);
        dish(10.5, 40, 0.34, 0.45);
        dish(12.2, 210, 0.32, 0.36);
        tube(0, 19.0, 0, 0, 20.8, 0, 0.04, 0.015, 6, DARK);
        lamp(19.1);
    }

    private void road() {
        double top = 27, section = 3;
        for (int i = 0; i < 9; i++) {
            double y0 = i * section, y1 = y0 + section, w0 = width(y0), w1 = width(y1);
            int color = i % 2 == 0 ? RED : WHITE;
            double[][] side = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (int k = 0; k < 4; k++) {
                double[] a = side[k], b = side[(k + 1) % 4];
                tube(a[0] * w0, y0, a[1] * w0, a[0] * w1, y1, a[1] * w1, 0.12, 0.11, 8, color); // опора
                tube(a[0] * w1, y1, a[1] * w1, b[0] * w1, y1, b[1] * w1, 0.045, 0.045, 5, color);
                tube(a[0] * w0, y0, a[1] * w0, b[0] * w1, y1, b[1] * w1, 0.035, 0.035, 5, color); // раскосы
                tube(b[0] * w0, y0, b[1] * w0, a[0] * w1, y1, a[1] * w1, 0.035, 0.035, 5, color);
                if (i == 0) box(a[0] * w0, 0.15, a[1] * w0, 1, 0, 0.28, 0.15, 0.28, CONCRETE);
            }
        }
        ladder(0, 0.1, top, 0.0);
        platform(24.0, 1.15);
        sectors(25.2, 1.2, 2.1, 0.34, 90);
        dish(17.5, 90, width(17.5) + 0.15, 0.55);
        dish(20.5, 270, width(20.5) + 0.15, 0.45);
        tube(0, top, 0, 0, 30.0, 0, 0.13, 0.08, 10, STEEL);
        sectors(28.6, 0.42, 1.2, 0.2, 30);
        tube(0, 30.0, 0, 0, 31.2, 0, 0.03, 0.012, 6, DARK);
        lamp(30.05);
    }

    private static double width(double y) { return 2.2 - 1.65 * y / 27; }

    /** Три секторные антенны под 120 градусов с кронштейнами. */
    private void sectors(double y, double radius, double height, double wide, double start) {
        for (int i = 0; i < 3; i++) {
            double a = Math.toRadians(start + 120 * i), dx = Math.cos(a), dz = Math.sin(a);
            for (double dy : new double[] {-height * 0.3, height * 0.3}) {
                tube(0, y + dy, 0, dx * radius, y + dy, dz * radius, 0.035, 0.035, 5, DARK);
            }
            double px = dx * (radius + 0.09), pz = dz * (radius + 0.09);
            box(px, y, pz, dx, dz, wide / 2, height / 2, 0.07, PANEL);
            box(dx * (radius - 0.02), y - height * 0.15, dz * (radius - 0.02), dx, dz,
                wide * 0.3, height * 0.18, 0.05, DARK);
        }
    }

    /** Круглая радиорелейная «тарелка». */
    private void dish(double y, double degrees, double distance, double radius) {
        double a = Math.toRadians(degrees), dx = Math.cos(a), dz = Math.sin(a);
        tube(0, y, 0, dx * distance, y, dz * distance, 0.04, 0.04, 5, DARK);
        double far = distance + radius * 0.45;
        tube(dx * distance, y, dz * distance, dx * far, y, dz * far, radius * 0.45, radius, 18, WHITE);
        tube(dx * far, y, dz * far, dx * (far + 0.06), y, dz * (far + 0.06), radius, radius * 0.9, 18, PANEL);
        cap(dx * (far + 0.06), y, dz * (far + 0.06), dx, 0, dz, radius * 0.9, 18, PANEL);
    }

    private void platform(double y, double radius) {
        int n = 12;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n;
            double x0 = Math.cos(a) * radius, z0 = Math.sin(a) * radius;
            double x1 = Math.cos(b) * radius, z1 = Math.sin(b) * radius;
            tube(x0, y, z0, x1, y, z1, 0.05, 0.05, 5, DARK);
            tube(x0, y + 0.55, z0, x1, y + 0.55, z1, 0.022, 0.022, 4, STEEL);
            tube(x0, y, z0, x0, y + 0.55, z0, 0.022, 0.022, 4, STEEL);
            tube(0, y, 0, x0, y, z0, 0.03, 0.03, 4, DARK);
        }
    }

    private void ladder(double z, double from, double to, double offset) {
        double depth = z + offset;
        for (double x : new double[] {-0.14, 0.14}) tube(x, from, depth, x, to, depth, 0.022, 0.022, 4, DARK);
        for (double y = from + 0.3; y < to; y += 0.4) {
            tube(-0.14, y, depth, 0.14, y, depth, 0.016, 0.016, 4, DARK);
        }
    }

    private void lamp(double y) {
        add(new double[] {0, y, 0}, new double[] {0, y + 0.22, 0}, 0.09, 0.07, 8, LAMP, true);
        cap(0, y + 0.22, 0, 0, 1, 0, 0.07, 8, LAMP);
    }

    private void tube(double x0, double y0, double z0, double x1, double y1, double z1,
                      double r0, double r1, int sides, int color) {
        add(new double[] {x0, y0, z0}, new double[] {x1, y1, z1}, r0, r1, sides, color, false);
    }

    /** Два перпендикуляра к направлению. */
    private static double[][] basis(double dx, double dy, double dz) {
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= length;
        dy /= length;
        dz /= length;
        double[] up = Math.abs(dy) < 0.99 ? new double[] {0, 1, 0} : new double[] {1, 0, 0};
        double[] u = {dy * up[2] - dz * up[1], dz * up[0] - dx * up[2], dx * up[1] - dy * up[0]};
        double n = Math.sqrt(u[0] * u[0] + u[1] * u[1] + u[2] * u[2]);
        u[0] /= n;
        u[1] /= n;
        u[2] /= n;
        double[] v = {dy * u[2] - dz * u[1], dz * u[0] - dx * u[2], dx * u[1] - dy * u[0]};
        return new double[][] {u, v};
    }

    private static double[] around(double[] center, double[][] basis, double radius, int i, int sides) {
        double a = 2 * Math.PI * i / sides, c = Math.cos(a) * radius, s = Math.sin(a) * radius;
        return new double[] {center[0] + basis[0][0] * c + basis[1][0] * s,
            center[1] + basis[0][1] * c + basis[1][1] * s, center[2] + basis[0][2] * c + basis[1][2] * s};
    }

    private void add(double[] a, double[] b, double r0, double r1, int sides, int color, boolean glow) {
        double[][] basis = basis(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
        for (int i = 0; i < sides; i++) {
            quad(color, glow, around(a, basis, r0 * thick, i, sides), around(a, basis, r0 * thick, i + 1, sides),
                around(b, basis, r1 * thick, i + 1, sides), around(b, basis, r1 * thick, i, sides));
        }
    }

    private void cap(double x, double y, double z, double dx, double dy, double dz,
                     double radius, int sides, int color) {
        double[] center = {x, y, z};
        double[][] basis = basis(dx, dy, dz);
        for (int i = 0; i < sides; i += 2) {
            quad(color, color == LAMP, center, around(center, basis, radius, i, sides),
                around(center, basis, radius, i + 1, sides), around(center, basis, radius, i + 2, sides));
        }
    }

    /** Брусок, повёрнутый лицом в сторону (dx, dz). */
    private void box(double cx, double cy, double cz, double dx, double dz,
                     double halfWide, double halfHigh, double halfDeep, int color) {
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) {
            double w = (i & 1) == 0 ? -halfWide : halfWide, h = (i & 2) == 0 ? -halfHigh : halfHigh,
                d = (i & 4) == 0 ? -halfDeep : halfDeep;
            p[i] = new double[] {cx - dz * w + dx * d, cy + h, cz + dx * w + dz * d};
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}, {2, 3, 7, 6}, {0, 4, 5, 1}};
        for (int[] f : faces) quad(color, false, p[f[0]], p[f[1]], p[f[2]], p[f[3]]);
    }

    private void quad(int color, boolean glow, double[]... corners) {
        float[] points = new float[12];
        for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) points[i * 3 + k] = (float) corners[i][k];
        quads.add(new Quad(points, color, glow));
    }
}
