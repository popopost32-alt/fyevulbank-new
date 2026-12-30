package cars.fyevul;

import java.util.HashMap;
import java.util.Map;

/**
 * Формы машин. Снаружи — аккуратные кузова из коробок и наклонных граней, окна глухие (внутри ничего не видно).
 * Салон рисуется только для тех, кто сидит в машине. Система координат: x влево, y вверх, z вперёд,
 * начало — центр низа машины; у прицепа — шкворень.
 */
final class CarModels {
    private CarModels() {}

    // Тона для умножения на текстуры (текстуры светлые или серые).
    static final int WHITE = 0xffffff, STEEL = 0xb4b8c0, BLACKISH = 0x6a6a6e, DASH = 0x5a5c62, CARD = 0x74777f,
        SEAT = 0x8a6f52, SEAT_TRUCK = 0x56677f, CARPET_TONE = 0x54565c, LINER = 0xfaf6ea, GLASS_TINT = 0xffffff,
        HEAD = 0xfff4c0, TAIL = 0xd01818, AMBER = 0xff9a1a, REVERSE = 0xf0f0f0, RIM = 0xd6dae0, ORANGE = 0xff8a00, LINING = 0xf4f0e4;

    private static final Map<String, Mesh> CACHE = new HashMap<>();

    static final class Spec {
        /** Колёса: {x, z}. */
        final double[][] wheels;
        final double radius, width;
        /** Руль, циферблаты (в системе машины). */
        final double[] wheelAt, speedAt, fuelAt;
        final double[][] wipers;
        final double wiperLength, wheelTilt, windshieldTilt;
        /** Где стоят ноги сидящего (y — пол под ним, z — вдоль машины) и длина рулевой колонки. */
        final double seatY, seatZ, column;

        Spec(double[][] wheels, double radius, double width, double[] wheelAt, double[] speedAt, double[] fuelAt,
             double[][] wipers, double wiperLength, double wheelTilt, double windshieldTilt,
             double seatY, double seatZ, double column) {
            this.seatY = seatY;
            this.seatZ = seatZ;
            this.column = column;
            this.wheels = wheels;
            this.radius = radius;
            this.width = width;
            this.wheelAt = wheelAt;
            this.speedAt = speedAt;
            this.fuelAt = fuelAt;
            this.wipers = wipers;
            this.wiperLength = wiperLength;
            this.wheelTilt = wheelTilt;
            this.windshieldTilt = windshieldTilt;
        }
    }

    static final Spec TRUCK = new Spec(
        new double[][] {{1.2, 1.7}, {-1.2, 1.7}, {1.2, -0.8}, {-1.2, -0.8}, {1.2, -2.0}, {-1.2, -2.0}}, 0.55, 0.4,
        new double[] {0.6, 2.3, 1.75}, new double[] {0.85, 2.36, 2.04}, new double[] {0.35, 2.36, 2.04},
        new double[][] {{0.95, 2.43, 2.43}, {-0.1, 2.43, 2.43}}, 1.2, 35, 6, 0.98, 1.25, 0.3);
    static final double[][] TRAILER_WHEELS = {{1.25, -7.0}, {-1.25, -7.0}, {1.25, -8.3}, {-1.25, -8.3}};
    static final double TRAILER_RADIUS = 0.5, TRAILER_WIDTH = 0.35, KINGPIN = -1.0;

    private static final Map<String, Spec> SPECS = new HashMap<>();

    static Spec spec(Models.Model model) {
        if (model.truck()) return TRUCK;
        return SPECS.computeIfAbsent(model.id(), id -> CarStyles.spec(CarStyles.of(model)));
    }

    /** Оформление грузовика: обтекатель, решётка, трубы, козырёк, цветная полоса. */
    static final class TS {
        int fairing = 1, grille = 0, stacks = 1, accent = 0;
        boolean visor = true, lamps = true, bumperPaint;
    }

    private static final Map<String, TS> TRUCKS = new HashMap<>();

    private static void truck(String id, int fairing, int grille, int stacks, int accent, boolean visor, boolean lamps, boolean bumperPaint) {
        TS ts = new TS();
        ts.fairing = fairing; ts.grille = grille; ts.stacks = stacks; ts.accent = accent;
        ts.visor = visor; ts.lamps = lamps; ts.bumperPaint = bumperPaint;
        TRUCKS.put(id, ts);
    }

    static {
        truck("kamaz5490", 1, 3, 1, 0xf0f0f0, true, true, false);
        truck("maz6430", 1, 0, 2, 0xf0f0f0, true, false, true);
        truck("volvofh", 2, 1, 0, 0, false, false, true);
        truck("scaniar", 2, 2, 1, 0xd8d8d8, true, true, false);
        truck("actros", 1, 5, 0, 0, false, true, true);
        truck("mantgx", 2, 4, 2, 0xc42a2a, false, false, false);
    }

    static TS ts(Models.Model model) { return TRUCKS.getOrDefault(model.id(), new TS()); }

    static Mesh carBody(Models.Model model, int paint) { return CarStyles.body(CarStyles.of(model), paint).scale(CarStyles.SY, CarStyles.SZ); }
    static Mesh carHead(Models.Model model) { return CarStyles.head(CarStyles.of(model)).scale(CarStyles.SY, CarStyles.SZ); }
    static Mesh carTail(Models.Model model) { return CarStyles.tail(CarStyles.of(model)).scale(CarStyles.SY, CarStyles.SZ); }
    static Mesh carSignal(Models.Model model, boolean left) { return CarStyles.signal(CarStyles.of(model), left).scale(CarStyles.SY, CarStyles.SZ); }
    static Mesh carLining(Models.Model model) { return CarStyles.lining(CarStyles.of(model)).scale(CarStyles.SY, CarStyles.SZ); }
    static Mesh carInterior(Models.Model model) { return carInterior(CarStyles.of(model)); }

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

    private static void both(Mesh m, int mat, int color, double x0, double y0, double z0, double x1, double y1, double z1) {
        m.box(x0, y0, z0, x1, y1, z1, mat, color);
        m.box(-x0, y0, z0, -x1, y1, z1, mat, color);
    }

    // ---- детали, общие для всех ----

    static Mesh wheel(double r, double w) {
        Mesh m = new Mesh();
        m.tube(-w / 2, 0, 0, w / 2, 0, 0, r, r, 14, Mesh.TIRE, WHITE);
        m.disc(-w / 2, 0, 0, r, 0, -1, 14, Mesh.TIRE, 0xc0c0c0);
        m.disc(w / 2, 0, 0, r, 0, 1, 14, Mesh.TIRE, 0xc0c0c0);
        for (int side : new int[] {-1, 1}) {
            double x = side * (w / 2 + 0.004);
            m.disc(x, 0, 0, r * 0.62, 0, side, 14, Mesh.CHROME, RIM);
            m.disc(x + side * 0.004, 0, 0, r * 0.22, 0, side, 8, Mesh.DARK, 0x808080);
            for (int i = 0; i < 5; i++) {
                double a = Math.PI * 2 * i / 5;
                m.box(x, Math.sin(a) * r * 0.42 - 0.02, Math.cos(a) * r * 0.42 - 0.02, x + side * 0.012,
                    Math.sin(a) * r * 0.42 + 0.02, Math.cos(a) * r * 0.42 + 0.02, Mesh.DARK, 0x606060);
            }
        }
        return m;
    }

    static Mesh wiper(double length) {
        Mesh m = new Mesh();
        m.box(-length, 0, 0, 0, 0.035, 0.02, Mesh.DARK, 0x404040);
        m.box(-length * 0.95, -0.012, -0.005, -length * 0.05, 0.012, 0.015, Mesh.DARK, 0x303030);
        m.box(-0.03, -0.03, -0.01, 0.03, 0.06, 0.04, Mesh.CHROME, 0x909090);
        return m;
    }

