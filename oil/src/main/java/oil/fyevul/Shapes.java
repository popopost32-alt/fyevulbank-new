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
        for (double side : new double[] {-1, 1}) { // боковые выводы для труб
            s.tube(side * 2.0, 0.5, 2, side * 2.55, 0.5, 2, 0.22, 0.22, 10, STEEL);
            s.tube(side * 2.42, 0.5, 2, side * 2.55, 0.5, 2, 0.36, 0.36, 10, YELLOW);
        }
        s.tube(0, 0.5, 4.0, 0, 0.5, 4.55, 0.22, 0.22, 10, STEEL);
        s.tube(0, 0.5, 4.42, 0, 0.5, 4.55, 0.36, 0.36, 10, YELLOW);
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

    // ---- резервуар при скважине ----

    static Shapes wellTank(double level) {
        Shapes s = new Shapes();
        double x = 2.6, y = 1.55, r = 1.05;
        s.tube(x, y, 3.2, x, y, 8.2, r, r, 18, SILVER);
        s.tube(x, y, 2.85, x, y, 3.2, r * 0.55, r, 18, STEEL);
        s.tube(x, y, 8.2, x, y, 8.55, r, r * 0.55, 18, STEEL);
        s.tube(x, y, 2.85, x, y, 2.86, 0, r * 0.55, 18, STEEL);
        s.tube(x, y, 8.55, x, y, 8.56, r * 0.55, 0, 18, STEEL);
        for (double z : new double[] {4, 7}) {
            s.box(x - 0.9, 0, z, x + 0.9, 0.7, z + 0.35, CONCRETE); // ложементы
            s.tube(x, y, z + 0.1, x, y, z + 0.25, r + 0.05, r + 0.05, 18, DARK);
        }
        s.tube(x, y + r, 5.6, x, y + r + 0.35, 5.6, 0.22, 0.22, 10, DARK);
        s.rod(0.1, 0.55, 0.35, x, 0.55, 2.2, 0.12, DARK); // труба от устья
        s.rod(x, 0.55, 2.2, x, y - 0.3, 3.0, 0.12, DARK);
        s.box(x + r - 0.02, 0.8, 5, x + r + 0.08, 2.4, 5.4, DARK); // уровнемер сбоку
        if (level > 0) s.box(x + r + 0.08, 0.85, 5.08, x + r + 0.12, 0.85 + 1.5 * Math.min(1, level), 5.32, 0xd08820);
        return s;
    }

    // ---- станки. Основной блок — пульт, сама установка за ним ----

    /** Колонна с площадками, перилами и лестницей. */
    private void tower(double x, double z, double r, double height, int band) {
        tube(x, 0, z, x, 0.4, z, r + 0.25, r + 0.25, 16, CONCRETE);
        tube(x, 0.4, z, x, height - 0.6, z, r, r, 16, SILVER);
        tube(x, height - 0.6, z, x, height, z, r, r * 0.35, 16, STEEL);
        tube(x, height * 0.7, z, x, height * 0.7 + 0.8, z, r + 0.04, r + 0.04, 16, band);
        for (double y = 4; y < height - 1; y += 4) {
            tube(x, y, z, x, y + 0.12, z, r + 0.55, r + 0.55, 16, DARK);
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * i / 6, b = Math.PI * (i + 1) / 6, q = r + 0.5;
                rod(x + q * Math.cos(a), y, z + q * Math.sin(a), x + q * Math.cos(a), y + 0.9, z + q * Math.sin(a), 0.035, YELLOW);
                rod(x + q * Math.cos(a), y + 0.9, z + q * Math.sin(a), x + q * Math.cos(b), y + 0.9, z + q * Math.sin(b), 0.035, YELLOW);
            }
        }
        for (double side : new double[] {-0.2, 0.2}) rod(x + side, 0.4, z - r - 0.15, x + side, height - 1, z - r - 0.15, 0.04, DARK);
        for (double y = 0.7; y < height - 1; y += 0.4) rod(x - 0.2, y, z - r - 0.15, x + 0.2, y, z - r - 0.15, 0.025, DARK);
    }

    /** Лежачий бак вдоль z на двух опорах. */
    private void drum(double x, double y, double z0, double z1, double r, int color) {
        tube(x, y, z0, x, y, z1, r, r, 14, color);
        tube(x, y, z0 - 0.25, x, y, z0, 0, r, 14, STEEL);
        tube(x, y, z1, x, y, z1 + 0.25, r, 0, 14, STEEL);
        for (double z : new double[] {z0 + 0.3, z1 - 0.6}) box(x - r * 0.6, 0, z, x + r * 0.6, y - r * 0.7, z + 0.3, CONCRETE);
    }

    private void pipe(int color, double... points) {
        for (int i = 3; i < points.length; i += 3) {
            rod(points[i - 3], points[i - 2], points[i - 1], points[i], points[i + 1], points[i + 2], 0.16, color);
        }
    }

    /** Цилиндр с закрытыми торцами. */
    private void cyl(double x0, double y0, double z0, double x1, double y1, double z1, double r, int sides, int color) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        double k = 0.001 / Math.sqrt(dx * dx + dy * dy + dz * dz);
        tube(x0, y0, z0, x1, y1, z1, r, r, sides, color);
        tube(x0, y0, z0, x0 - dx * k, y0 - dy * k, z0 - dz * k, r, 0, sides, color);
        tube(x1, y1, z1, x1 + dx * k, y1 + dy * k, z1 + dz * k, r, 0, sides, color);
    }

    /** Большая бочка: лежачий цилиндр в прямоугольной раме, труба сверху, кран спереди. */
    static Shapes barrel(int color) {
        Shapes s = new Shapes();
        double y = 1.5, z = 1, r = 1.3;
        s.tube(-2.2, y, z, 2.2, y, z, r, r, 28, color);
        for (int end : new int[] {-1, 1}) { // выпуклые днища
            s.tube(end * 2.2, y, z, end * 2.34, y, z, r, 1.0, 28, color);
            s.tube(end * 2.34, y, z, end * 2.4, y, z, 1.0, 0, 28, color);
            s.cyl(end * 1.35, y, z, end * 1.5, y, z, 1.34, 28, DARK);              // обручи
            s.box(end * 1.42 - 0.18, 0.05, 0.2, end * 1.42 + 0.18, 0.5, 1.8, DARK); // ложементы
        }
        s.tube(-0.25, y, z, 0.25, y, z, 1.312, 1.312, 28, 0xe8e8e8);
        for (double x : new double[] {-2.43, 2.43}) { // рама
            for (double side : new double[] {-0.43, 2.43}) s.box(x - 0.07, 0, side - 0.07, x + 0.07, 3, side + 0.07, DARK);
            for (double h : new double[] {0.07, 2.93}) s.box(x - 0.07, h - 0.07, -0.43, x + 0.07, h + 0.07, 2.43, DARK);
            s.rod(x, 0.07, -0.43, x, 0.9, 0.2, 0.06, DARK);
            s.rod(x, 0.07, 2.43, x, 0.9, 1.8, 0.06, DARK);
        }
        for (double h : new double[] {0.07, 2.93}) {
            for (double side : new double[] {-0.43, 2.43}) s.box(-2.43, h - 0.07, side - 0.07, 2.43, h + 0.07, side + 0.07, DARK);
        }
        s.cyl(0, 2.75, z, 0, 3.0, z, 0.2, 10, STEEL);        // труба сверху
        s.cyl(0, 2.88, z, 0, 3.0, z, 0.34, 10, STEEL);
        s.cyl(1.0, 2.72, z, 1.0, 2.88, z, 0.35, 14, STEEL);  // люк
        s.cyl(0, 0.75, 0.1, 0, 0.75, -0.46, 0.11, 10, STEEL);   // кран
        s.cyl(0, 0.78, -0.4, 0, 0.45, -0.4, 0.08, 10, STEEL);
        s.cyl(0, 0.8, -0.3, 0, 1.0, -0.3, 0.035, 8, DARK);
        s.cyl(0, 1.0, -0.3, 0, 1.05, -0.3, 0.17, 10, 0xe8e8e8);
        s.box(0.76, 0.85, -0.38, 0.88, 2.15, -0.3, DARK);       // указатель уровня
        s.box(0.79, 0.9, -0.4, 0.85, 2.1, -0.38, 0x8fd8ff);
        for (double h : new double[] {0.95, 2.05}) s.box(0.78, h - 0.03, -0.32, 0.86, h + 0.03, 0.0, DARK);
        return s;
    }

    /** Шланг по точкам x, y, z. */
    static Shapes hose(double... points) {
        Shapes s = new Shapes();
        for (int i = 3; i < points.length; i += 3) {
            s.rod(points[i - 3], points[i - 2], points[i - 1], points[i], points[i + 1], points[i + 2], 0.05, 0x1c1c1e);
        }
        return s;
    }

    static Shapes machine(int kind, int color) {
        Shapes s = new Shapes();
        s.box(-0.45, 0, -0.35, 0.45, 1.25, 0.35, DARK); // пульт
        s.box(-0.32, 0.75, -0.39, 0.32, 1.1, -0.35, color);
        for (int i = -1; i <= 1; i++) s.box(i * 0.2 - 0.06, 0.45, -0.39, i * 0.2 + 0.06, 0.57, -0.35, i == 0 ? RED : YELLOW);
        s.box(-3.5, 0, 0.6, 3.5, 0.12, 7.5, CONCRETE);
        s.pipe(color, 0, 0.5, 0.35, 0, 0.5, 1.6);
        switch (kind) {
            case 0 -> { // асфальтосмесительная установка: бункеры, сушильный барабан, смесительная башня
                for (int i = -1; i <= 1; i++) {
                    double x = i * 2.2;
                    s.tube(x, 2.2, 2.4, x, 3.9, 2.4, 0.3, 1.05, 4, color);
                    for (double dx : new double[] {-0.6, 0.6}) s.rod(x + dx, 0, 2.4, x + dx, 3.2, 2.4, 0.08, DARK);
                }
                s.pipe(DARK, -2.2, 1.8, 2.4, 2.2, 1.8, 2.4, -3, 3.2, 5);
                s.tube(-3.2, 2.2, 5.2, 1.8, 3.0, 5.2, 1.05, 1.05, 16, STEEL);
                for (double x : new double[] {-2.2, 0.6}) {
                    s.tube(x, 2.35 + (x + 2.2) * 0.16, 5.2, x + 0.3, 2.4 + (x + 2.2) * 0.16, 5.2, 1.15, 1.15, 16, DARK);
                    s.box(x, 0, 4.4, x + 0.3, 1.5, 6, DARK);
                }
                for (double x : new double[] {1.8, 3.4}) for (double z : new double[] {3.8, 6.4}) s.rod(x, 0, z, x, 9, z, 0.12, DARK);
                s.box(1.7, 4.5, 3.7, 3.5, 8, 6.5, color);
                s.tube(2.6, 2.4, 5.1, 2.6, 4.5, 5.1, 0.25, 0.9, 4, STEEL);
                s.box(1.6, 9, 3.6, 3.6, 9.2, 6.6, YELLOW);
            }
            case 1 -> { // дизель: две колонны и теплообменники
                s.tower(-2, 4.6, 1.0, 13, color);
                s.tower(1.2, 5.2, 0.85, 11, color);
                for (double y : new double[] {0.9, 2.2}) {
                    s.tube(-3.2, y, 2, 3.2, y, 2, 0.5, 0.5, 12, y < 1 ? STEEL : SILVER);
                    for (double x : new double[] {-3.2, 3.0}) s.tube(x, y, 2, x + 0.2, y, 2, 0.62, 0.62, 12, color);
                }
                for (double x : new double[] {-2, 2}) s.box(x - 0.15, 0, 1.7, x + 0.15, 1.7, 2.3, DARK);
                s.pipe(color, -2, 13, 4.6, -2, 13.6, 4.6, 1.2, 13.6, 5.2, 1.2, 11, 5.2);
                s.pipe(STEEL, -2, 1.2, 3.6, -2, 1.2, 2.4);
            }
            case 2 -> { // керосин: печь с трубой и колонна
                s.box(-3.4, 0, 3, -0.7, 3.6, 7, BRICK);
                s.box(-3.5, 3.6, 2.9, -0.6, 3.9, 7.1, DARK);
                for (int i = 0; i < 3; i++) s.box(-3.45 + i * 0.95, 0.9, 2.93, -2.85 + i * 0.95, 1.5, 3, 0xffa030);
                s.tube(-2, 3.9, 5, -2, 12.5, 5, 0.45, 0.35, 12, STEEL);
                s.tube(-2, 11, 5, -2, 11.8, 5, 0.48, 0.48, 12, RED);
                s.tower(2, 4.4, 1.1, 14, color);
                s.pipe(color, -0.7, 2.8, 4.4, 0.9, 2.8, 4.4);
                s.pipe(STEEL, 2, 14, 4.4, 2, 14.7, 4.4, 3.2, 14.7, 4.4, 3.2, 1, 4.4, 3.2, 1, 2.2);
            }
            case 3 -> { // топливо: большая ректификационная колонна и ёмкость орошения
                s.tower(-1, 4, 1.3, 17, color);
                s.drum(2.2, 2.2, 2, 5.8, 0.95, SILVER);
                s.tube(2.2, 2.2, 3.5, 2.2, 2.2, 4.2, 0.98, 0.98, 14, color);
                s.pipe(STEEL, -1, 17, 4, -1, 17.6, 4, 2.2, 17.6, 4, 2.2, 3.1, 4);
                s.pipe(color, 2.2, 1.3, 4, 2.2, 0.5, 4, 0.3, 0.5, 4);
                for (double x : new double[] {1.4, 2.8}) s.box(x - 0.3, 0.1, 6.3, x + 0.3, 0.8, 7.1, GREEN);
            }
            case 4 -> { // битум: окислительный реактор с паровыми трубами
                s.tower(0, 4.6, 2.1, 9.5, color);
                s.pipe(STEEL, -2.4, 0.5, 2.6, -2.4, 7, 2.6, -1.2, 8.4, 4);
                s.pipe(STEEL, 2.4, 0.5, 2.6, 2.4, 7, 2.6, 1.2, 8.4, 4);
                s.drum(-2, 1.3, 1.2, 2.4, 0.55, color);
                s.drum(2, 1.3, 1.2, 2.4, 0.55, color);
                s.tube(0, 9.5, 4.6, 0, 11, 4.6, 0.3, 0.3, 10, DARK);
            }
            default -> { // резина: реактор полимеризации, вальцы и кипы каучука
                s.tower(-2, 4.6, 1.0, 8, color);
                for (double x : new double[] {0.3, 2.7}) s.box(x, 0, 2.1, x + 0.4, 2.2, 3.9, color);
                for (double z : new double[] {2.6, 3.4}) s.tube(0.7, 1.25, z, 2.7, 1.25, z, 0.42, 0.42, 14, SILVER);
                s.box(0.8, 1.62, 2.7, 2.6, 1.74, 3.3, 0x1c1c1e);
                for (int i = 0; i < 3; i++) {
                    for (int j = 0; j < 2; j++) {
                        s.box(-0.2 + i * 1.05, 0.12 + j * 0.62, 5.6, 0.75 + i * 1.05, 0.67 + j * 0.62, 6.6, 0x1c1c1e);
                    }
                }
                s.pipe(STEEL, -2, 8, 4.6, -2, 8.6, 4.6, -0.5, 8.6, 4.6, -0.5, 1.2, 3.0, 0.3, 1.2, 3.0);
            }
        }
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

    private void ball(double x, double y, double z, double r, int color) {
        for (int i = 0; i < 8; i++) {
            double a = -Math.PI / 2 + Math.PI * i / 8, b = a + Math.PI / 8;
            tube(x, y + r * Math.sin(a), z, x, y + r * Math.sin(b), z, r * Math.cos(a), r * Math.cos(b), 16, color);
        }
    }

    static Shapes refinery() {
        Shapes s = new Shapes();
        s.box(-75, 0, 0, 75, 1, 150, 0x5f8f45);
        s.box(-4, 1, 0, 5, 1.5, 150, ROAD);
        s.box(-75, 1, 63, 75, 1.4, 70, ROAD);
        s.box(7, 1, 4, 72, 1.3, 29, ROAD);
        for (int u : new int[] {-75, 73}) s.box(u, 1, 0, u + 2, 4, 150, STEEL);
        s.box(-75, 1, 148, 75, 4, 150, STEEL);
        s.box(-8, 1, 0, -6, 9, 3, BRICK);
        s.box(6, 1, 0, 9, 9, 3, BRICK);
        s.box(-8, 9, 0, 9, 11, 3, RED);
        s.hall(-72, 28, -8, 58, 23);
        s.box(16, 1, 32, 63, 16, 57, WHITE);
        for (int h = 3; h < 14; h += 5) s.box(15.5, h, 31.5, 63.5, h + 2, 57.5, GLASS);
        s.box(22, 17, 33, 57, 22, 34, RED);
        for (int u : new int[] {20, 40, 60}) {
            s.ball(u, 13, 88, 8, WHITE);
            s.box(u - 5, 1, 83, u - 4, 12, 84, DARK);
            s.box(u + 4, 1, 92, u + 5, 12, 93, DARK);
        }
        for (int u : new int[] {25, 51}) {
            s.tube(u, 1, 119, u, 11, 119, 11, 11, 20, WHITE);
            s.tube(u, 11, 119, u, 15, 119, 11, 0, 20, STEEL);
        }
        s.tube(-64, 16, 86, -24, 16, 86, 9, 9, 18, SILVER);
        s.tube(-68, 16, 86, -64, 16, 86, 5, 9, 18, STEEL);
        s.tube(-24, 16, 86, -20, 16, 86, 9, 5, 18, STEEL);
        for (int u = -59; u < -25; u += 15) s.box(u, 1, 80, u + 2, 8, 92, DARK);
        for (int u = -62; u <= -30; u += 16) {
            s.tube(u, 1, 110, u, 37, 110, 4, 4, 12, SILVER);
            s.tube(u, 37, 110, u, 40, 110, 4, 1, 12, STEEL);
            for (int h = 8; h < 36; h += 8) s.tube(u, h, 110, u, h + 1, 110, 6, 6, 12, DARK);
        }
        for (int u : new int[] {-58, -40}) {
            for (int h = 0; h < 45; h += 6) {
                s.tube(u, h + 1, 134, u, Math.min(46, h + 7), 134, 3, 3, 10, (h / 6) % 2 == 0 ? WHITE : RED);
            }
        }
        for (int u = 12; u <= 68; u += 9) s.ball(u, 6, 143, 3, GREEN);
        for (int u = -56; u <= -16; u += 10) s.ball(u, 6, 10, 3, GREEN);
        return s;
    }
}
