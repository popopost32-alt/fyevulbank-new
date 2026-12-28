package cars.fyevul;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Параметрические кузова легковых машин: у каждой модели свой набор размеров, окон, решётки и фар.
 * Колёсная база и габариты общие (хитбокс один), меняются силуэт, высота, форма багажника и детали.
 */
final class CarStyles {
    private CarStyles() {}

    static final int G_PLAIN = 0, G_BMW = 1, G_MERC = 2, G_ROLLS = 3, G_LADA = 4, G_SKODA = 5, G_FORD = 6,
        G_FIAT = 7, G_LAMBO = 8, G_UAZ = 9, G_G = 10;
    static final int L_RECT = 0, L_ROUND = 1, L_SLIT = 2, L_SQUARE = 3;

    private static final double[][] FRONT = {{-0.94, 0.94, 0.1, 0.9}}, BACK = {{-0.9, 0.9, 0.14, 0.86}},
        W_HATCH = {{0.42, 0.97, 0.12, 0.9}, {0.07, 0.33, 0.16, 0.84}},
        W_SEDAN = {{0.5, 0.97, 0.12, 0.9}, {0.08, 0.44, 0.12, 0.9}},
        W_WAGON = {{0.55, 0.97, 0.12, 0.9}, {0.28, 0.5, 0.12, 0.9}, {0.04, 0.24, 0.16, 0.84}},
        W_COUPE = {{0.3, 0.97, 0.12, 0.9}},
        W_SUV = {{0.45, 0.97, 0.14, 0.88}, {0.1, 0.4, 0.14, 0.88}},
        W_PICK = {{0.35, 0.97, 0.12, 0.9}};

    static final class Style {
        double hood = 1.0, nose = 1.0, tail = 1.0, roof = 1.92, tf = 0.4, tb = -1.55, cb = -2.2, cw0 = 1.42, cw1 = 1.22,
            hw = 1.5, zf = 2.35, zr = -2.35, radius = 0.4, bedTop = 0, wf = 1.6, wr = -1.6, rearInset = 0;
        double[][] side = W_HATCH, front = FRONT, back = BACK;
        int grille = G_PLAIN, lights = L_RECT, tails = 0, exhaust = 0, stripe = 0;
        boolean spoiler = true, lip, chrome = true, rails, bed, twoDoor, wing, intakes, fast, spare, rolls;

        double belt() { return hood; }
    }

    static Style hatch() { return new Style(); }

    static Style sedan() {
        Style s = new Style();
        s.roof = 1.9; s.tf = 0.45; s.tb = -1.15; s.cb = -1.65; s.cw1 = 1.2; s.side = W_SEDAN;
        s.back = new double[][] {{-0.8, 0.8, 0.2, 0.85}};
        s.spoiler = false; s.lip = true;
        return s;
    }

    static Style liftback() {
        Style s = new Style();
        s.roof = 1.9; s.tf = 0.42; s.tb = -1.2; s.cb = -2.0; s.cw1 = 1.2; s.side = W_SEDAN;
        s.back = new double[][] {{-0.85, 0.85, 0.14, 0.86}};
        s.spoiler = false; s.lip = true;
        return s;
    }

    static Style wagon() {
        Style s = new Style();
        s.roof = 1.95; s.tf = 0.42; s.tb = -2.05; s.cb = -2.3; s.cw1 = 1.24; s.side = W_WAGON;
        s.rails = true;
        return s;
    }

    static Style suv() {
        Style s = new Style();
        s.hood = 1.2; s.nose = 1.2; s.tail = 1.2; s.roof = 2.0; s.tf = 0.75; s.tb = -2.2; s.cb = -2.3;
        s.cw0 = 1.45; s.cw1 = 1.38; s.radius = 0.45; s.side = W_SUV;
        s.back = new double[][] {{-0.85, 0.85, 0.16, 0.84}};
        s.rails = true;
        return s;
    }

    static Style coupe() {
        Style s = new Style();
        s.roof = 1.78; s.tf = 0.2; s.tb = -1.45; s.cb = -2.05; s.cw1 = 1.2; s.side = W_COUPE; s.twoDoor = true;
        s.back = new double[][] {{-0.8, 0.8, 0.2, 0.8}};
        s.spoiler = false; s.lip = true;
        return s;
    }

    static Style city() {
        Style s = new Style();
        s.hw = 1.4; s.zf = 2.25; s.zr = -2.25; s.roof = 1.9; s.tf = 0.55; s.tb = -1.75; s.cb = -2.05;
        s.cw0 = 1.32; s.cw1 = 1.2; s.twoDoor = true; s.spoiler = false; s.chrome = false;
        return s;
    }

