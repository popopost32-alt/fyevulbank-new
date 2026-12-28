package cars.fyevul;

import java.util.HashMap;
import java.util.Map;

/**
 * Динамика машины по реальным цифрам: максимальная скорость и время разгона до 100 км/ч (грузовики — до 60).
 * Передачи равномерно делят диапазон скоростей; тяга в каждой передаче падает по мере приближения к её пределу.
 * Тяга первой передачи подбирается так, чтобы автомат разгонялся ровно за указанное время.
 */
final class Perf {
    private Perf() {}

    /** 1 блок = 1 метр, 20 тиков в секунду: км/ч = блоков в тик × 72. */
    static final double KMH = 72.0;
    /** Потолок скорости в игре, км/ч: быстрее машина не едет, чтобы мир успевал подгружаться. */
    static final double CAP = 220;

    /** Таблица: максимум км/ч, контрольная скорость км/ч, время до неё в секундах, число передач. */
    private static final Map<String, double[]> TABLE = new HashMap<>();

    private static void t(String id, double top, double kmh, double sec, int gears) {
        TABLE.put(id, new double[] {Math.min(top, CAP), kmh, sec, gears});
    }

    static {
        t("zhiguli9", 155, 100, 14.0, 5);
        t("granta", 175, 100, 11.0, 5);
        t("priora", 185, 100, 11.5, 5);
        t("priorahatch", 185, 100, 11.5, 5);
        t("niva", 140, 100, 19.0, 5);
        t("patriot", 150, 100, 17.0, 5);
        t("fabia", 175, 100, 12.5, 5);
        t("rapid", 200, 100, 10.8, 6);
        t("octavia", 215, 100, 8.5, 6);
        t("octaviacombi", 215, 100, 8.7, 6);
        t("superb", 240, 100, 7.4, 6);
        t("kodiaq", 210, 100, 9.5, 6);
        t("yeti", 185, 100, 11.0, 5);
        t("focus", 190, 100, 10.0, 5);
        t("mustang", 250, 100, 4.5, 6);
        t("f150", 180, 100, 6.5, 6);
        t("bmw320", 235, 100, 6.1, 6);
        t("bmwx5", 250, 100, 5.5, 6);
        t("bmwm2", 250, 100, 4.2, 6);
        t("merce200", 240, 100, 7.5, 6);
        t("merceg63", 220, 100, 4.5, 6);
        t("tipo", 190, 100, 11.0, 5);
        t("fiat500", 160, 100, 12.5, 5);
        t("phantom", 250, 100, 5.4, 6);
        t("urus", 305, 100, 3.6, 6);
        t("aventador", 350, 100, 2.9, 6);
        t("zubr53", 85, 60, 35.0, 6);
        t("kamaz5490", 95, 60, 32.0, 8);
        t("maz6430", 95, 60, 30.0, 8);
        t("volvofh", 105, 60, 22.0, 8);
        t("scaniar", 105, 60, 21.0, 8);
        t("actros", 105, 60, 20.0, 8);
        t("mantgx", 100, 60, 21.0, 8);
    }

    static final int SHIFT_AUTO = 8, SHIFT_MANUAL = 5;
    static final double UP = 0.93, DOWN = 0.5;

    /** Готовая характеристика одной модели. */
    static final class Drive {
        final double top;            // блоков в тик
        final int gears;
        final double[] vmax;         // предел скорости каждой передачи, индекс 1..gears
        double pull;                 // тяга первой передачи, блоков/тик²
        final double reverse;        // предел задней, блоков/тик
        final double brake, grip, rate;
        final double targetKmh, targetSec;

        Drive(Models.Model model) {
            double[] row = TABLE.getOrDefault(model.id(), new double[] {model.truck() ? 90 : 170, model.truck() ? 60 : 100,
                model.truck() ? 25 : 11, model.truck() ? 8 : 5});
            top = row[0] / KMH;
            targetKmh = row[1];
            targetSec = row[2];
            gears = (int) row[3];
            vmax = new double[gears + 1];
            for (int g = 1; g <= gears; g++) vmax[g] = top * 1.08 * Math.pow((double) g / gears, 0.9);   // запас: сопротивление не даёт дойти до предела передачи
            reverse = (model.truck() ? 15 : 25) / KMH;
            brake = model.truck() ? 0.014 : 0.02;       // 5,6 и 8 м/с²
            grip = model.truck() ? 0.009 : 0.016;       // поперечное ускорение в повороте
            rate = model.truck() ? 2.2 : 3.2;           // градусов за тик на малой скорости
            pull = calibrate();
        }

        /** Тяга на передаче g при скорости v (без учёта нагрузки). */
        double thrust(int g, double v) {
            double f1 = vmax[1] / vmax[g];
            double x = v / vmax[g];
            // момент почти не падает до 90 % оборотов, потом резко уходит в ноль (отсечка)
            double shape = (1 - 0.5 * Math.min(x, 1)) * Math.max(0, Math.min(1, (1 - x) / 0.1));
            return pull * f1 * shape;
        }

        /** Сколько секунд автомат разгоняется до контрольной скорости при заданной тяге. */
        private double time(double pullTry) {
            double saved = pull;
            pull = pullTry;
            State s = new State();
            s.gear = 1;
            s.shift = SHIFT_AUTO;   // как при трогании в автомате: включение передачи
            double v = 0, goal = targetKmh / KMH;
            int ticks = 0;
            while (v < goal && ticks < 40000) {
                autoShift(s, v);
                if (s.shift > 0) s.shift--;
                if (s.shift == 0) v += thrust(s.gear, v);
                v = Math.min(v, top);
                v -= rolling(v, true);
                ticks++;
            }
            pull = saved;
            return ticks / 20.0;
        }

        private double calibrate() {
            double lo = 0.0002, hi = 0.4;
            for (int i = 0; i < 40; i++) {
                double mid = (lo + hi) / 2;
                if (time(mid) > targetSec) lo = mid;
                else hi = mid;
            }
            return (lo + hi) / 2;
        }

        /** Автомат: выше UP от предела — вверх, ниже DOWN от предела предыдущей — вниз. */
        void autoShift(State s, double v) {
            if (s.shift > 0 || s.gear < 1) return;
            if (s.gear < gears && v >= UP * vmax[s.gear]) {
                s.gear++;
                s.shift = SHIFT_AUTO;
            } else if (s.gear > 1 && v < DOWN * vmax[s.gear - 1]) {
                s.gear--;
                s.shift = SHIFT_AUTO / 2;
            }
        }

        /** Сопротивление качению и воздуха на выбеге, блоков/тик². */
        double rolling(double v, boolean inGear) {
            return 0.0006 + 0.0003 * v * v + (inGear ? 0.0 : 0.0);
        }
    }

    /** Изменяемое состояние коробки и руля. */
    static final class State {
        int gear;       // −1 задняя, 0 нейтраль, 1..n
        int shift;      // тиков до конца переключения (тяги нет)
        double steer;   // сглаженный руль −1..1
        double rpm;     // 0..1, для указателя оборотов
    }

    private static final Map<String, Drive> CACHE = new HashMap<>();

    static synchronized Drive of(Models.Model model) {
        return CACHE.computeIfAbsent(model.id(), id -> new Drive(model));
    }
}
