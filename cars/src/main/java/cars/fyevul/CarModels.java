package cars.fyevul;

import java.util.HashMap;
import java.util.Map;

/**
 * Формы машин. Снаружи — простые коробки «по пикселям», внутри — сиденья, панель, руль.
 * Система координат: x влево, y вверх, z вперёд, начало — центр низа машины. Прицеп: начало в шкворне.
 */
final class CarModels {
    private CarModels() {}

    static final int DARK = 0x2a2d33, BLACK = 0x15171a, CHROME = 0xb8bcc4, GLASS = 0x60b8dcf0,
        HEAD = 0xfff0b0, TAIL = 0xc01818, AMBER = 0xff9a1a, SEAT = 0x6b5a48, PANEL = 0x4a4d54, TIRE = 0x1c1d20,
        RIM = 0xc3c9d2;

    /** Цеха мешей считаются один раз. */
    private static final Map<String, Mesh> CACHE = new HashMap<>();

    static final class Spec {
        /** Колёса: {x, z}. */
        final double[][] wheels;
        final double radius, width;
        /** Положение руля и циферблатов (в системе машины). */
        final double[] wheelAt, speedAt, fuelAt;
        final double[][] wipers;
        final double wiperLength;
        final double wheelTilt;

        Spec(double[][] wheels, double radius, double width, double[] wheelAt, double[] speedAt, double[] fuelAt,
             double[][] wipers, double wiperLength, double wheelTilt) {
            this.wheels = wheels;
            this.radius = radius;
            this.width = width;
            this.wheelAt = wheelAt;
            this.speedAt = speedAt;
            this.fuelAt = fuelAt;
            this.wipers = wipers;
            this.wiperLength = wiperLength;
            this.wheelTilt = wheelTilt;
        }
    }

    static final Spec CAR = new Spec(
        new double[][] {{1.35, 1.6}, {-1.35, 1.6}, {1.35, -1.6}, {-1.35, -1.6}}, 0.4, 0.3,
        new double[] {0.6, 0.9, 0.55}, new double[] {0.8, 1.2, 0.895}, new double[] {0.45, 1.2, 0.895},
        new double[][] {{0.75, 1.14, 0.86}, {-0.2, 1.14, 0.86}}, 0.9, 20);
    static final Spec TRUCK = new Spec(
        new double[][] {{1.2, 1.7}, {-1.2, 1.7}, {1.2, -0.8}, {-1.2, -0.8}, {1.2, -2.0}, {-1.2, -2.0}}, 0.55, 0.4,
        new double[] {0.6, 1.95, 1.75}, new double[] {0.8, 2.32, 1.995}, new double[] {0.45, 2.32, 1.995},
        new double[][] {{0.9, 2.45, 2.44}, {-0.1, 2.45, 2.44}}, 1.2, 35);
    static final double[][] TRAILER_WHEELS = {{1.25, -7.0}, {-1.25, -7.0}, {1.25, -8.3}, {-1.25, -8.3}};
    static final double TRAILER_RADIUS = 0.5, TRAILER_WIDTH = 0.35, KINGPIN = -1.0;

    static Spec spec(Models.Model model) { return model.truck() ? TRUCK : CAR; }

    /** Краска: у алюминия светлее. */
    static int paint(Models.Model model, String material) { return tint(model.paint() & 0xffffff, material); }

    static int tint(int rgb, String material) {
        if (!material.equals("alu")) return rgb;
        int r = (rgb >> 16 & 255), g = (rgb >> 8 & 255), b = (rgb & 255);
        r += (235 - r) * 35 / 100;
        g += (238 - g) * 35 / 100;
        b += (242 - b) * 35 / 100;
        return r << 16 | g << 8 | b;
    }

    private static void both(Mesh m, double x0, double y0, double z0, double x1, double y1, double z1, int color) {
        m.box(x0, y0, z0, x1, y1, z1, color);
        m.box(-x0, y0, z0, -x1, y1, z1, color);
    }

    // ---- детали, общие для всех ----