    static Style pickup() {
        Style s = new Style();
        s.hood = 1.2; s.nose = 1.2; s.tail = 0.95; s.bedTop = 1.3; s.roof = 2.0; s.tf = 0.65; s.tb = -1.0; s.cb = -1.1;
        s.cw0 = 1.45; s.cw1 = 1.38; s.radius = 0.45; s.side = W_PICK; s.bed = true; s.spoiler = false;
        s.back = new double[][] {{-0.8, 0.8, 0.2, 0.8}};
        return s;
    }

    static Style supercar() {
        Style s = new Style();
        s.hood = 1.0; s.nose = 0.93; s.tail = 1.0; s.roof = 1.74; s.tf = 0.5; s.tb = -0.5; s.cb = -1.1;
        s.cw0 = 1.4; s.cw1 = 1.1; s.hw = 1.55; s.radius = 0.38; s.side = W_COUPE; s.twoDoor = true;
        s.back = new double[][] {};
        s.spoiler = false; s.wing = true; s.intakes = true; s.fast = true; s.lights = L_SLIT; s.tails = 1;
        s.exhaust = 2; s.chrome = false; s.grille = G_LAMBO;
        return s;
    }

    private static final Map<String, Style> STYLES = new HashMap<>();

    private static void add(String id, Style base, Consumer<Style> tweak) {
        tweak.accept(base);
        STYLES.put(id, base);
    }

    static {
        add("bmw320", sedan(), s -> { s.grille = G_BMW; s.tails = 0; });
        add("bmwx5", suv(), s -> { s.grille = G_BMW; s.roof = 1.98; s.tf = 0.6; s.tails = 1; });
        add("bmwm2", coupe(), s -> { s.grille = G_BMW; s.exhaust = 1; s.spoiler = false; });
        add("merce200", sedan(), s -> { s.grille = G_MERC; s.tails = 1; s.roof = 1.88; });
        add("merceg63", suv(), s -> { s.grille = G_G; s.lights = L_ROUND; s.cw1 = 1.42; s.tf = 0.9; s.spare = true; s.exhaust = 1; s.spoiler = false; });
        add("fabia", hatch(), s -> { s.hw = 1.45; s.zf = 2.3; s.zr = -2.3; s.roof = 1.9; s.cw0 = 1.4; s.grille = G_SKODA; s.spoiler = true; });
        add("rapid", liftback(), s -> { s.grille = G_SKODA; s.roof = 1.88; });
        add("octavia", liftback(), s -> { s.grille = G_SKODA; s.roof = 1.92; s.cb = -2.1; s.tb = -1.3; });
        add("octaviacombi", wagon(), s -> { s.grille = G_SKODA; });
        add("superb", sedan(), s -> { s.grille = G_SKODA; s.hw = 1.52; s.roof = 1.9; s.cb = -1.75; s.tb = -1.2; s.chrome = true; });
        add("kodiaq", suv(), s -> { s.grille = G_SKODA; s.roof = 1.98; s.tf = 0.55; s.cw1 = 1.34; s.tails = 1; });
        add("yeti", suv(), s -> { s.grille = G_SKODA; s.hood = 1.1; s.nose = 1.1; s.tail = 1.1; s.roof = 1.94; s.radius = 0.42; s.cw1 = 1.36; s.tf = 0.6; });
        add("focus", hatch(), s -> { s.grille = G_FORD; s.tf = 0.35; s.roof = 1.9; s.spoiler = true; s.lights = L_RECT; });
        add("mustang", coupe(), s -> { s.grille = G_FORD; s.stripe = 0xf2f2f2; s.exhaust = 1; s.tails = 1; s.nose = 0.95; s.cb = -2.1; });
        add("f150", pickup(), s -> { s.grille = G_FORD; s.lights = L_SQUARE; });
        add("patriot", suv(), s -> { s.grille = G_UAZ; s.lights = L_SQUARE; s.roof = 2.0; s.tf = 0.85; s.cw1 = 1.4; s.spoiler = false; s.rails = true; });
        add("niva", suv(), s -> { s.grille = G_UAZ; s.lights = L_ROUND; s.hw = 1.42; s.hood = 1.1; s.nose = 1.1; s.tail = 1.1; s.roof = 1.92; s.cw0 = 1.34; s.cw1 = 1.3; s.radius = 0.42; s.tf = 0.7; s.spoiler = false; s.chrome = false; });
        add("granta", sedan(), s -> { s.grille = G_LADA; s.roof = 1.88; });
        add("priora", sedan(), s -> { s.grille = G_LADA; s.roof = 1.9; s.cb = -1.7; s.tb = -1.2; });
        add("priorahatch", hatch(), s -> { s.grille = G_LADA; s.roof = 1.9; s.tf = 0.42; s.cb = -2.15; });
        add("phantom", sedan(), s -> { s.grille = G_ROLLS; s.rolls = true; s.hood = 1.12; s.nose = 1.16; s.tail = 1.14; s.hw = 1.55;
            s.zf = 3.45; s.zr = -3.0; s.wf = 2.1; s.wr = -1.8;      // вытянутый кузов: длинный капот и длинная колёсная база
            s.roof = 2.0; s.tf = 0.4; s.tb = -1.9; s.cb = -2.25; s.rearInset = 0.4; s.cw0 = 1.46; s.cw1 = 1.34; s.radius = 0.44; s.lip = false; s.chrome = true; s.tails = 0;
            s.lights = L_SQUARE; s.exhaust = 1; });
        add("fiat500", city(), s -> { s.grille = G_FIAT; s.lights = L_ROUND; });
        add("tipo", sedan(), s -> { s.grille = G_FIAT; s.roof = 1.88; s.tails = 1; });
        add("aventador", supercar(), s -> { });
        add("urus", suv(), s -> { s.grille = G_LAMBO; s.lights = L_SLIT; s.hw = 1.52; s.roof = 1.92; s.tf = 0.4; s.tails = 1; s.exhaust = 1; s.cw1 = 1.3; s.spoiler = true; });
    }