    static Mesh needle(double length) {
        Mesh m = new Mesh();
        m.box(-0.006, 0, -0.012, 0.006, length, 0.0, Mesh.DARK, 0xff2020);
        return m;
    }

    /** Руль: кольцо в плоскости x-y с центром в начале координат. */
    static Mesh steering(double radius) {
        Mesh m = new Mesh();
        int n = 16;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n;
            m.tube(Math.cos(a) * radius, Math.sin(a) * radius, 0, Math.cos(b) * radius, Math.sin(b) * radius, 0,
                0.03, 0.03, 6, Mesh.PLASTIC, 0x303034);
        }
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * (0.5 + i * 2 / 3.0);
            m.tube(0, 0, 0, Math.cos(a) * radius, Math.sin(a) * radius, 0, 0.02, 0.02, 4, Mesh.PLASTIC, 0x303034);
        }
        m.box(-0.06, -0.06, -0.04, 0.06, 0.06, 0.03, Mesh.PLASTIC, 0x303034);
        m.box(-0.035, -0.035, -0.045, 0.035, 0.035, -0.04, Mesh.CHROME, 0xd0d0d0);
        return m;
    }

    /** Рулевая колонка: труба вдоль +z из точки руля (в системе наклонённого руля) и чёрный кожух на конце. */
    static Mesh column(double length, double radius) {
        Mesh m = new Mesh();
        m.tube(0, 0, 0.04, 0, 0, length, radius, radius, 8, Mesh.PLASTIC, 0x303034);
        m.box(-radius * 2.2, -radius * 2.2, length - 0.06, radius * 2.2, radius * 2.2, length, Mesh.PLASTIC, 0x303034);
        return m;
    }

    // ---- легковая «Девятка» ----

    static Mesh carInterior(CarStyles.Style st) {
        double k = CarStyles.squash(st);
        Mesh m = new Mesh();
        int F = Mesh.FABRIC, PL = Mesh.PLASTIC;
        m.box(-1.2, 0.08, -2.2, 1.2, 0.13, 1.0, Mesh.CARPET, CARPET_TONE);                  // пол
        m.box(-0.24, 0.13, -1.0, 0.24, 0.34, 0.9, Mesh.CARPET, CARPET_TONE);                  // тоннель
        for (int s : new int[] {-1, 1}) {
            m.box(s * 1.12, 0.13, -2.1, s * 1.2, 1.0, 0.97, PL, CARD);                       // двери
            m.box(s * 1.0, 0.68, -0.4, s * 1.12, 0.78, 0.6, PL, 0x62656c);                    // подлокотник
            m.box(s * 1.08, 0.82, 0.55, s * 1.12, 0.9, 0.8, Mesh.CHROME, 0xc0c0c0);            // ручка
            m.box(s * 1.08, 0.84, -0.1, s * 1.12, 0.88, 0.1, Mesh.CHROME, 0xc0c0c0);           // стеклоподъёмник
            m.box(s * 1.1, 0.3, -0.4, s * 1.14, 0.55, 0.5, Mesh.GRILLE, 0x909090);           // динамик
        }
        // передние кресла
        for (double x : new double[] {0.6, -0.6}) {
            m.box(x - 0.36, 0.12, -0.35, x + 0.36, 0.42, 0.5, F, SEAT);                       // основание
            m.box(x - 0.31, 0.42, -0.3, x + 0.31, 0.52, 0.5, F, SEAT);                        // подушка
            m.box(x - 0.36, 0.42, -0.3, x - 0.31, 0.58, 0.5, F, 0x75593f);                    // валики
            m.box(x + 0.31, 0.42, -0.3, x + 0.36, 0.58, 0.5, F, 0x75593f);
            m.hex(F, SEAT, new double[][] {{x - 0.34, 0.5, -0.52}, {x + 0.34, 0.5, -0.52}, {x - 0.3, 1.42, -0.8},
                {x + 0.3, 1.42, -0.8}, {x - 0.34, 0.5, -0.28}, {x + 0.34, 0.5, -0.28}, {x - 0.3, 1.42, -0.66},
                {x + 0.3, 1.42, -0.66}});                                                      // спинка
            m.tube(x - 0.12, 1.4, -0.74, x - 0.12, 1.58, -0.77, 0.02, 0.02, 5, Mesh.CHROME, 0xb0b0b0);
            m.tube(x + 0.12, 1.4, -0.74, x + 0.12, 1.58, -0.77, 0.02, 0.02, 5, Mesh.CHROME, 0xb0b0b0);
            m.box(x - 0.17, 1.55, -0.86, x + 0.17, 1.78, -0.74, F, SEAT);                     // подголовник
            m.box(x - 0.3, 0.1, -0.2, x + 0.3, 0.14, 0.4, Mesh.DARK, 0x707070);              // рельсы
        }
        if (st.cb < -1.4) {
            // задний диван
            m.box(-1.15, 0.12, -1.75, 1.15, 0.42, -0.95, F, SEAT);
            m.box(-1.15, 0.42, -1.7, 1.15, 0.5, -0.95, F, SEAT);
            m.hex(F, SEAT, new double[][] {{-1.15, 0.5, -1.98}, {1.15, 0.5, -1.98}, {-1.15, 1.45, -2.1}, {1.15, 1.45, -2.1},
                {-1.15, 0.5, -1.78}, {1.15, 0.5, -1.78}, {-1.15, 1.45, -1.92}, {1.15, 1.45, -1.92}});
            for (double x : new double[] {-0.8, 0, 0.8}) m.box(x - 0.17, 1.45, -2.05, x + 0.17, 1.62, -1.93, F, SEAT);
            m.box(-1.2, 0.95, -2.18, 1.2, 1.0, -1.8, PL, BLACKISH);                                // полка
        }
        // панель приборов
        m.hex(PL, DASH, new double[][] {{-1.2, 0.55, 0.9}, {1.2, 0.55, 0.9}, {-1.2, 0.98, 0.9}, {1.2, 0.98, 0.9},
            {-1.2, 0.55, 1.0}, {1.2, 0.55, 1.0}, {-1.2, 1.02, 1.0}, {1.2, 1.02, 1.0}});         // верх под лобовым
        m.hex(PL, DASH, new double[][] {{-1.2, 0.6, 0.58}, {1.2, 0.6, 0.58}, {-1.2, 0.98, 0.58}, {1.2, 0.98, 0.58},
            {-1.2, 0.6, 0.9}, {1.2, 0.6, 0.9}, {-1.2, 0.98, 0.9}, {1.2, 0.98, 0.9}});          // лицевая часть
        m.box(-1.2, 0.13, 0.7, 1.2, 0.6, 0.95, PL, 0x45474c);                                  // колени
        m.box(0.25, 0.98, 0.62, 1.05, 1.2, 0.9, PL, 0x28292d);                                 // козырёк щитка
        m.box(0.28, 1.04, 0.615, 0.33, 1.1, 0.62, Mesh.LENS, 0x20d040);                        // контрольки
        m.box(0.34, 1.04, 0.615, 0.39, 1.1, 0.62, Mesh.LENS, 0xe03030);
        m.box(0.97, 1.04, 0.615, 1.02, 1.1, 0.62, Mesh.LENS, 0xffa020);
        for (int s : new int[] {-1, 1}) m.box(s * 0.95 - 0.15, 0.82, 0.575, s * 0.95 + 0.15, 0.9, 0.59, Mesh.GRILLE, 0x909090);
        m.box(-0.3, 0.74, 0.56, 0.3, 0.92, 0.58, PL, 0x202124);                                // магнитола
        for (int i = 0; i < 3; i++) m.box(-0.22 + i * 0.2, 0.76, 0.55, -0.16 + i * 0.2, 0.8, 0.56, Mesh.CHROME, 0xb0b0b0);
        m.box(-1.2, 0.64, 0.56, -0.4, 0.88, 0.585, PL, 0x45474c);                              // бардачок
        m.box(-0.04, 0.9, 0.55, 0.04, 0.95, 0.575, Mesh.LENS, 0xe03030);                       // аварийка
        // рулевая колонка, педали, рычаги
        for (double x : new double[] {0.86, 0.6, 0.34}) {
            m.box(x - 0.06, 0.13, 0.62, x + 0.06, 0.28, 0.66, Mesh.DARK, 0x404040);
            m.box(x - 0.045, 0.22, 0.6, x + 0.045, 0.34, 0.62, Mesh.DARK, 0x404040);
        }
        m.tube(0, 0.34, 0.1, 0, 0.64, 0.14, 0.025, 0.025, 6, Mesh.CHROME, 0x909090);          // рычаг КПП
        m.tube(0, 0.34, 0.1, 0, 0.42, 0.1, 0.09, 0.05, 8, F, 0x303034);
        m.box(-0.05, 0.62, 0.09, 0.05, 0.72, 0.19, PL, 0x202124);
        m.box(0.14, 0.34, -0.2, 0.2, 0.5, 0.5, PL, 0x303034);                                  // ручник
        m.box(0.12, 0.5, 0.28, 0.22, 0.54, 0.5, PL, 0x202124);
        // зеркало, козырьки, потолок
        m.box(-0.18, 1.7, 0.58, 0.18, 1.82, 0.64, PL, 0x28292d);
        m.box(-0.02, 1.8, 0.6, 0.02, 1.9, 0.62, Mesh.DARK, 0x606060);
        m.box(-1.2, 1.86, -1.55, 1.2, 1.9, 0.38, F, LINER);
        m.box(0.2, 1.83, 0.44, 1.2, 1.88, 0.55, F, 0x9a968c);
        m.box(-1.2, 1.83, 0.44, -0.2, 1.88, 0.55, F, 0x9a968c);
        m.box(-0.1, 1.84, -0.2, 0.1, 1.86, 0.1, Mesh.LENS, 0xf0eee0);                         // плафон
        if (st.cb != -2.2 || st.rearInset != 0) m.warpRear(-2.2, st.cb + st.rearInset, -0.9);                                      // задняя часть салона по длине кабины
        m.squash(0.3, k);                                                                      // пол салона стоит на днище кузова
        m.clampRear(new Mesh.Frust(st.hood, st.roof, st.cw0, st.cw1, st.cb, 1.0, st.tb, st.tf), 0.05);   // сиденья не торчат из заднего окна
        m.scale(CarStyles.SY, CarStyles.SZ);
        Spec spec = CarStyles.spec(st);
        m.dial(spec.speedAt[0], spec.speedAt[1], spec.speedAt[2], 0.09, -1, 14, 0xffffff);                // спидометр
        m.dial(spec.fuelAt[0], spec.fuelAt[1], spec.fuelAt[2], 0.065, -1, 12, 0xffffff);                  // топливо
        return m;
    }

    // ---- грузовик «Зубр 53» ----

    private static final Mesh.Frust CAB = new Mesh.Frust(2.35, 3.75, 1.45, 1.38, 0.6, 2.4, 0.7, 2.25);

    private static final double[][] TRUCK_SIDE = {{0.52, 0.97, 0.1, 0.9}, {0.1, 0.4, 0.25, 0.8}},
        TRUCK_FRONT = {{-0.94, 0.94, 0.07, 0.93}};

    static Mesh truckLining() {
        Mesh m = new Mesh();
        m.cabin(CAB, Mesh.FABRIC, LINING, TRUCK_SIDE, TRUCK_FRONT, new double[][] {}, -0.02, true);
        return m;
    }

    static Mesh truckBody(Models.Model model, int paint) {
        TS ts = ts(model);
        Mesh m = new Mesh();
        int P = Mesh.PAINT;
        m.box(-1.25, 0.8, -2.5, 1.25, 1.15, 2.5, Mesh.DARK, 0x909090);                        // рама
        m.box(-1.45, 1.15, 0.6, 1.45, 1.2, 2.5, P, paint);                                    // пол кабины
        for (int s : new int[] {-1, 1}) m.box(s * 1.36, 1.15, 0.6, s * 1.45, 2.35, 2.5, P, paint); // двери
        m.box(-1.45, 1.15, 0.6, 1.45, 2.35, 0.74, P, paint);                                  // задняя стенка
        m.box(-1.45, 1.15, 2.4, 1.45, 2.35, 2.5, P, paint);                                   // передняя стенка
        m.cabin(CAB, P, paint, TRUCK_SIDE, TRUCK_FRONT, new double[][] {});                    // стенки кабины с проёмами
        m.endWindow(CAB, 1, TRUCK_FRONT[0][0], TRUCK_FRONT[0][1], TRUCK_FRONT[0][2], TRUCK_FRONT[0][3], Mesh.GLASS, WHITE);
        for (int s : new int[] {-1, 1}) {
            for (double[] w : TRUCK_SIDE) m.sideWindow(CAB, s, w[0], w[1], w[2], w[3], Mesh.GLASS, WHITE);
        }
        m.box(-1.42, 3.75, 0.65, 1.42, 3.9, 2.4, P, paint);                                   // крыша
        if (ts.fairing == 1) {
            m.hex(P, paint, new double[][] {{-1.3, 3.9, 0.7}, {1.3, 3.9, 0.7}, {-1.3, 4.3, 0.7}, {1.3, 4.3, 0.7},
                {-1.3, 3.9, 1.9}, {1.3, 3.9, 1.9}, {-1.3, 3.95, 1.9}, {1.3, 3.95, 1.9}});     // обтекатель
        } else if (ts.fairing == 2) {
            m.hex(P, paint, new double[][] {{-1.38, 3.9, 0.7}, {1.38, 3.9, 0.7}, {-1.38, 4.65, 0.7}, {1.38, 4.65, 0.7},
                {-1.38, 3.9, 2.15}, {1.38, 3.9, 2.15}, {-1.38, 3.98, 2.15}, {1.38, 3.98, 2.15}});   // высокая крыша
            for (int s : new int[] {-1, 1}) m.box(s * 1.38, 3.9, 0.7, s * 1.5, 4.4, 1.7, P, paint);  // боковые дефлекторы
        }
        if (ts.visor) m.box(-1.45, 3.62, 2.25, 1.45, 3.78, 2.55, Mesh.PLASTIC, BLACKISH);     // козырёк
        if (ts.lamps) for (int i = -1; i <= 1; i++) m.box(i * 0.4 - 0.12, 3.78, 2.2, i * 0.4 + 0.12, 3.9, 2.32, Mesh.LENS, 0xffb030);
        for (int s : new int[] {-1, 1}) {
            m.box(s * 1.45, 2.35, 1.25, s * 1.46, 3.5, 1.27, Mesh.DARK, 0x303030);            // щели дверей
            m.box(s * 1.45, 1.2, 1.25, s * 1.46, 2.35, 1.27, Mesh.DARK, 0x303030);
            m.box(s * 1.45, 1.95, 1.4, s * 1.5, 2.05, 1.85, Mesh.CHROME, 0xd0d0d0);           // ручки
            m.box(s * 1.45, 0.95, 1.1, s * 1.78, 1.02, 2.0, Mesh.DARK, 0x808080);             // подножки
            m.box(s * 1.7, 0.95, 1.1, s * 1.78, 1.5, 1.14, Mesh.DARK, 0x808080);
            m.box(s * 1.45, 2.65, 2.2, s * 1.66, 3.3, 2.28, Mesh.PLASTIC, BLACKISH);           // зеркала
            m.box(s * 1.46, 2.9, 2.14, s * 1.6, 2.96, 2.3, Mesh.DARK, 0x606060);
            m.box(s * 1.64, 2.6, 2.18, s * 1.7, 3.35, 2.32, Mesh.CHROME, 0x9a9a9a);
            if (ts.stacks == 1 || ts.stacks == 2 && s == 1) {
                double top = ts.fairing == 2 ? 4.8 : 5.0;
                m.tube(s * 1.3, 1.3, 0.45, s * 1.3, top, 0.45, 0.1, 0.1, 10, Mesh.CHROME, 0xb0b0b0); // трубы
                m.box(s * 1.2, 1.5, 0.4, s * 1.42, 1.56, 0.5, Mesh.DARK, 0x606060);
                m.box(s * 1.2, 3.2, 0.4, s * 1.42, 3.26, 0.5, Mesh.DARK, 0x606060);
                m.tube(s * 1.3, top - 0.01, 0.45, s * 1.3, top, 0.45, 0.13, 0.13, 10, Mesh.DARK, 0x404040);
            }
            if (ts.accent != 0) {
                m.box(s * 1.452, 1.2, 0.76, s * 1.462, 1.38, 2.38, Mesh.PAINT, ts.accent);       // цветная полоса по низу двери
                m.box(s * 1.45, 0.9, 0.6, s * 1.5, 1.15, 2.4, Mesh.PAINT, ts.accent);            // порог
            }
            m.tube(s * 1.5, 0.75, -0.15, s * 1.5, 0.75, 0.55, 0.3, 0.3, 10, Mesh.CHROME, 0xa0a4ac); // баки
            m.disc(s * 1.5, 0.75, 0.55, 0.3, 2, 1, 10, Mesh.CHROME, 0x808890);
            m.box(s * 1.22, 0.55, 0.0, s * 1.5, 0.6, 0.06, Mesh.DARK, 0x606060);
            m.box(s * 1.0, 1.17, -2.45, s * 1.5, 1.24, -1.35, Mesh.DARK, 0x808080);            // крылья задних колёс
            m.box(s * 1.0, 1.17, -1.5, s * 1.5, 1.24, -0.25, Mesh.DARK, 0x808080);
            m.box(s * 1.25, 0.15, -2.52, s * 1.5, 0.7, -2.5, Mesh.PLASTIC, BLACKISH);          // брызговики
        }
        // передок
        m.box(-1.5, 0.85, 2.3, 1.5, 1.22, 2.55, ts.bumperPaint ? Mesh.PAINT : Mesh.PLASTIC, ts.bumperPaint ? paint : BLACKISH); // бампер
        m.box(-1.5, 1.12, 2.5, 1.5, 1.18, 2.58, Mesh.CHROME, 0xc0c0c0);
        m.box(-0.95, 1.3, 2.5, 0.95, 2.1, 2.56, Mesh.GRILLE, WHITE);                           // радиатор
        m.box(-1.0, 2.1, 2.5, 1.0, 2.16, 2.58, Mesh.CHROME, 0xd0d0d0);
        m.box(-1.0, 1.24, 2.5, -0.95, 2.1, 2.58, Mesh.CHROME, 0xd0d0d0);
        m.box(0.95, 1.24, 2.5, 1.0, 2.1, 2.58, Mesh.CHROME, 0xd0d0d0);
        m.box(-0.2, 2.2, 2.5, 0.2, 2.36, 2.56, Mesh.CHROME, 0xe0e0e0);
        switch (ts.grille) {
            case 1 -> {          // диагональная перемычка и круглый знак
                m.box(-0.95, 1.66, 2.56, 0.95, 1.76, 2.6, Mesh.CHROME, 0xd8d8d8);
                m.disc(0, 1.71, 2.61, 0.17, 2, 1, 12, Mesh.CHROME, 0xe8e8e8);
            }
            case 2 -> {          // частые хромированные планки
                for (int i = 0; i < 5; i++) m.box(-0.95, 1.38 + i * 0.15, 2.56, 0.95, 1.42 + i * 0.15, 2.6, Mesh.CHROME, 0xd0d0d0);
            }
            case 3 -> {          // широкая сетка с вертикальной стойкой
                m.box(-0.05, 1.3, 2.56, 0.05, 2.1, 2.6, Mesh.CHROME, 0xd0d0d0);
                m.box(-0.35, 1.9, 2.56, 0.35, 2.05, 2.62, Mesh.PLASTIC, 0x2f66b8);
                for (int s : new int[] {-1, 1}) m.box(s * 0.5, 1.3, 2.56, s * 0.52, 2.1, 2.59, Mesh.CHROME, 0xc0c0c0);
            }
            case 4 -> {          // три толстые перемычки и овальный знак
                for (int i = 0; i < 3; i++) m.box(-0.95, 1.5 + i * 0.22, 2.56, 0.95, 1.6 + i * 0.22, 2.61, Mesh.CHROME, 0xd8d8d8);
                m.box(-0.3, 1.68, 2.61, 0.3, 1.86, 2.65, Mesh.LENS, 0xe8e8e0);
            }
            case 5 -> {          // жалюзи и звезда
                for (int i = -4; i <= 4; i++) m.box(i * 0.2 - 0.02, 1.3, 2.56, i * 0.2 + 0.02, 2.1, 2.6, Mesh.CHROME, 0xc8c8c8);
                m.disc(0, 1.9, 2.61, 0.22, 2, 1, 12, Mesh.CHROME, 0xe8e8e8);
            }
            default -> { }
        }
        for (int s : new int[] {-1, 1}) {
            m.box(s * 0.95, 1.3, 2.5, s * 1.45, 1.9, 2.53, Mesh.DARK, 0x606060);               // гнёзда фар и поворотников
            m.box(s * 1.0, 0.9, 2.55, s * 1.4, 1.05, 2.6, Mesh.LENS, 0xfff8e0);                // противотуманки
        }
        m.box(-0.5, 0.9, 2.55, 0.5, 1.08, 2.58, Mesh.PLATE, WHITE);
        // кормовая часть тягача и седло
        m.box(-1.0, 1.15, -1.7, 1.0, 1.3, 0.4, Mesh.DARK, 0x707070);
        m.box(-0.12, 1.3, -1.0, 0.12, 1.34, 0.4, Mesh.DARK, 0x404040);                         // паз седла
        m.box(-0.1, 1.3, -1.1, 0.1, 1.42, -0.9, Mesh.CHROME, 0xd0d0d0);                        // шкворень
        m.box(-1.3, 0.9, -2.5, 1.3, 1.15, -2.45, Mesh.PLASTIC, BLACKISH);
        for (int i = 0; i < 3; i++) m.box(-1.2, 1.3 + i * 0.12, 0.55, 1.2, 1.34 + i * 0.12, 0.6, Mesh.CHROME, 0xb0b0b0);
        m.box(-1.25, 0.78, -2.5, 1.25, 0.8, 2.5, Mesh.DARK, 0x808080);
        return m;
    }

    static Mesh truckHead() {
        Mesh m = new Mesh();
        both(m, Mesh.LENS, HEAD, 1.0, 1.4, 2.5, 1.42, 1.8, 2.57);
        return m;
    }

    static Mesh truckTail() {
        Mesh m = new Mesh();
        both(m, Mesh.LENS, TAIL, 0.9, 0.85, -2.58, 1.2, 1.05, -2.5);
        return m;
    }

    static Mesh truckSignal(boolean left) {
        Mesh m = new Mesh();
        double s = left ? 1 : -1;
        m.box(s * 0.62, 1.45, 2.5, s * 0.95, 1.75, 2.57, Mesh.LENS, AMBER);
        m.box(s * 0.5, 0.85, -2.58, s * 0.85, 1.05, -2.5, Mesh.LENS, AMBER);
        return m;
    }

    static Mesh truckInterior() {
        Mesh m = new Mesh();
        int F = Mesh.FABRIC, PL = Mesh.PLASTIC;
        m.box(-1.36, 1.19, 0.74, 1.36, 1.22, 2.4, Mesh.CARPET, 0x303236);                         // пол
        m.box(-0.45, 1.2, 0.9, 0.45, 1.85, 2.3, PL, 0x45474c);                                 // капот двигателя между сиденьями
        m.box(-0.4, 1.85, 0.95, 0.4, 1.9, 2.25, PL, 0x303034);
        for (int s : new int[] {-1, 1}) {
            m.box(s * 1.33, 1.2, 0.74, s * 1.36, 2.35, 2.35, PL, CARD);                        // двери
            m.box(s * 1.2, 1.78, 1.25, s * 1.36, 1.88, 2.1, PL, 0x62656c);                     // подлокотник
            m.box(s * 1.32, 1.95, 1.4, s * 1.36, 2.02, 1.85, Mesh.CHROME, 0xc0c0c0);
            m.box(s * 1.32, 2.2, 1.5, s * 1.36, 2.26, 1.62, Mesh.CHROME, 0xc0c0c0);
            m.box(s * 1.32, 1.3, 1.2, s * 1.38, 1.7, 2.2, F, 0x4a4d54);                        // карман
            m.box(s * 1.2, 2.35, 0.74, s * 1.45, 3.7, 0.84, F, LINING);                     // обивка у спальника
            m.box(s * 1.36, 2.35, 1.2, s * 1.42, 3.7, 1.3, F, LINING);
        }
        for (double x : new double[] {0.6, -0.6}) {
            m.box(x - 0.4, 1.2, 1.0, x + 0.4, 1.5, 1.72, F, SEAT_TRUCK);
            m.box(x - 0.35, 1.5, 1.05, x + 0.35, 1.6, 1.72, F, SEAT_TRUCK);
            m.hex(F, SEAT_TRUCK, new double[][] {{x - 0.38, 1.58, 0.98}, {x + 0.38, 1.58, 0.98}, {x - 0.34, 2.7, 0.8},
                {x + 0.34, 2.7, 0.8}, {x - 0.38, 1.58, 1.14}, {x + 0.38, 1.58, 1.14}, {x - 0.34, 2.7, 0.96},
                {x + 0.34, 2.7, 0.96}});
            m.box(x - 0.2, 2.68, 0.76, x + 0.2, 2.95, 0.9, F, SEAT_TRUCK);
            m.box(x - 0.4, 1.17, 1.0, x + 0.4, 1.22, 1.72, Mesh.DARK, 0x707070);
        }
        m.box(-1.36, 1.95, 0.74, 1.36, 2.1, 0.98, F, 0x5a6f8a);                                // спальник
        m.box(-1.36, 2.1, 0.74, 1.36, 2.4, 0.78, F, 0x5a6f8a);
        for (int s : new int[] {-1, 1}) m.box(s * 0.68 - 0.64, 3.0, 0.74, s * 0.68 + 0.64, 3.6, 1.3, PL, 0x6a6d75); // шкафчики
        // панель
        m.hex(PL, DASH, new double[][] {{-1.4, 1.62, 1.96}, {1.4, 1.62, 1.96}, {-1.4, 2.2, 1.96}, {1.4, 2.2, 1.96},
            {-1.4, 1.62, 2.4}, {1.4, 1.62, 2.4}, {-1.4, 2.28, 2.4}, {1.4, 2.28, 2.4}});
        m.box(-1.4, 1.2, 2.0, 1.4, 1.62, 2.4, PL, 0x45474c);
        m.box(0.1, 2.2, 1.98, 1.1, 2.55, 2.12, PL, 0x28292d);                                  // щиток приборов
        m.dial(0.85, 2.36, 1.979, 0.13, -1, 14, 0xffffff);                                     // спидометр
        m.dial(0.35, 2.36, 1.979, 0.1, -1, 12, 0xffffff);                                      // топливо
        for (int i = 0; i < 3; i++) m.dial(0.2 + i * 0.3, 2.14, 1.975, 0.05, -1, 8, 0xe8e8e0);
        m.box(0.12, 2.42, 1.975, 0.2, 2.5, 1.98, Mesh.LENS, 0xe03030);
        for (int i = 0; i < 5; i++) m.box(-0.35 + i * 0.12, 1.98, 1.955, -0.27 + i * 0.12, 2.06, 1.975, Mesh.LENS, i % 2 == 0 ? 0x20d040 : 0xffa020);
        m.box(-0.5, 2.05, 1.955, -0.05, 2.2, 1.97, PL, 0x202124);                              // магнитола
        m.box(-1.3, 1.7, 1.94, -0.6, 2.05, 1.96, Mesh.GRILLE, 0x909090);
        m.box(-0.2, 3.5, 2.28, 0.4, 3.68, 2.4, PL, 0x202124);                                  // рация на потолке
        // рулевая колонка, педали, рычаги
        for (double x : new double[] {0.9, 0.6, 0.3}) {
            m.box(x - 0.08, 1.2, 1.8, x + 0.08, 1.42, 1.88, Mesh.DARK, 0x404040);
            m.box(x - 0.06, 1.3, 1.76, x + 0.06, 1.5, 1.8, Mesh.DARK, 0x404040);
        }
        m.tube(0.1, 1.9, 1.2, 0.1, 2.35, 1.3, 0.03, 0.03, 6, Mesh.CHROME, 0x909090);          // рычаги КПП
        m.tube(0.1, 1.9, 1.2, 0.1, 1.98, 1.2, 0.1, 0.05, 8, F, 0x303034);
        m.box(0.04, 2.33, 1.25, 0.16, 2.45, 1.37, PL, 0x202124);
        m.tube(-0.12, 1.9, 1.5, -0.12, 2.2, 1.55, 0.025, 0.025, 6, Mesh.CHROME, 0x909090);
        m.box(-0.18, 2.18, 1.5, -0.06, 2.26, 1.6, Mesh.LENS, 0xe03030);
        m.box(0.22, 1.9, 1.6, 0.3, 2.1, 1.7, Mesh.LENS, 0xe0c030);                             // кран стояночного тормоза
        // зеркало, потолок, козырьки
        m.box(-0.2, 3.3, 2.28, 0.2, 3.5, 2.34, PL, 0x28292d);
        m.box(-1.4, 3.7, 0.76, 1.4, 3.74, 2.3, F, LINER);
        m.box(0.2, 3.55, 2.22, 1.3, 3.7, 2.32, F, 0x9a968c);
        m.box(-1.3, 3.55, 2.22, -0.2, 3.7, 2.32, F, 0x9a968c);
        m.box(-0.12, 3.68, 1.4, 0.12, 3.7, 1.7, Mesh.LENS, 0xf0eee0);
        return m;
    }

    // ---- прицепы ----

    /** Рама, подвеска, оси, крылья, опоры: всё крепится к раме (лонжероны → кронштейны → рессоры → оси). */
    static Mesh trailerFrame() {
        Mesh m = new Mesh();
        m.box(-1.3, 1.0, -9.2, 1.3, 1.25, 0.8, Mesh.DARK, 0x909090);                           // платформа
        for (int s : new int[] {-1, 1}) m.box(s * 0.5, 0.82, -9.1, s * 0.68, 1.0, 0.5, Mesh.DARK, 0x6a6a6a); // лонжероны
        for (double z : new double[] {-8.9, -7.65, -6.0, -4.5, -3.2, -1.6, 0.0}) {
            m.box(-0.7, 0.84, z - 0.06, 0.7, 1.0, z + 0.06, Mesh.DARK, 0x606060);               // поперечины
        }
        m.box(-0.6, 0.9, -0.3, 0.6, 0.95, 0.75, Mesh.DARK, 0x505050);                           // плита шкворня
        m.box(-0.5, 0.95, -0.1, 0.5, 1.0, 0.7, Mesh.DARK, 0x505050);
        m.tube(0, 0.95, 0.15, 0, 0.7, 0.15, 0.06, 0.06, 6, Mesh.CHROME, 0xc0c0c0);
        // подкатная балка держится на рычагах, рычаги — на подвесках к платформе
        m.box(-1.4, 0.65, -9.32, 1.4, 0.88, -9.2, Mesh.PLASTIC, BLACKISH);
        for (int s : new int[] {-1, 1}) {
            m.box(s * 1.1, 0.68, -9.32, s * 1.2, 0.8, -8.5, Mesh.DARK, 0x606060);
            m.box(s * 1.1, 0.8, -8.6, s * 1.2, 1.0, -8.5, Mesh.DARK, 0x606060);
        }
        // тележка: две оси, рессоры, хомуты, пневмокамеры
        for (double z : new double[] {-7.0, -8.3}) {
            m.tube(-1.15, 0.5, z, 1.15, 0.5, z, 0.09, 0.09, 8, Mesh.DARK, 0x484848);             // ось (вал) между колёсами
            for (int s : new int[] {-1, 1}) {
                m.tube(s * 1.0, 0.5, z, s * 1.2, 0.5, z, 0.17, 0.17, 8, Mesh.CHROME, 0xa8a8a8);  // ступица
                m.box(s * 0.6, 0.38, z - 0.12, s * 0.84, 0.72, z + 0.12, Mesh.DARK, 0x505050);   // хомут оси
                m.tube(s * 0.86, 0.5, z + 0.3, s * 0.99, 0.5, z + 0.3, 0.12, 0.12, 8, Mesh.DARK, 0x606060);
                m.box(s * 0.9, 0.46, z + 0.1, s * 0.94, 0.54, z + 0.3, Mesh.DARK, 0x404040);     // тяга камеры
            }
        }
        for (int s : new int[] {-1, 1}) {
            m.box(s * 0.62, 0.62, -8.62, s * 0.82, 0.72, -6.68, Mesh.DARK, 0x585858);            // рессора
            m.box(s * 0.62, 0.72, -8.62, s * 0.82, 1.0, -8.5, Mesh.DARK, 0x606060);              // кронштейны рамы
            m.box(s * 0.62, 0.72, -6.8, s * 0.82, 1.0, -6.68, Mesh.DARK, 0x606060);
            m.box(s * 0.6, 0.7, -7.72, s * 0.84, 1.0, -7.58, Mesh.DARK, 0x606060);               // шарнир балансира
            // крыло: площадка + борт, на кронштейнах от платформы
            m.box(s * 1.0, 1.04, -8.95, s * 1.56, 1.1, -6.45, Mesh.DARK, 0x808080);
            m.box(s * 1.53, 0.82, -8.95, s * 1.58, 1.1, -6.45, Mesh.DARK, 0x808080);
            for (double z : new double[] {-8.9, -7.7, -6.5}) m.box(s * 1.3, 0.9, z, s * 1.55, 1.04, z + 0.08, Mesh.DARK, 0x707070);
            m.box(s * 1.2, 1.0, -9.0, s * 1.56, 1.1, -8.95, Mesh.DARK, 0x808080);                // планка брызговика
            m.box(s * 1.2, 0.3, -9.0, s * 1.55, 1.0, -8.96, Mesh.PLASTIC, BLACKISH);             // брызговик
            // боковая защита на стойках от платформы
            m.box(s * 1.3, 0.65, -6.0, s * 1.36, 0.8, -0.8, Mesh.DARK, 0x808080);
            for (double z : new double[] {-5.9, -3.4, -0.9}) m.box(s * 1.28, 0.8, z, s * 1.37, 1.0, z + 0.1, Mesh.DARK, 0x808080);
            // опора: лапа, перекладина, домкрат
            m.box(s * 0.9, 0.3, -3.3, s * 1.0, 1.0, -3.1, Mesh.DARK, 0x808080);
            m.box(s * 1.05, 0.28, -3.35, s * 0.85, 0.32, -3.05, Mesh.DARK, 0x606060);
            m.box(s * 0.88, 0.55, -3.5, s * 1.02, 0.65, -2.9, Mesh.DARK, 0x707070);
            // габаритные огни прямо на борту платформы
            for (double z : new double[] {-2.0, -4.5, -6.0}) m.box(s * 1.3, 1.08, z, s * 1.33, 1.2, z + 0.3, Mesh.LENS, ORANGE);
        }
        m.tube(-0.9, 0.72, -3.2, 0.9, 0.72, -3.2, 0.04, 0.04, 6, Mesh.CHROME, 0xa0a0a0);          // вал опор
        m.box(1.0, 0.68, -3.25, 1.3, 0.76, -3.15, Mesh.DARK, 0x606060);                           // рукоятка
        // ресивер тормозов под платформой
        m.tube(0.95, 0.72, -5.6, 0.95, 0.72, -3.9, 0.17, 0.17, 8, Mesh.DARK, 0x58606a);
        for (double z : new double[] {-5.4, -4.1}) m.box(0.75, 0.55, z - 0.04, 1.15, 1.0, z + 0.04, Mesh.DARK, 0x505050);
        return m;
    }

    static Mesh trailerTail() {
        Mesh m = new Mesh();
        both(m, Mesh.LENS, TAIL, 0.9, 0.75, -9.36, 1.3, 0.9, -9.3);
        return m;
    }

    static Mesh trailerSignal(boolean left) {
        Mesh m = new Mesh();
        double s = left ? 1 : -1;
        m.box(s * 0.5, 0.75, -9.36, s * 0.85, 0.9, -9.3, Mesh.LENS, AMBER);
        return m;
    }

    /** Кронштейн борта: соединяет стойку/борт кузова с краем платформы. */
    private static void socket(Mesh m, int s, double z) {
        m.box(s * 1.25, 1.0, z - 0.1, s * 1.55, 1.25, z + 0.1, Mesh.DARK, 0x707070);
    }

    static Mesh trailerBody(Models.Trailer type, String material) {
        Mesh m = new Mesh();
        int color = tint(type.color() & 0xffffff, material);
        switch (type.id()) {
            case "timber" -> {
                int[] rows = {4, 3, 4, 3, 2};
                double[] ys = {1.62, 2.26, 2.9, 3.54, 4.18};
                for (int row = 0; row < rows.length; row++) {
                    for (int i = 0; i < rows[row]; i++) {
                        double x = (i - (rows[row] - 1) / 2.0) * 0.74;
                        double zFrom = -9.0 + ((row + i) % 3) * 0.2, zTo = 0.6 - ((row * 2 + i) % 3) * 0.2;
                        m.tube(x, ys[row], zFrom, x, ys[row], zTo, 0.37, 0.37, 8, Mesh.WOOD, WHITE);
                        m.disc(x, ys[row], zTo + 0.005, 0.36, 2, 1, 8, Mesh.WOOD, 0xd8b078);
                        m.disc(x, ys[row], zFrom - 0.005, 0.36, 2, -1, 8, Mesh.WOOD, 0xd8b078);
                    }
                }
                for (double z : new double[] {-8.4, -5.6, -2.8, 0.0}) {
                    m.box(-1.5, 1.25, z - 0.1, 1.5, 1.4, z + 0.1, Mesh.DARK, 0x808080);          // коник (поперечная опора брёвен)
                    for (int s : new int[] {-1, 1}) {
                        socket(m, s, z);
                        m.box(s * 1.38, 1.25, z - 0.07, s * 1.5, 4.7, z + 0.07, Mesh.DARK, 0x909090); // стойка
                        m.box(s * 1.3, 1.25, z - 0.05, s * 1.5, 1.4, z + 0.05, Mesh.DARK, 0x808080);
                    }
                    m.box(-1.5, 4.6, z - 0.04, 1.5, 4.66, z + 0.04, Mesh.CHROME, 0xa0a0a0);        // стяжка поверх брёвен
                }
                m.box(-1.5, 1.25, -9.2, 1.5, 1.5, -9.1, Mesh.PAINT, color);
                // защитный щит за кабиной
                for (int s : new int[] {-1, 1}) m.box(s * 1.2, 1.25, 0.72, s * 1.4, 4.7, 0.88, Mesh.DARK, 0x808080);
                for (double y : new double[] {1.9, 2.9, 3.9, 4.6}) m.box(-1.4, y, 0.72, 1.4, y + 0.1, 0.88, Mesh.DARK, 0x808080);
                m.box(-1.2, 1.25, 0.72, 1.2, 1.35, 0.88, Mesh.DARK, 0x808080);
            }
            case "tent" -> {
                // нижний алюминиевый борт на платформе, каркас, тент-шторы, крыша с дугами
                m.box(-1.52, 1.25, -9.22, 1.52, 1.45, 0.8, Mesh.DARK, 0xa0a4aa);
                m.box(-1.5, 1.45, -9.2, 1.5, 4.85, 0.8, Mesh.CANVAS, color);
                m.hex(Mesh.CANVAS, tint(0xdfe6f2, material), new double[][] {{-1.5, 4.85, -9.2}, {1.5, 4.85, -9.2},
                    {-1.2, 5.02, -9.2}, {1.2, 5.02, -9.2}, {-1.5, 4.85, 0.8}, {1.5, 4.85, 0.8}, {-1.2, 5.02, 0.8}, {1.2, 5.02, 0.8}});
                for (double z = -9.2; z < 0.8; z += 1.6) {
                    for (int s : new int[] {-1, 1}) {
                        m.box(s * 1.5, 1.45, z, s * 1.57, 4.85, z + 0.1, Mesh.DARK, 0xa0a4aa);      // стойки
                        m.box(s * 1.5, 2.2, z + 0.6, s * 1.54, 4.6, z + 0.7, Mesh.DARK, 0x2a2a2a);  // ремни шторы
                        m.box(s * 1.54, 3.0, z + 0.58, s * 1.57, 3.12, z + 0.72, Mesh.CHROME, 0xc0c0c0); // пряжки
                    }
                    m.box(-1.2, 5.02, z, 1.2, 5.06, z + 0.08, Mesh.DARK, 0xa0a4aa);              // дуги крыши
                }
                for (int s : new int[] {-1, 1}) {
                    m.box(s * 1.48, 4.8, -9.22, s * 1.58, 4.92, 0.82, Mesh.DARK, 0xa0a4aa);       // верхний рельс
                    m.box(s * 1.5, 1.45, -9.26, s * 1.58, 4.92, -9.18, Mesh.DARK, 0xa0a4aa);      // задняя стойка
                    m.box(s * 1.0, 1.5, 0.8, s * 1.1, 4.8, 0.9, Mesh.DARK, 0xa0a4aa);             // передняя стенка
                }
                m.box(-1.5, 1.45, 0.8, 1.5, 4.85, 0.88, Mesh.CANVAS, color);
                for (int s : new int[] {-1, 1}) socket(m, s, -9.1);
                // задние двери
                m.box(-1.5, 1.45, -9.24, 1.5, 4.85, -9.2, Mesh.CANVAS, tint(0x3a5c92, material));
                m.box(-0.02, 1.5, -9.27, 0.02, 4.8, -9.24, Mesh.DARK, 0x303030);
                for (int s : new int[] {-1, 1}) {
                    m.box(s * 0.8, 1.5, -9.3, s * 0.84, 4.8, -9.26, Mesh.CHROME, 0xc0c0c0);       // запорные штанги
                    m.box(s * 0.1, 2.7, -9.28, s * 0.18, 3.1, -9.25, Mesh.CHROME, 0xc0c0c0);
                    m.box(s * 0.75, 2.6, -9.32, s * 0.89, 2.75, -9.26, Mesh.CHROME, 0xc0c0c0);    // ручки
                }
            }
            case "bulk" -> {
                // зерновой кузов с наклонными бортами, откидной задний борт и гидроцилиндр опрокидывания
                m.box(-1.2, 1.25, -9.2, 1.2, 1.5, 0.74, Mesh.DARK, 0x707070);                    // подрамник кузова
                m.box(-1.17, 1.5, -9.1, 1.17, 1.62, 0.72, Mesh.PAINT, color);                      // пол
                for (int s : new int[] {-1, 1}) {
                    double in0 = s * 1.07, out0 = s * 1.17, in1 = s * 1.4, out1 = s * 1.5;
                    m.hex(Mesh.PAINT, color, new double[][] {{Math.min(in0, out0), 1.5, -9.1}, {Math.max(in0, out0), 1.5, -9.1},
                        {Math.min(in1, out1), 4.0, -9.1}, {Math.max(in1, out1), 4.0, -9.1},
                        {Math.min(in0, out0), 1.5, 0.74}, {Math.max(in0, out0), 1.5, 0.74},
                        {Math.min(in1, out1), 4.0, 0.74}, {Math.max(in1, out1), 4.0, 0.74}});
                    for (double z = -8.6; z < 0.7; z += 2.4) {                                       // рёбра жёсткости
                        m.hex(Mesh.DARK, 0x6a6a6a, new double[][] {{Math.min(out0, out0 + s * 0.06), 1.5, z},
                            {Math.max(out0, out0 + s * 0.06), 1.5, z}, {Math.min(out1, out1 + s * 0.06), 4.0, z},
                            {Math.max(out1, out1 + s * 0.06), 4.0, z}, {Math.min(out0, out0 + s * 0.06), 1.5, z + 0.14},
                            {Math.max(out0, out0 + s * 0.06), 1.5, z + 0.14}, {Math.min(out1, out1 + s * 0.06), 4.0, z + 0.14},
                            {Math.max(out1, out1 + s * 0.06), 4.0, z + 0.14}});
                    }
                    m.box(s * 1.4, 3.92, -9.2, s * 1.6, 4.08, 0.8, Mesh.DARK, 0x808080);            // верхний обвязочный пояс
                    m.box(s * 1.0, 1.25, -9.05, s * 1.25, 1.5, -8.9, Mesh.DARK, 0x707070);           // шарнир опрокидывания сзади
                    socket(m, s, -9.0);
                    socket(m, s, 0.4);
                }
                m.hex(Mesh.PAINT, color, new double[][] {{-1.17, 1.25, 0.6}, {1.17, 1.25, 0.6}, {-1.5, 4.3, 0.6}, {1.5, 4.3, 0.6},
                    {-1.17, 1.25, 0.76}, {1.17, 1.25, 0.76}, {-1.5, 4.3, 0.76}, {1.5, 4.3, 0.76}});  // передний борт
                m.hex(Mesh.PAINT, color, new double[][] {{-1.17, 1.3, -9.2}, {1.17, 1.3, -9.2}, {-1.5, 4.0, -9.2}, {1.5, 4.0, -9.2},
                    {-1.17, 1.3, -9.06}, {1.17, 1.3, -9.06}, {-1.5, 4.0, -9.06}, {1.5, 4.0, -9.06}}); // задний борт
                for (double x : new double[] {-0.8, 0.0, 0.8}) m.box(x - 0.05, 1.5, -9.26, x + 0.05, 3.9, -9.2, Mesh.DARK, 0x6a6a6a);
                for (int s : new int[] {-1, 1}) m.box(s * 1.3, 3.85, -9.3, s * 1.5, 4.05, -9.06, Mesh.CHROME, 0xb0b0b0); // петли
                m.box(-0.06, 1.5, -9.3, 0.06, 2.3, -9.26, Mesh.CHROME, 0xc0c0c0);                  // запор
                m.box(-0.3, 2.2, -9.3, 0.3, 2.3, -9.26, Mesh.CHROME, 0xc0c0c0);
                // груз
                m.hex(Mesh.GRAVEL, WHITE, new double[][] {{-1.1, 1.62, -9.0}, {1.1, 1.62, -9.0}, {-1.34, 3.6, -9.0}, {1.34, 3.6, -9.0},
                    {-1.1, 1.62, 0.55}, {1.1, 1.62, 0.55}, {-1.34, 3.6, 0.55}, {1.34, 3.6, 0.55}});
                m.hex(Mesh.GRAVEL, WHITE, new double[][] {{-1.34, 3.6, -8.6}, {1.34, 3.6, -8.6}, {-0.7, 4.3, -7.6}, {0.7, 4.3, -7.6},
                    {-1.34, 3.6, 0.1}, {1.34, 3.6, 0.1}, {-0.7, 4.3, -0.9}, {0.7, 4.3, -0.9}});
                // гидроцилиндр опрокидывания спереди
                m.box(-0.18, 0.95, 0.75, 0.18, 1.35, 0.98, Mesh.DARK, 0x606060);
                m.tube(0, 1.3, 0.92, 0, 2.3, 0.88, 0.14, 0.14, 8, Mesh.DARK, 0x505860);
                m.tube(0, 2.3, 0.88, 0, 3.3, 0.84, 0.09, 0.09, 8, Mesh.CHROME, 0xc8c8c8);
                m.box(-0.18, 3.0, 0.76, 0.18, 3.4, 0.94, Mesh.DARK, 0x606060);
                // лестница спереди
                for (int s : new int[] {-1, 1}) m.box(s * 1.2 - 0.03, 1.4, 0.76, s * 1.2 + 0.03, 4.3, 0.84, Mesh.DARK, 0x808080);
                for (double y = 1.7; y < 4.3; y += 0.4) m.box(-1.2, y, 0.76, 1.2, y + 0.04, 0.84, Mesh.DARK, 0x808080);
            }
            default -> {
                // цистерна на трёх седлах; кран и трубопровод сзади в шкафу
                m.tube(0, 3.35, -9.0, 0, 3.35, 0.6, 1.5, 1.5, 18, Mesh.PAINT, color);
                m.disc(0, 3.35, 0.61, 1.5, 2, 1, 18, Mesh.CHROME, tint(0xa0a6b0, material));
                m.disc(0, 3.35, -9.01, 1.5, 2, -1, 18, Mesh.CHROME, tint(0xa0a6b0, material));
                for (double z : new double[] {-7.5, -4.8, -2.1}) m.tube(0, 3.35, z, 0, 3.35, z + 0.18, 1.52, 1.52, 18, Mesh.CHROME, 0xa0a4ac); // обручи
                m.tube(0, 3.35, -5.2, 0, 3.35, -4.8, 1.505, 1.505, 18, Mesh.PAINT, 0xc4362c);      // красная полоса
                for (double z : new double[] {-8.0, -4.0, 0.0}) {
                    m.box(-1.0, 1.25, z, 1.0, 2.3, z + 0.2, Mesh.DARK, 0x808080);                  // седла
                    m.box(-1.3, 1.25, z, 1.3, 1.35, z + 0.2, Mesh.DARK, 0x808080);
                }
                // люки и площадка с перилами сверху
                for (double z : new double[] {-7.6, -4.8, -2.0}) {
                    m.box(-0.35, 4.83, z - 0.35, 0.35, 5.0, z + 0.35, Mesh.CHROME, 0x909090);
                    m.box(-0.2, 4.95, z - 0.2, 0.2, 5.03, z + 0.2, Mesh.DARK, 0x404040);
                }
                m.box(-0.35, 4.85, -8.8, 0.35, 4.9, -0.8, Mesh.DARK, 0x707070);
                for (int s : new int[] {-1, 1}) {
                    m.box(s * 0.35, 4.9, -8.8, s * 0.39, 5.5, -8.76, Mesh.DARK, 0x808080);
                    m.box(s * 0.35, 4.9, -0.84, s * 0.39, 5.5, -0.8, Mesh.DARK, 0x808080);
                    m.box(s * 0.35, 5.45, -8.8, s * 0.39, 5.5, -0.8, Mesh.DARK, 0x808080);
                }
                // лестница сзади — на трёх кронштейнах к торцу цистерны
                for (int s : new int[] {1, 1}) {
                    m.box(0.9, 1.3, -9.7, 0.96, 4.7, -9.64, Mesh.DARK, 0x808080);
                    m.box(1.28, 1.3, -9.7, 1.34, 4.7, -9.64, Mesh.DARK, 0x808080);
                }
                for (double y = 1.6; y < 4.7; y += 0.4) m.box(0.9, y, -9.7, 1.34, y + 0.04, -9.64, Mesh.DARK, 0x808080);
                for (double y : new double[] {1.5, 3.0, 4.5}) m.box(0.9, y, -9.7, 0.96, y + 0.06, -9.0, Mesh.DARK, 0x808080);
                for (double y : new double[] {1.5, 3.0, 4.5}) m.box(1.28, y, -9.7, 1.34, y + 0.06, -9.0, Mesh.DARK, 0x808080);
                // шкаф с кранами на торце, пол шкафа лежит на платформе
                m.box(-0.9, 1.2, -9.5, 0.9, 1.25, -9.2, Mesh.DARK, 0x707070);
                m.box(-0.85, 1.25, -9.5, 0.85, 2.05, -9.0, Mesh.DARK, 0x6a6a6a);
                m.box(-0.8, 1.3, -9.54, 0.8, 2.0, -9.5, Mesh.PAINT, 0xc4362c);                     // дверца
                m.box(-0.1, 1.6, -9.58, 0.1, 1.7, -9.54, Mesh.CHROME, 0xc0c0c0);                   // ручка
                // донный трубопровод вдоль цистерны к шкафу и выходной патрубок со шлангом
                m.tube(0, 1.5, -9.0, 0, 1.5, -0.4, 0.08, 0.08, 8, Mesh.CHROME, 0xa0a4ac);
                m.tube(0, 1.5, -9.5, 0, 1.5, -9.95, 0.1, 0.1, 8, Mesh.CHROME, 0xb0b4bc);
                m.tube(0, 1.5, -9.9, 0, 1.5, -9.98, 0.16, 0.16, 8, Mesh.CHROME, 0xc0c4cc);          // фланец
                m.disc(0, 1.5, -9.98, 0.16, 2, -1, 8, Mesh.DARK, 0x404040);
                m.box(0.45, 1.35, -9.62, 0.95, 1.4, -9.58, Mesh.DARK, 0x404040);                    // рычаг крана
            }
        }
        return m;
    }

    /** Кэш: меши по ключу. */
    static Mesh cached(String key, java.util.function.Supplier<Mesh> make) {
        return CACHE.computeIfAbsent(key, k -> make.get());
    }
}