    static Mesh wheel(double r, double w) {
        Mesh m = new Mesh();
        m.tube(-w / 2, 0, 0, w / 2, 0, 0, r, r, 12, TIRE);
        m.tube(-w / 2 - 0.01, 0, 0, w / 2 + 0.01, 0, 0, r * 0.6, r * 0.6, 12, RIM);
        for (double side : new double[] {-1, 1}) {
            double x = side * (w / 2 + 0.02);
            m.box(x - 0.01, -r * 0.1, -r * 0.55, x + 0.01, r * 0.1, r * 0.55, 0x5a616d);
            m.box(x - 0.01, -r * 0.55, -r * 0.1, x + 0.01, r * 0.55, r * 0.1, 0x5a616d);
        }
        return m;
    }

    static Mesh wiper(double length) {
        Mesh m = new Mesh();
        m.box(-length, 0, 0, 0, 0.05, 0.04, BLACK);
        m.box(-0.03, -0.03, -0.01, 0.03, 0.08, 0.06, DARK);
        return m;
    }

    static Mesh needle(double length) {
        Mesh m = new Mesh();
        m.box(-0.008, 0, -0.01, 0.008, length, 0.0, 0xd02020);
        return m;
    }

    /** Руль: кольцо в плоскости x-y с центром в начале координат. */
    static Mesh steering(double radius) {
        Mesh m = new Mesh();
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n;
            m.tube(Math.cos(a) * radius, Math.sin(a) * radius, 0, Math.cos(b) * radius, Math.sin(b) * radius, 0,
                0.025, 0.025, 5, BLACK);
        }
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * (0.5 + i * 2 / 3.0);
            m.tube(0, 0, 0, Math.cos(a) * radius, Math.sin(a) * radius, 0, 0.018, 0.018, 4, DARK);
        }
        m.box(-0.05, -0.05, -0.03, 0.05, 0.05, 0.03, DARK);
        return m;
    }

    static Mesh beam(double x, double y, double z) {
        Mesh m = new Mesh();
        m.tube(x, y, z, x * 0.8, y - 0.35, z + 7.5, 0.18, 0.9, 8, 0x16fff0b0);
        return m;
    }

    // ---- легковая ----

    static Mesh carBody(int paint) {
        Mesh m = new Mesh();
        m.box(-1.5, 0.3, -2.5, 1.5, 1.0, 2.5, paint);                  // низ кузова
        m.box(-1.5, 1.0, 0.9, 1.5, 1.2, 2.5, paint);                   // капот
        m.box(-1.5, 1.0, -2.5, 1.5, 1.2, -2.1, paint);                 // багажник
        m.box(-1.4, 1.9, -2.1, 1.4, 2.0, 0.9, paint);                  // крыша
        for (double s : new double[] {-1, 1}) {
            m.box(s * 1.3, 1.0, 0.75, s * 1.45, 1.9, 0.9, paint);      // стойки
            m.box(s * 1.3, 1.0, -0.7, s * 1.45, 1.9, -0.55, paint);
            m.box(s * 1.3, 1.0, -2.1, s * 1.45, 1.9, -1.95, paint);
            m.box(s * 1.35, 1.0, -2.1, s * 1.45, 1.1, 0.9, paint);     // порог окон
            m.box(s * 1.5, 0.85, 0.1, s * 1.53, 0.9, 0.35, CHROME);    // ручка
            m.box(s * 1.5, 0.85, -1.1, s * 1.53, 0.9, -0.85, CHROME);
            m.box(s * 1.5, 1.2, 0.6, s * 1.68, 1.4, 0.9, DARK);        // зеркало
        }
        m.box(-1.5, 0.3, 2.35, 1.5, 0.6, 2.5, DARK);                   // бампера
        m.box(-1.5, 0.3, -2.5, 1.5, 0.6, -2.35, DARK);
        m.box(-0.6, 0.65, 2.45, 0.6, 0.9, 2.52, DARK);                 // решётка
        m.box(-0.4, 0.4, 2.5, 0.4, 0.55, 2.53, 0xe8e8e8);              // номера
        m.box(-0.4, 0.4, -2.53, 0.4, 0.55, -2.5, 0xe8e8e8);
        m.tube(-1.0, 0.35, -2.5, -1.0, 0.35, -2.7, 0.06, 0.06, 6, DARK);
        return m;
    }

    static Mesh carGlass() {
        Mesh m = new Mesh();
        for (double s : new double[] {-1, 1}) {
            m.box(s * 1.36, 1.1, -0.55, s * 1.38, 1.9, 0.75, GLASS);
            m.box(s * 1.36, 1.1, -1.95, s * 1.38, 1.9, -0.7, GLASS);
        }
        m.box(-1.3, 1.1, 0.8, 1.3, 1.9, 0.84, GLASS);
        m.box(-1.3, 1.1, -2.1, 1.3, 1.9, -2.06, GLASS);
        return m;
    }

    static Mesh carHead() {
        Mesh m = new Mesh();
        both(m, 0.65, 0.7, 2.45, 1.15, 0.95, 2.53, HEAD);
        return m;
    }

    static Mesh carTail() {
        Mesh m = new Mesh();
        both(m, 0.9, 0.75, -2.53, 1.4, 0.95, -2.45, TAIL);
        return m;
    }

    /** Поворотники: слева (x>0) или справа. */
    static Mesh carSignal(boolean left) {
        Mesh m = new Mesh();
        double s = left ? 1 : -1;
        m.box(s * 1.2, 0.72, 2.45, s * 1.45, 0.92, 2.53, AMBER);
        m.box(s * 0.5, 0.75, -2.53, s * 0.85, 0.95, -2.45, AMBER);
        return m;
    }

    static Mesh carInterior() {
        Mesh m = new Mesh();
        m.box(-1.4, 0.05, -2.1, 1.4, 0.1, 2.3, 0x34363b);              // пол
        for (double s : new double[] {-1, 1}) {
            m.box(s * 1.38, 0.1, -2.0, s * 1.45, 1.0, 2.2, PANEL);     // двери
            m.box(s * 1.2, 0.65, -0.3, s * 1.38, 0.72, 0.6, 0x3a3c42);
        }
        for (double x : new double[] {0.6, -0.6}) {                    // передние сиденья
            m.box(x - 0.38, 0.1, -0.3, x + 0.38, 0.5, 0.45, SEAT);
            m.box(x - 0.38, 0.5, -0.55, x + 0.38, 1.4, -0.3, SEAT);
            m.box(x - 0.16, 1.4, -0.5, x + 0.16, 1.65, -0.35, 0x5a4a3a);
        }
        m.box(-1.3, 0.1, -1.6, 1.3, 0.5, -0.95, SEAT);                 // задний диван
        m.box(-1.3, 0.5, -1.95, 1.3, 1.4, -1.7, SEAT);
        for (double x : new double[] {-0.8, 0, 0.8}) m.box(x - 0.15, 1.4, -1.9, x + 0.15, 1.6, -1.78, 0x5a4a3a);
        m.box(-1.4, 0.75, 0.84, 1.4, 1.05, 1.4, 0x2b2d31);             // панель
        m.box(0.25, 1.05, 0.9, 1.05, 1.3, 1.0, BLACK);                 // козырёк приборов
        m.disc(0.8, 1.2, 0.895, 0.1, 2, 12, 0xe8e8e0);                 // спидометр
        m.disc(0.45, 1.2, 0.895, 0.07, 2, 10, 0xe8e8e0);               // топливо
        m.box(0.2, 1.1, 0.89, 0.25, 1.15, 0.9, 0x20c040);
        m.box(-0.2, 0.9, 0.86, 0.2, 1.0, 0.9, BLACK);                  // дефлектор
        m.box(-0.9, 0.82, 0.86, -0.3, 1.0, 0.9, 0x1e2024);             // бардачок
        m.tube(0.6, 0.9, 0.55, 0.6, 0.78, 0.9, 0.03, 0.03, 6, DARK);   // колонка руля
        for (double x : new double[] {0.85, 0.6, 0.35}) m.box(x - 0.06, 0.1, 0.62, x + 0.06, 0.3, 0.7, 0x222428); // педали
        m.box(-0.2, 0.1, -0.2, 0.2, 0.3, 0.7, 0x3a3c42);               // консоль
        m.tube(0, 0.3, 0.2, 0, 0.6, 0.25, 0.03, 0.03, 6, DARK);        // рычаг КПП
        m.box(-0.05, 0.6, 0.2, 0.05, 0.7, 0.3, BLACK);
        m.box(0.12, 0.3, 0.0, 0.18, 0.45, 0.4, 0x222428);              // ручник
        m.box(-0.15, 1.75, 0.86, 0.15, 1.85, 0.9, BLACK);              // зеркало
        m.box(-0.02, 1.85, 0.86, 0.02, 1.9, 0.9, DARK);
        m.box(-1.35, 1.88, -2.05, 1.35, 1.9, 0.8, 0xcfcdc4);           // потолок
        m.box(0.2, 1.78, 0.8, 1.2, 1.88, 0.9, 0x8a8880);               // козырьки
        m.box(-1.2, 1.78, 0.8, -0.2, 1.88, 0.9, 0x8a8880);
        return m;
    }

    // ---- грузовик ----

    static Mesh truckBody(int paint) {
        Mesh m = new Mesh();
        m.box(-1.2, 0.8, -2.5, 1.2, 1.1, 2.5, DARK);                   // рама
        m.box(-1.5, 1.1, 0.6, 1.5, 2.3, 2.5, paint);                   // капот и низ кабины
        m.box(-1.5, 2.3, 0.6, 1.5, 3.7, 0.75, paint);                  // задняя стенка
        m.box(-1.5, 3.7, 0.6, 1.5, 3.9, 2.5, paint);                   // крыша
        m.box(-1.5, 3.55, 2.4, 1.5, 3.7, 2.6, DARK);                   // козырёк
        for (double s : new double[] {-1, 1}) {
            m.box(s * 1.4, 2.3, 2.3, s * 1.5, 3.7, 2.45, paint);       // стойки
            m.box(s * 1.4, 2.3, 1.2, s * 1.5, 3.7, 1.35, paint);
            m.box(s * 1.4, 2.3, 0.6, s * 1.5, 3.7, 0.75, paint);
            m.box(s * 1.5, 1.9, 1.55, s * 1.53, 2.0, 2.05, CHROME);    // ручки
            m.box(s * 1.5, 2.7, 2.05, s * 1.75, 3.3, 2.2, DARK);       // зеркала
            m.tube(s * 1.3, 1.3, 0.35, s * 1.3, 5.0, 0.35, 0.1, 0.1, 8, CHROME); // трубы
            m.box(s * 1.2, 0.85, -2.53, s * 0.9, 1.05, -2.5, DARK);
        }
        m.box(-1.5, 0.8, 2.3, 1.5, 1.1, 2.5, 0x44474d);                // бампер
        m.box(-0.9, 1.3, 2.5, 0.9, 2.0, 2.53, DARK);                   // решётка
        for (double y : new double[] {1.45, 1.65, 1.85}) m.box(-0.9, y, 2.53, 0.9, y + 0.05, 2.56, CHROME);
        m.box(-0.5, 0.9, 2.5, 0.5, 1.05, 2.53, 0xe8e8e8);
        m.box(-1.0, 1.1, -1.6, 1.0, 1.3, 0.4, 0x222428);               // седло
        m.box(-0.15, 1.3, -1.1, 0.15, 1.4, -0.9, CHROME);              // шкворень
        for (int i = 0; i < 3; i++) m.box(-1.2, 1.3 + i * 0.1, 0.55, 1.2, 1.32 + i * 0.1, 0.6, CHROME);
        return m;
    }

    static Mesh truckGlass() {
        Mesh m = new Mesh();
        for (double s : new double[] {-1, 1}) {
            m.box(s * 1.44, 2.3, 1.35, s * 1.46, 3.7, 2.3, GLASS);
            m.box(s * 1.44, 2.3, 0.75, s * 1.46, 3.7, 1.2, GLASS);
        }
        m.box(-1.4, 2.3, 2.4, 1.4, 3.55, 2.44, GLASS);
        return m;
    }

    static Mesh truckHead() {
        Mesh m = new Mesh();
        both(m, 1.0, 1.4, 2.5, 1.4, 1.8, 2.56, HEAD);
        return m;
    }

    static Mesh truckTail() {
        Mesh m = new Mesh();
        both(m, 0.9, 0.85, -2.56, 1.2, 1.05, -2.5, TAIL);
        return m;
    }

    static Mesh truckSignal(boolean left) {
        Mesh m = new Mesh();
        double s = left ? 1 : -1;
        m.box(s * 0.65, 1.45, 2.5, s * 0.95, 1.75, 2.56, AMBER);
        m.box(s * 0.5, 0.85, -2.56, s * 0.85, 1.05, -2.5, AMBER);
        return m;
    }

    static Mesh truckInterior() {
        Mesh m = new Mesh();
        m.box(-1.4, 1.15, 0.75, 1.4, 1.2, 2.4, 0x34363b);
        for (double s : new double[] {-1, 1}) {
            m.box(s * 1.38, 1.2, 0.8, s * 1.45, 2.3, 2.4, PANEL);
            m.box(s * 1.15, 1.85, 1.2, s * 1.38, 1.92, 2.0, 0x3a3c42);
        }
        for (double x : new double[] {0.6, -0.6}) {
            m.box(x - 0.4, 1.2, 1.05, x + 0.4, 1.55, 1.7, 0x3d4a5c);
            m.box(x - 0.4, 1.55, 0.95, x + 0.4, 2.6, 1.1, 0x3d4a5c);
            m.box(x - 0.17, 2.6, 0.98, x + 0.17, 2.85, 1.1, 0x333f4f);
        }
        m.box(-1.4, 1.9, 0.6, 1.4, 2.1, 0.95, 0x5a6f8a);               // спальник
        m.box(-1.4, 1.7, 2.0, 1.4, 2.15, 2.4, 0x2b2d31);               // панель
        m.box(0.2, 2.15, 2.0, 1.05, 2.45, 2.1, BLACK);
        m.disc(0.8, 2.32, 1.995, 0.12, 2, 12, 0xe8e8e0);
        m.disc(0.45, 2.32, 1.995, 0.08, 2, 10, 0xe8e8e0);
        m.box(0.2, 2.2, 1.99, 0.27, 2.27, 2.0, 0xd03030);
        m.box(-0.3, 2.0, 1.96, 0.3, 2.1, 2.0, BLACK);
        m.tube(0.6, 1.95, 1.75, 0.6, 1.75, 2.0, 0.04, 0.04, 6, DARK);
        for (double x : new double[] {0.9, 0.6, 0.3}) m.box(x - 0.07, 1.2, 1.9, x + 0.07, 1.45, 1.98, 0x222428);
        m.box(-0.2, 1.2, 1.0, 0.2, 1.5, 2.0, 0x3a3c42);
        m.tube(0.05, 1.5, 1.4, 0.05, 2.0, 1.5, 0.03, 0.03, 6, DARK);   // два рычага КПП
        m.box(0.0, 2.0, 1.45, 0.1, 2.1, 1.55, BLACK);
        m.tube(-0.1, 1.5, 1.6, -0.1, 1.9, 1.65, 0.025, 0.025, 6, DARK);
        m.box(-0.15, 1.9, 1.6, -0.05, 1.98, 1.7, 0xd03030);
        m.box(-0.2, 3.3, 2.38, 0.2, 3.45, 2.42, BLACK);                // зеркало
        m.box(-1.4, 3.68, 0.75, 1.4, 3.7, 2.35, 0xcfcdc4);
        m.box(0.2, 3.5, 2.3, 1.3, 3.65, 2.4, 0x8a8880);
        return m;
    }

    // ---- прицепы ----

    static Mesh trailerFrame() {
        Mesh m = new Mesh();
        m.box(-1.3, 1.0, -9.2, 1.3, 1.25, 0.8, DARK);
        m.box(-1.4, 0.7, -9.3, 1.4, 0.95, -9.2, 0x44474d);
        m.box(-0.5, 0.95, -0.1, 0.5, 1.0, 0.7, 0x222428);              // плита шкворня
        for (double s : new double[] {-1, 1}) {
            m.box(s * 1.0, 0.3, -3.2, s * 0.9, 1.0, -3.1, DARK);       // опоры
            m.box(s * 1.3, 0.55, -8.7, s * 1.5, 0.62, -6.6, DARK);     // брызговики
        }
        return m;
    }

    static Mesh trailerTail() {
        Mesh m = new Mesh();
        both(m, 0.9, 0.75, -9.33, 1.3, 0.9, -9.27, TAIL);
        return m;
    }

    static Mesh trailerSignal(boolean left) {
        Mesh m = new Mesh();
        double s = left ? 1 : -1;
        m.box(s * 0.5, 0.75, -9.33, s * 0.85, 0.9, -9.27, AMBER);
        return m;
    }

    static Mesh trailerBody(Models.Trailer type, String material) {
        Mesh m = new Mesh();
        int color = tint(type.color() & 0xffffff, material);
        switch (type.id()) {
            case "timber" -> {
                int[][] rows = {{4}, {3}, {4}, {3}, {2}};
                double[] ys = {1.62, 2.26, 2.9, 3.54, 4.18};
                for (int row = 0; row < rows.length; row++) {
                    int count = rows[row][0];
                    for (int i = 0; i < count; i++) {
                        double x = (i - (count - 1) / 2.0) * 0.74;
                        double zFrom = -9.0 + ((row + i) % 3) * 0.2, zTo = 0.6 - ((row * 2 + i) % 3) * 0.2;
                        m.tube(x, ys[row], zFrom, x, ys[row], zTo, 0.37, 0.37, 8, 0x7a5530);
                        m.disc(x, ys[row], zTo + 0.005, 0.36, 2, 8, 0xa57a45);
                        m.disc(x, ys[row], zFrom - 0.005, 0.36, 2, 8, 0xa57a45);
                    }
                }
                for (double z : new double[] {-8.4, -5.6, -2.8, 0.0}) {
                    for (double s : new double[] {-1, 1}) m.box(s * 1.5, 1.25, z - 0.06, s * 1.4, 4.6, z + 0.06, color);
                    m.box(-1.5, 1.25, z - 0.08, 1.5, 1.35, z + 0.08, color);
                }
            }
            case "tent" -> {
                m.box(-1.5, 1.25, -9.2, 1.5, 4.9, 0.8, color);
                m.box(-1.5, 4.9, -9.2, 1.5, 5.0, 0.8, tint(0x8aaad8, material));
                for (double z = -9.0; z < 0.8; z += 2.0) m.box(-1.52, 1.25, z, 1.52, 4.9, z + 0.12, tint(0x2c4f80, material));
                m.box(-0.02, 1.3, -9.24, 0.02, 4.8, -9.2, BLACK);
            }
            case "bulk" -> {
                m.box(-1.5, 1.25, -9.2, 1.5, 1.5, 0.8, color);
                for (double s : new double[] {-1, 1}) m.box(s * 1.5, 1.25, -9.2, s * 1.4, 4.6, 0.8, color);
                m.box(-1.5, 1.25, -9.2, 1.5, 4.6, -9.1, color);
                m.box(-1.5, 1.25, 0.7, 1.5, 4.6, 0.8, color);
                m.box(-1.4, 1.5, -9.1, 1.4, 4.0, 0.7, 0x8a7a5a);       // груз
                m.box(-1.0, 4.0, -8.4, 1.0, 4.9, -0.5, 0x8a7a5a);
                for (double z = -9.0; z < 0.8; z += 2.4) {
                    for (double s : new double[] {-1, 1}) m.box(s * 1.55, 1.25, z, s * 1.4, 4.7, z + 0.15, DARK);
                }
                m.box(-1.55, 4.6, -9.2, 1.55, 4.7, 0.8, DARK);
            }
            default -> {
                m.tube(0, 3.35, -9.0, 0, 3.35, 0.6, 1.5, 1.5, 16, color);
                m.disc(0, 3.35, 0.61, 1.5, 2, 16, tint(0x9aa0aa, material));
                m.disc(0, 3.35, -9.01, 1.5, 2, 16, tint(0x9aa0aa, material));
                m.tube(0, 3.35, -5.2, 0, 3.35, -4.8, 1.51, 1.51, 16, 0xc4362c);
                for (double z : new double[] {-8.0, -4.0, 0.0}) m.box(-1.0, 1.25, z, 1.0, 2.1, z + 0.2, DARK);
                m.box(-0.35, 4.85, -5.0, 0.35, 5.0, -4.3, DARK);
                m.box(0.9, 1.3, -9.27, 0.95, 4.8, -9.22, DARK);
                for (double y = 1.6; y < 4.8; y += 0.4) m.box(0.9, y, -9.27, 1.3, y + 0.04, -9.22, DARK);
                m.box(1.25, 1.3, -9.27, 1.3, 4.8, -9.22, DARK);
            }
        }
        return m;
    }

    /** Кэш: меши по ключу. */
    static Mesh cached(String key, java.util.function.Supplier<Mesh> make) {
        return CACHE.computeIfAbsent(key, k -> make.get());
    }
}