    static Style of(Models.Model model) { return STYLES.getOrDefault(model.id(), HATCH_DEFAULT); }

    private static final Style HATCH_DEFAULT = hatch();

    // ---- вспомогательные построения ----

    /** Плита между z=za и z=zb со своими высотами низа и верха на каждом конце. */
    static void slab(Mesh m, int mat, int color, double x0, double x1, double za, double zb,
                     double yb0, double yt0, double yb1, double yt1) {
        m.hex(mat, color, new double[][] {{x0, yb0, za}, {x1, yb0, za}, {x0, yt0, za}, {x1, yt0, za},
            {x0, yb1, zb}, {x1, yb1, zb}, {x0, yt1, zb}, {x1, yt1, zb}});
    }

    /** Нижний край боковины над колесом: полуэллипс (после растяжения кузова арка круглая). */
    private static double arch(Style st, double zc, double ah, double z) {
        double ry = st.radius + 0.1 / SY, d = Math.min(1, Math.abs(z - zc) / ah);
        return Math.max(0.35, st.radius + ry * Math.sqrt(1 - d * d));
    }

    private static double topAt(Style st, double z) {
        if (z >= 1.0) return st.hood + (st.nose - st.hood) * (z - 1.0) / (st.zf - 1.0);
        if (z >= st.cb) return st.hood;
        if (st.bed) return st.bedTop;
        return st.tail + (st.hood - st.tail) * (z - st.zr) / (st.cb - st.zr);
    }

