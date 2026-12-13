package oil.fyevul;

import java.util.ArrayList;
import java.util.List;

/**
 * Формы из четырёхугольников: качалка, резервуар и макет завода.
 * x — вбок, y — вверх, z — от игрока; начало — низ основного блока. Без классов Minecraft.
 */
final class Shapes {
    static final int STEEL = 0x8b94a1, DARK = 0x33383f, YELLOW = 0xe0b020, RED = 0xc4362c, WHITE = 0xe4e6ea,
        GREEN = 0x2f6b4a, CONCRETE = 0x9b9a94, SILVER = 0xc3c9d1, BRICK = 0x9a5a48, GLASS = 0x7fb4d8, ROAD = 0x2a2a2e;

    record Quad(float[] points, int color) {}

    final List<Quad> quads = new ArrayList<>();

    private void quad(int color, double[] a, double[] b, double[] c, double[] d) {
        quads.add(new Quad(new float[] {(float) a[0], (float) a[1], (float) a[2], (float) b[0], (float) b[1],
            (float) b[2], (float) c[0], (float) c[1], (float) c[2], (float) d[0], (float) d[1], (float) d[2]}, color));
    }

    void box(double x0, double y0, double z0, double x1, double y1, double z1, int color) {
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) {
            p[i] = new double[] {(i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1};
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

    private void rod(double x0, double y0, double z0, double x1, double y1, double z1, double r, int color) {
        tube(x0, y0, z0, x1, y1, z1, r, r, 6, color);
    }

    // ---- станок-качалка: неподвижная часть и три подвижные ----

    static final double PIVOT_Y = 3.9, PIVOT_Z = 4, CRANK_Y = 1.5, CRANK_Z = 7.6, CRANK = 0.65,
        REAR = 3.2, FRONT = 4;

    static Shapes wellBase() {
        Shapes s = new Shapes();
        for (int side : new int[] {-1, 1}) {
            s.box(side * 1.25 - 0.14, 0, 1, side * 1.25 + 0.14, 0.3, 9.5, DARK); // рама
            s.rod(side * 1.2, 0.2, 2.6, side * 0.22, PIVOT_Y - 0.2, PIVOT_Z, 0.11, GREEN); // стойка
            s.rod(side * 1.2, 0.2, 5.4, side * 0.22, PIVOT_Y - 0.2, PIVOT_Z, 0.11, GREEN);
            s.rod(side * 0.72, 2.0, 3.3, side * 0.72, 2.0, 4.7, 0.05, GREEN);
            for (double z = 6; z <= 9.4; z += 1.1) s.rod(side * 1.4, 0.3, z, side * 1.4, 1.2, z, 0.03, YELLOW);
            s.rod(side * 1.4, 1.2, 6, side * 1.4, 1.2, 9.4, 0.03, YELLOW); // ограждение
        }
        for (double z = 1.2; z < 9.5; z += 1.6) s.box(-1.25, 0.05, z, 1.25, 0.2, z + 0.16, DARK);
        s.box(-0.35, PIVOT_Y - 0.25, PIVOT_Z - 0.3, 0.35, PIVOT_Y - 0.05, PIVOT_Z + 0.3, DARK);
        // устье скважины с фланцами и задвижкой
        s.box(-0.45, 0, -0.45, 0.45, 0.14, 0.45, CONCRETE);
        s.tube(0, 0.14, 0, 0, 0.9, 0, 0.2, 0.2, 10, RED);
        s.tube(0, 0.45, 0, 0, 0.55, 0, 0.3, 0.3, 10, DARK);
        s.tube(0, 0.9, 0, 0, 1.0, 0, 0.27, 0.27, 10, DARK);
        s.tube(0, 0.55, -0.5, 0, 0.55, 0, 0.14, 0.14, 8, STEEL);
        s.tube(-0.5, 0.55, 0, 0.5, 0.55, 0, 0.12, 0.12, 8, STEEL);
        s.tube(0.2, 0.7, 0, 0.42, 0.7, 0, 0.03, 0.03, 5, YELLOW);
        // редуктор, двигатель, ремень
        s.box(-0.42, 0.3, 7.0, 0.42, 1.8, 8.2, GREEN);
        s.tube(-0.55, CRANK_Y, CRANK_Z, 0.55, CRANK_Y, CRANK_Z, 0.16, 0.16, 10, DARK);
        s.box(-0.5, 0.3, 8.75, 0.5, 1.0, 9.45, STEEL);
        s.tube(0.5, 0.7, 9.1, 0.72, 0.7, 9.1, 0.3, 0.3, 12, DARK);
        s.rod(0.66, 0.99, 9.1, 0.66, 1.75, 7.9, 0.035, DARK);
        s.rod(0.66, 0.42, 9.1, 0.66, 1.0, 7.7, 0.035, DARK);
        return s;
    }

    /** Балансир с «головой лошади»; начало координат — ось качания. */
    static Shapes wellBeam() {
        Shapes s = new Shapes();
        s.box(-0.17, -0.02, -3.55, 0.17, 0.36, REAR + 0.2, YELLOW);
        s.tube(-0.45, 0, 0, 0.45, 0, 0, 0.13, 0.13, 10, DARK);
        s.tube(-0.66, 0, REAR, 0.66, 0, REAR, 0.09, 0.09, 8, DARK);
        double last = 0;
        for (int i = 0; i <= 8; i++) {
            double angle = -0.42 + 0.1 * i;
            if (i > 0) {
                double y0 = FRONT * Math.sin(last), z0 = -FRONT * Math.cos(last);
                double y1 = FRONT * Math.sin(angle), z1 = -FRONT * Math.cos(angle);
                s.quad(YELLOW, new double[] {-0.2, y0, z0}, new double[] {-0.2, y1, z1},
                    new double[] {0.2, y1, z1}, new double[] {0.2, y0, z0});
                for (double x : new double[] {-0.2, 0.2}) { // щёки головы
                    s.quad(YELLOW, new double[] {x, y0, z0}, new double[] {x, y1, z1},
                        new double[] {x, 0.18, -3.2}, new double[] {x, 0.1, -3.2});
                }
            }
            last = angle;
        }
        return s;
    }

    /** Кривошипы с противовесами; начало координат — ось редуктора, смотрят вдоль +z. */
    static Shapes wellCrank() {
        Shapes s = new Shapes();
        for (int side : new int[] {-1, 1}) {
            s.box(side * 0.5 - 0.07, -0.16, -0.25, side * 0.5 + 0.07, 0.16, CRANK + 0.18, DARK);
            s.tube(side * 0.57, 0, -0.55, side * 0.73, 0, -0.55, 0.55, 0.55, 12, RED); // противовес
            s.tube(side * 0.73, 0, -0.55, side * 0.735, 0, -0.55, 0.55, 0.0, 12, RED);
        }
        s.tube(-0.66, 0, CRANK, 0.66, 0, CRANK, 0.07, 0.07, 8, STEEL);
        return s;
    }

    /** Шатуны и шток: зависят от угла кривошипа. */
    static Shapes wellLinks(double theta, double phi) {
        Shapes s = new Shapes();
        double pinY = CRANK_Y + CRANK * Math.sin(theta), pinZ = CRANK_Z + CRANK * Math.cos(theta);
        double endY = PIVOT_Y + REAR * Math.sin(phi), endZ = PIVOT_Z + REAR * Math.cos(phi);
        for (double x : new double[] {-0.62, 0.62}) s.rod(x, pinY, pinZ, x, endY, endZ, 0.075, STEEL);
        double carrier = 2.3 - FRONT * phi;
        s.rod(0, 1.0, 0, 0, carrier, 0, 0.045, SILVER);
        s.box(-0.22, carrier, -0.08, 0.22, carrier + 0.14, 0.08, DARK);
        for (double x : new double[] {-0.15, 0.15}) s.rod(x, carrier, 0, x, PIVOT_Y, 0, 0.025, DARK);
        return s;
    }

    static double beamAngle(double theta) { return Math.asin(CRANK * Math.sin(theta) / REAR); }

    // ---- башня для хранения ----

    static Shapes tank(int fluidColor, double level) {
        Shapes s = new Shapes();
        double z = 2, r = 2.4;
        s.tube(0, 0, z, 0, 0.3, z, r + 0.1, r + 0.1, 24, CONCRETE);
        s.tube(0, 0.3, z, 0, 12.4, z, r, r, 24, SILVER);
        s.tube(0, 12.4, z, 0, 13.3, z, r, r * 0.6, 24, STEEL);
        s.tube(0, 13.3, z, 0, 13.8, z, r * 0.6, 0, 24, STEEL);
        for (int i = 1; i <= 4; i++) s.tube(0, 3 * i - 0.08, z, 0, 3 * i + 0.08, z, r + 0.05, r + 0.05, 24, STEEL);
        s.tube(0, 10.4, z, 0, 11.4, z, r + 0.03, r + 0.03, 24, fluidColor); // пояс цвета жидкости
        s.tube(0, 0.5, -0.5, 0, 0.5, z - r + 0.2, 0.22, 0.22, 10, YELLOW);  // патрубок
        s.tube(0, 0.5, -0.5, 0, 0.5, -0.38, 0.32, 0.32, 10, DARK);
        for (double x : new double[] {-1.45, -1.05}) s.rod(x, 0.3, -0.05, x, 13.0, -0.05, 0.035, DARK); // лестница
        for (double y = 0.6; y < 13; y += 0.4) s.rod(-1.45, y, -0.05, -1.05, y, -0.05, 0.022, DARK);
        for (int i = 0; i < 16; i++) { // перила на крыше
            double a = Math.PI * i / 8, b = Math.PI * (i + 1) / 8, q = r - 0.1;
            s.rod(q * Math.cos(a), 12.4, z + q * Math.sin(a), q * Math.cos(a), 13.2, z + q * Math.sin(a), 0.03, YELLOW);
            s.rod(q * Math.cos(a), 13.2, z + q * Math.sin(a), q * Math.cos(b), 13.2, z + q * Math.sin(b), 0.03, YELLOW);
        }
        s.box(0.95, 1.4, -0.2, 1.35, 10, 0.1, DARK); // уровнемер
        if (level > 0) s.box(1.02, 1.5, -0.24, 1.28, 1.5 + 8.4 * Math.min(1, level), -0.2, fluidColor);
        return s;
    }

    // ---- макет завода для инвентаря ----

    private void hall(double u0, double v0, double u1, double v1, double height) {
        box(u0, 1, v0, u1, height, v1, BRICK);
        box(u0 - 0.6, 6, v0 - 0.6, u1 + 0.6, 11, v1 + 0.6, GLASS);
        for (double v = v0; v < v1 - 8; v += 16) {
            box(u0, height, v + 9, u1, height + 4, v + 16, STEEL);
            box(u0, height, v, u1, height + 2, v + 9, DARK);
        }
    }

    static Shapes refinery() {
        Shapes s = new Shapes();
        s.box(-125, 0, 0, 125, 1, 250, CONCRETE);
        s.box(-7, 1, 0, 7, 1.5, 250, ROAD);
        s.box(-125, 1, 118, 125, 1.4, 130, ROAD);
        for (int u : new int[] {-125, 123}) s.box(u, 1, 0, u + 2, 4, 250, STEEL);
        s.box(-125, 1, 248, 125, 4, 250, STEEL);
        s.box(-125, 1, 0, -9, 4, 2, STEEL);
        s.box(9, 1, 0, 125, 4, 2, STEEL);
        s.box(-11, 1, 0, -8, 13, 3, BRICK);
        s.box(8, 1, 0, 11, 13, 3, BRICK);
        s.box(-11, 11, 1, 11, 14, 3, RED);
        s.hall(-115, 20, -20, 108, 23);
        s.hall(20, 20, 115, 108, 23);
        s.hall(-115, 140, 35, 236, 29);
        s.box(55, 1, 140, 115, 18, 164, WHITE);
        for (int h = 3; h < 16; h += 4) s.box(54.5, h, 139.5, 115.5, h + 2, 164.5, GLASS);
        for (int u : new int[] {60, 85}) {
            for (int h = 0; h < 48; h += 6) {
                s.tube(u, h + 1, 190, u, h + 7, 190, 4.5, 4.5, 12, (h / 6) % 2 == 0 ? WHITE : RED);
            }
            s.tube(u, 49, 190, u, 56, 196, 2.5, 6, 8, 0xd0d0d4); // дымок
        }
        for (int h = 0; h < 36; h += 4) {
            s.tube(90, h + 1, 224, 90, h + 5, 224, Refinery.towerRadius(h), Refinery.towerRadius(h + 4), 20, CONCRETE);
        }
        return s;
    }
}