    static Mesh body(Style st, int paint) {
        Mesh m = new Mesh();
        int P = Mesh.PAINT;
        double hy = st.hood, ny = st.nose, ty = st.tail, hw = st.hw, iw = hw - 0.3, zf = st.zf, zr = st.zr;
        double ya = 2 * st.radius + 0.05, cf = 1.0, cb = st.cb;
        m.box(-iw, 0.3, zr + 0.05, iw, 0.36, zf - 0.05, Mesh.DARK, 0x808080);                    // днище
        slab(m, P, paint, -iw, iw, cf, zf, 0.35, hy, 0.35, ny);                                   // моторный отсек
        slab(m, P, paint, -iw, iw, zr, cb, 0.35, ty, 0.35, st.bed ? ty : hy);                      // багажник
        if (st.bed) {
            m.box(-hw, ty, cb - 0.12, hw, st.bedTop + 0.05, cb, P, paint);                       // передняя стенка кузова
            m.box(-hw, ty, zr, hw, st.bedTop, zr + 0.1, P, paint);                                // задний борт
            m.box(-iw, ty - 0.01, zr + 0.1, iw, ty + 0.01, cb - 0.12, Mesh.DARK, 0x606060);      // пол кузова
        }
        // боковины: по участкам, над арками колёс ниже
        double ah = (st.radius * SY + 0.1) / SZ;            // полуширина арки по z (до растяжения кузова)
        double[] marks = {zr, st.wr - ah, cb, st.wr + ah, cf, st.wf - ah, st.wf + ah, zf};
        java.util.TreeSet<Double> cuts = new java.util.TreeSet<>();
        for (double z : marks) if (z >= zr && z <= zf) cuts.add(z);
        Double[] zs = cuts.toArray(new Double[0]);
        for (int s : new int[] {-1, 1}) {
            double a = s * iw, b = s * hw;
            for (int i = 0; i + 1 < zs.length; i++) {
                double z0 = zs[i], z1 = zs[i + 1];
                if (z1 - z0 < 0.01) continue;
                double mid = (z0 + z1) / 2;
                double zc = Math.abs(mid - st.wf) < ah ? st.wf : Math.abs(mid - st.wr) < ah ? st.wr : Double.NaN;
                if (Double.isNaN(zc)) {
                    slab(m, P, paint, a, b, z0, z1, 0.35, Math.max(topAt(st, z0 + 1e-6), 0.37), 0.35, Math.max(topAt(st, z1 - 1e-6), 0.37));
                    continue;
                }
                // круглая арка: нижний край боковины идёт по дуге вокруг колеса
                int n = Math.max(1, (int) Math.ceil((z1 - z0) / 0.12));
                for (int k = 0; k < n; k++) {
                    double za = z0 + (z1 - z0) * k / n, zb = z0 + (z1 - z0) * (k + 1) / n;
                    double ya0 = arch(st, zc, ah, za), ya1 = arch(st, zc, ah, zb);
                    double t0 = Math.max(topAt(st, za + 1e-6), ya0 + 0.02), t1 = Math.max(topAt(st, zb - 1e-6), ya1 + 0.02);
                    slab(m, P, paint, a, b, za, zb, ya0, t0, ya1, t1);
                    m.hex(Mesh.PLASTIC, CarModels.BLACKISH, new double[][] {{s * hw, ya0, za}, {s * (hw + 0.03), ya0, za},
                        {s * hw, ya0 + 0.05, za}, {s * (hw + 0.03), ya0 + 0.05, za},
                        {s * hw, ya1, zb}, {s * (hw + 0.03), ya1, zb}, {s * hw, ya1 + 0.05, zb}, {s * (hw + 0.03), ya1 + 0.05, zb}});   // чёрная окантовка арки
                }
            }
            double mid = (cf + cb) / 2;
            m.box(s * iw, 0.3, st.wr + ah, s * (hw + 0.03), 0.45, st.wf - ah, Mesh.PLASTIC, CarModels.BLACKISH);   // пороги
            m.box(s * hw, 0.4, cf - 0.01, s * (hw + 0.015), hy, cf + 0.01, Mesh.DARK, 0x303030);      // щели дверей
            if (!st.twoDoor) m.box(s * hw, 0.4, mid - 0.01, s * (hw + 0.015), hy, mid + 0.01, Mesh.DARK, 0x303030);
            m.box(s * hw, hy - 0.13, cf - 0.8, s * (hw + 0.04), hy - 0.07, cf - 0.5, Mesh.CHROME, 0xd0d0d0);   // ручки
            if (!st.twoDoor) m.box(s * hw, hy - 0.13, mid + 0.05, s * (hw + 0.04), hy - 0.07, mid + 0.25, Mesh.CHROME, 0xd0d0d0);
            m.box(s * hw, hy + 0.1, cf - 0.2, s * (hw + 0.16), hy + 0.28, cf, Mesh.PLASTIC, CarModels.BLACKISH);   // зеркала
            m.box(s * (hw - 0.12), hy + 0.14, cf - 0.1, s * hw, hy + 0.18, cf - 0.05, Mesh.PLASTIC, CarModels.BLACKISH);
            if (st.intakes) m.box(s * hw, hy - 0.3, cb + 0.1, s * (hw + 0.03), hy - 0.04, cb + 0.7, Mesh.DARK, 0x202020);
            if (st.rolls) {
                m.box(s * hw, hy - 0.03, zr + 0.15, s * (hw + 0.025), hy + 0.015, zf - 0.15, Mesh.CHROME, 0xe0e0e0);   // хромовая линия по борту
                m.box(s * hw, 0.4, cf - 0.012, s * (hw + 0.012), hy, cf + 0.012, Mesh.CHROME, 0xc8c8c8);            // рамки дверей
                m.box(s * hw, Math.max(0.4, ya), cb - 0.012, s * (hw + 0.012), hy, cb + 0.012, Mesh.CHROME, 0xc8c8c8);
                m.box(s * hw, 0.52, st.wr + ah + 0.05, s * (hw + 0.025), 0.56, st.wf - ah - 0.05, Mesh.CHROME, 0xe0e0e0);            // порог
            }
        }
        m.box(hw, hy - 0.1, -1.6, hw + 0.02, hy, -1.45, Mesh.CHROME, 0xd0d0d0);                      // лючок бака
        // капот и крышка багажника
        slab(m, P, paint, -hw, hw, cf, zf, hy, hy + 0.1, ny, ny + 0.1);
        slab(m, P, paint, -hw, hw, zr, cb, st.bed ? ty : ty, ty + 0.06, st.bed ? ty : hy, (st.bed ? ty : hy) + 0.06);
        if (st.rolls) {
            slab(m, P, paint, -0.32, 0.32, cf, zf - 0.05, hy + 0.1, hy + 0.15, ny + 0.1, ny + 0.15);          // продольный гребень капота
            for (int s : new int[] {-1, 1}) {
                m.box(s * (hw - 0.01), hy - 0.28, st.wf + ah + 0.15, s * (hw + 0.03), hy - 0.2, st.wf + ah + 0.75, Mesh.CHROME, 0xe0e0e0); // жабры на крыле
                m.box(s * (hw - 0.01), hy - 0.18, st.wf + ah + 0.15, s * (hw + 0.03), hy - 0.1, st.wf + ah + 0.75, Mesh.CHROME, 0xe0e0e0);
            }
        }
        if (st.fast) {
            // обтекаемая «спинка» за кабиной: от крыши до кормы
            slab(m, P, paint, -hw + 0.05, hw - 0.05, zr, st.tb, 0.35, ty + 0.06, 0.35, st.roof);
        }
        if (st.stripe != 0) {
            int c = st.stripe;
            slab(m, P, c, -0.28, 0.28, cf, zf, hy + 0.1, hy + 0.108, ny + 0.1, ny + 0.108);
            slab(m, P, c, -0.28, 0.28, zr, cb, ty + 0.06, ty + 0.068, hy + 0.06, hy + 0.068);
            m.box(-0.28, st.roof, st.tb, 0.28, st.roof + 0.012, st.tf, P, c);
        }
        // передок
        double bt = ny - 0.3;
        m.box(-hw, 0.35, zf, hw, bt, zf + 0.15, Mesh.PLASTIC, CarModels.BLACKISH);
        if (st.chrome) m.box(-hw, bt - 0.08, zf + 0.1, hw, bt - 0.02, zf + 0.17, Mesh.CHROME, 0xc0c0c0);
        m.box(-0.38, 0.42, zf + 0.15, 0.38, Math.max(0.5, bt - 0.12), zf + 0.17, Mesh.PLATE, CarModels.WHITE);
        grille(m, st, zf, ny, bt);
        // корма
        m.box(-hw, 0.35, zr - 0.15, hw, 0.66, zr, Mesh.PLASTIC, CarModels.BLACKISH);
        m.box(-0.38, 0.4, zr - 0.17, 0.38, 0.56, zr - 0.15, Mesh.PLATE, CarModels.WHITE);
        for (int s : new int[] {-1, 1}) {
            m.box(s * 0.62, ty - 0.26, zr - 0.04, s * 0.9, ty - 0.14, zr, Mesh.LENS, CarModels.REVERSE);
            m.box(s * 0.62, ty - 0.1, zr - 0.02, s * 0.98, ty - 0.02, zr, Mesh.DARK, 0x606060);
        }
        exhaust(m, st, zr);
        if (st.lip) m.box(-1.2, hy + 0.06, zr + 0.02, 1.2, hy + 0.11, zr + 0.25, P, paint);
        if (st.wing) {
            for (int s : new int[] {-1, 1}) m.box(s * 0.9, ty + 0.06, zr + 0.3, s * 0.96, ty + 0.4, zr + 0.5, Mesh.DARK, 0x404040);
            m.box(-1.25, ty + 0.4, zr + 0.1, 1.25, ty + 0.46, zr + 0.7, Mesh.PLASTIC, CarModels.BLACKISH);
        }
        if (st.spare) {
            m.tube(0, hy + 0.35, zr - 0.05, 0, hy + 0.35, zr - 0.3, 0.42, 0.42, 12, Mesh.TIRE, CarModels.WHITE);
            m.disc(0, hy + 0.35, zr - 0.301, 0.42, 2, -1, 12, Mesh.TIRE, 0xc0c0c0);
            m.disc(0, hy + 0.35, zr - 0.31, 0.2, 2, -1, 10, Mesh.CHROME, 0xb0b0b0);
        }
        // кабина
        Mesh.Frust cab = new Mesh.Frust(hy, st.roof, st.cw0, st.cw1, cb, cf, st.tb, st.tf);
        m.cabin(cab, P, paint, st.side, st.front, st.back);
        m.endWindow(cab, 1, st.front[0][0], st.front[0][1], st.front[0][2], st.front[0][3], Mesh.GLASS, CarModels.WHITE);
        if (st.back.length > 0) {
            m.endWindow(cab, -1, st.back[0][0], st.back[0][1], st.back[0][2], st.back[0][3], Mesh.GLASS, CarModels.WHITE);
        }
        for (int s : new int[] {-1, 1}) {
            for (double[] w : st.side) m.sideWindow(cab, s, w[0], w[1], w[2], w[3], Mesh.GLASS, CarModels.WHITE);
        }
        m.box(-0.5, st.roof, st.tb + 0.25, 0.5, st.roof + 0.03, st.tf - 0.4, P, paint);                  // выштамповка на крыше
        if (st.spoiler) m.box(-st.cw1, st.roof, st.tb, st.cw1, st.roof + 0.05, st.tb + 0.1, Mesh.PLASTIC, CarModels.BLACKISH);
        if (st.rails) {
            for (int s : new int[] {-1, 1}) {
                m.box(s * (st.cw1 - 0.2), st.roof, st.tb + 0.1, s * (st.cw1 - 0.1), st.roof + 0.07, st.tf - 0.1, Mesh.CHROME, 0xb0b0b0);
            }
        }
        return m;
    }

    private static void exhaust(Mesh m, Style st, double zr) {
        switch (st.exhaust) {
            case 0 -> m.tube(-1.0, 0.36, zr - 0.05, -1.0, 0.36, zr - 0.21, 0.06, 0.06, 8, Mesh.CHROME, 0x909090);
            case 1 -> {
                m.tube(-0.8, 0.36, zr - 0.05, -0.8, 0.36, zr - 0.21, 0.07, 0.07, 8, Mesh.CHROME, 0x909090);
                m.tube(0.8, 0.36, zr - 0.05, 0.8, 0.36, zr - 0.21, 0.07, 0.07, 8, Mesh.CHROME, 0x909090);
            }
            case 2 -> {
                for (double x : new double[] {-0.55, -0.2, 0.2, 0.55}) {
                    m.tube(x, 0.55, zr - 0.05, x, 0.55, zr - 0.2, 0.07, 0.07, 8, Mesh.CHROME, 0x909090);
                }
            }
            default -> { }
        }
    }

    private static void grille(Mesh m, Style st, double zf, double ny, double bt) {
        int C = Mesh.CHROME, G = Mesh.GRILLE, D = Mesh.DARK;
        double top = ny - 0.02, bot = ny - 0.28, front = zf - 0.01;
        switch (st.grille) {
            case G_BMW -> {
                for (int s : new int[] {-1, 1}) {
                    m.box(s * 0.06, bot, front, s * 0.5, top, zf + 0.05, G, CarModels.WHITE);
                    m.box(s * 0.04, bot, front, s * 0.52, bot + 0.02, zf + 0.06, C, 0xd8d8d8);
                    m.box(s * 0.04, top - 0.02, front, s * 0.52, top, zf + 0.06, C, 0xd8d8d8);
                    m.box(s * 0.5, bot, front, s * 0.52, top, zf + 0.06, C, 0xd8d8d8);
                }
                m.box(-0.02, bot, front, 0.02, top, zf + 0.06, C, 0xd8d8d8);
                m.box(-0.7, 0.4, zf + 0.05, 0.7, bt - 0.05, zf + 0.1, D, 0x303030);
            }
            case G_MERC -> {
                m.box(-0.7, bot - 0.02, front, 0.7, top, zf + 0.05, G, CarModels.WHITE);
                m.box(-0.72, top - 0.02, front, 0.72, top + 0.01, zf + 0.06, C, 0xd8d8d8);
                m.box(-0.72, bot - 0.04, front, 0.72, bot - 0.02, zf + 0.06, C, 0xd8d8d8);
                m.disc(0, ny - 0.15, zf + 0.06, 0.1, 2, 1, 10, C, 0xe0e0e0);
                m.box(-0.012, ny - 0.15, zf + 0.065, 0.012, ny - 0.05, zf + 0.075, C, 0x909090);
                m.box(-0.45, 0.4, zf + 0.05, 0.45, bt - 0.05, zf + 0.1, D, 0x303030);
            }
            case G_ROLLS -> {
                // высокая прямая решётка «Пантеон» с хромированной рамкой, горизонтальные тонкие планки и статуэтка
                m.box(-0.5, bot - 0.14, front, 0.5, ny + 0.3, zf + 0.1, C, 0xe4e4e4);
                m.box(-0.43, bot - 0.08, zf + 0.09, 0.43, ny + 0.24, zf + 0.12, D, 0x181818);
                for (int i = -5; i <= 5; i++) m.box(i * 0.078 - 0.008, bot - 0.08, zf + 0.12, i * 0.078 + 0.008, ny + 0.24, zf + 0.14, C, 0xe8e8e8);
                m.box(-0.52, ny + 0.28, front, 0.52, ny + 0.33, zf + 0.13, C, 0xf0f0f0);              // фронтон
                m.box(-0.1, ny + 0.17, zf + 0.12, 0.1, ny + 0.23, zf + 0.15, Mesh.LENS, 0xb01830);     // знак RR
                m.box(-0.04, ny + 0.33, zf + 0.02, 0.04, ny + 0.4, zf + 0.1, C, 0xf0f0f0);            // стойка
                m.tube(0, ny + 0.4, zf + 0.06, 0, ny + 0.66, zf + 0.26, 0.035, 0.03, 6, C, 0xf4f4f4);   // фигурка «Дух экстаза»
                m.box(-0.025, ny + 0.64, zf + 0.22, 0.025, ny + 0.72, zf + 0.3, C, 0xf4f4f4);
                for (int sg : new int[] {-1, 1}) {
                    m.hex(C, 0xf4f4f4, new double[][] {{sg * 0.02, ny + 0.55, zf + 0.12}, {sg * 0.26, ny + 0.5, zf - 0.04},
                        {sg * 0.02, ny + 0.57, zf + 0.12}, {sg * 0.26, ny + 0.52, zf - 0.04},
                        {sg * 0.02, ny + 0.55, zf + 0.2}, {sg * 0.24, ny + 0.5, zf + 0.04},
                        {sg * 0.02, ny + 0.57, zf + 0.2}, {sg * 0.24, ny + 0.52, zf + 0.04}});         // крылья
                }
            }
            case G_LADA -> {
                m.box(-0.5, bot, front, 0.5, top, zf + 0.05, G, CarModels.WHITE);
                m.box(-0.52, top - 0.02, front, 0.52, top + 0.01, zf + 0.06, C, 0xd0d0d0);
                m.box(-0.14, ny - 0.2, zf + 0.05, 0.14, ny - 0.1, zf + 0.075, C, 0xd8d8d8);
                m.box(-0.02, ny - 0.2, zf + 0.075, 0.02, ny - 0.1, zf + 0.085, D, 0x303030);
            }
            case G_SKODA -> {
                m.box(-0.52, bot, front, 0.52, top, zf + 0.05, G, CarModels.WHITE);
                for (int i = -2; i <= 2; i++) m.box(i * 0.2 - 0.012, bot, zf + 0.05, i * 0.2 + 0.012, top, zf + 0.07, C, 0xd0d0d0);
                m.box(-0.54, top - 0.02, front, 0.54, top, zf + 0.07, C, 0xd8d8d8);
                m.box(-0.11, ny - 0.22, zf + 0.07, 0.11, ny - 0.08, zf + 0.09, Mesh.LENS, 0x2f9a56);
                m.box(-0.45, 0.4, zf + 0.05, 0.45, bt - 0.05, zf + 0.1, D, 0x303030);
            }
            case G_FORD -> {
                m.box(-0.7, bot, front, 0.7, top, zf + 0.05, G, CarModels.WHITE);
                m.box(-0.72, ny - 0.17, front, 0.72, ny - 0.13, zf + 0.07, C, 0xd0d0d0);
                m.box(-0.18, ny - 0.22, zf + 0.06, 0.18, ny - 0.08, zf + 0.085, Mesh.LENS, 0x1d4f9c);
                m.box(-0.55, 0.4, zf + 0.05, 0.55, bt - 0.05, zf + 0.1, D, 0x303030);
            }
            case G_FIAT -> {
                m.box(-0.34, bot + 0.06, front, 0.34, top - 0.02, zf + 0.05, G, CarModels.WHITE);
                m.box(-0.36, ny - 0.17, front, 0.36, ny - 0.14, zf + 0.06, C, 0xd8d8d8);
                m.disc(0, ny - 0.155, zf + 0.065, 0.07, 2, 1, 8, Mesh.LENS, 0xc03030);
            }
            case G_LAMBO -> {
                m.box(-0.85, bt + 0.02, front, 0.85, ny - 0.04, zf + 0.04, D, 0x202020);
                for (int i = -3; i <= 3; i++) m.box(i * 0.22 - 0.015, bt + 0.04, zf + 0.04, i * 0.22 + 0.015, ny - 0.06, zf + 0.06, D, 0x606060);
                m.box(-0.09, ny - 0.12, zf + 0.06, 0.09, ny - 0.04, zf + 0.075, C, 0xd0b050);
            }
            case G_UAZ -> {
                m.box(-0.6, bot - 0.02, front, 0.6, top, zf + 0.05, G, CarModels.WHITE);
                m.box(-0.62, top - 0.03, front, 0.62, top, zf + 0.06, C, 0xd0d0d0);
                m.box(-0.62, bot - 0.04, front, 0.62, bot - 0.01, zf + 0.06, C, 0xd0d0d0);
            }
            case G_G -> {
                m.box(-0.6, bot - 0.04, front, 0.6, top + 0.02, zf + 0.05, G, CarModels.WHITE);
                for (int i = 0; i < 4; i++) m.box(-0.6, bot + i * 0.07, zf + 0.05, 0.6, bot + i * 0.07 + 0.025, zf + 0.07, C, 0xc8c8c8);
                m.box(-0.62, top, front, 0.62, top + 0.05, zf + 0.06, C, 0xd8d8d8);
            }
            default -> {
                m.box(-0.55, bot, front, 0.55, top, zf + 0.05, G, CarModels.WHITE);
                m.box(-0.6, top - 0.03, front, 0.6, top, zf + 0.06, C, 0xd0d0d0);
            }
        }
        // гнёзда фар
        for (int s : new int[] {-1, 1}) {
            switch (st.lights) {
                case L_ROUND -> {
                    m.disc(s * 1.0, ny - 0.17, zf + 0.02, 0.22, 2, 1, 12, D, 0x505050);
                }
                case L_SLIT -> m.box(s * 0.5, ny - 0.26, front, s * 1.4, ny - 0.04, zf + 0.02, D, 0x303030);
                case L_SQUARE -> m.box(s * 0.85, ny - 0.34, front, s * 1.4, ny, zf + 0.02, D, 0x505050);
                default -> m.box(s * 0.6, bot - 0.0, front, s * 1.3, top, zf + 0.02, D, 0x606060);
            }
        }
    }

    static Mesh head(Style st) {
        Mesh m = new Mesh();
        double ny = st.nose, zf = st.zf;
        for (int s : new int[] {-1, 1}) {
            switch (st.lights) {
                case L_ROUND -> m.disc(s * 1.0, ny - 0.17, zf + 0.03, 0.17, 2, 1, 12, Mesh.LENS, CarModels.HEAD);
                case L_SLIT -> m.box(s * 0.55, ny - 0.2, zf - 0.005, s * 1.35, ny - 0.1, zf + 0.04, Mesh.LENS, CarModels.HEAD);
                case L_SQUARE -> m.box(s * 0.9, ny - 0.3, zf - 0.005, s * 1.34, ny - 0.04, zf + 0.04, Mesh.LENS, CarModels.HEAD);
                default -> m.box(s * 0.64, ny - 0.25, zf, s * (st.hw - 0.22), ny - 0.03, zf + 0.07, Mesh.LENS, CarModels.HEAD);
            }
        }
        return m;
    }

    static Mesh tail(Style st) {
        Mesh m = new Mesh();
        double ty = st.tail, zr = st.zr;
        if (st.tails == 1) {
            m.box(-st.hw + 0.12, ty - 0.17, zr - 0.07, st.hw - 0.12, ty - 0.04, zr, Mesh.LENS, CarModels.TAIL);
        } else {
            for (int s : new int[] {-1, 1}) m.box(s * 0.98, ty - 0.28, zr - 0.07, s * (st.hw - 0.04), ty, zr, Mesh.LENS, CarModels.TAIL);
        }
        return m;
    }

    static Mesh signal(Style st, boolean left) {
        Mesh m = new Mesh();
        double s = left ? 1 : -1;
        m.box(s * (st.hw - 0.45), 0.46, st.zf + 0.1, s * (st.hw - 0.08), 0.6, st.zf + 0.18, Mesh.LENS, CarModels.AMBER);
        m.box(s * 0.5, st.tail - 0.1, st.zr - 0.07, s * 0.98, st.tail, st.zr - 0.02, Mesh.LENS, CarModels.AMBER);
        return m;
    }

    static Mesh lining(Style st) {
        Mesh m = new Mesh();
        m.cabin(new Mesh.Frust(st.hood, st.roof, st.cw0, st.cw1, st.cb, 1.0, st.tb, st.tf), Mesh.FABRIC, CarModels.LINING,
            st.side, st.front, st.back, -0.02, true);
        return m;
    }

    /** Масштаб салона по высоте: подгоняет потолок под крышу кузова. */
    static double squash(Style st) { return (st.roof - 0.02 - 0.3) / 1.9; }

    /** Увеличение легковых по высоте и длине (ширина прежняя): салон вмещает игрока целиком, кузов не такой приплюснутый. */
    static final double SY = 1.3, SZ = 1.25;

    /** Габариты для столкновений: полуширина, зад, перед, высота (в итоговых координатах, уже с увеличением). */
    static double[] hull(Style st) {
        return new double[] {st.hw + 0.08, st.zr * SZ - 0.22, st.zf * SZ + 0.22, st.roof * SY + 0.08};
    }

    static CarModels.Spec spec(Style st) {
        double k = squash(st);
        double dial = (0.3 + 1.09 * k) * SY;
        double tilt = Math.toDegrees(Math.atan((1.0 - st.tf) * SZ / Math.max(0.2, (st.roof - st.hood) * SY)));
        // Сидящий: бёдра на подушке, спина у спинки; руль на уровне лица (чуть ниже глаз).
        double cushion = (0.3 + 0.52 * k) * SY;
        double seatY = cushion - 0.62, seatZ = -0.2 * SZ;
        double eye = seatY + 1.62;
        double wheelY = eye - 0.32, wheelZ = seatZ + 0.62;
        double dashFace = 0.62 * SZ;
        double column = Math.max(0.2, (dashFace - wheelZ) / Math.cos(Math.toRadians(22)) + 0.04);
        double r = st.radius * SY;
        return new CarModels.Spec(new double[][] {{1.35, st.wf * SZ}, {-1.35, st.wf * SZ}, {1.35, st.wr * SZ}, {-1.35, st.wr * SZ}}, r, 0.3,
            new double[] {0.6, wheelY, wheelZ}, new double[] {0.8, dial, dashFace - 0.001},
            new double[] {0.45, dial, dashFace - 0.001},
            new double[][] {{0.72, (st.hood + 0.07) * SY, 0.95 * SZ}, {-0.12, (st.hood + 0.07) * SY, 0.95 * SZ}}, 0.95, 22, tilt,
            seatY, seatZ, column);
    }
}
