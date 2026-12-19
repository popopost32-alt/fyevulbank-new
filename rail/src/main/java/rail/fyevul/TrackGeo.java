package rail.fyevul;

/**
 * Геометрия пути: участок — это прямая или дуга окружности с постоянным уклоном.
 * Курс (yaw) как в Майнкрафте: 0 — на юг (+z), вектор движения (-sin, cos). Кривизна k > 0 — поворот в сторону растущего курса.
 */
final class TrackGeo {
    private TrackGeo() {}

    static final double GAUGE = 1.4375, R_MIN = 9.5, MAX_LEN = 96, MIN_LEN = 3, MAX_GRADE = 0.12;
    static final double MAX_TURN = Math.toRadians(135);

    static double dx(double yaw) { return -Math.sin(yaw); }
    static double dz(double yaw) { return Math.cos(yaw); }

    static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    /** Точка на расстоянии s от начала: {x, y, z, курс}. */
    static double[] at(double x0, double y0, double z0, double yaw0, double k, double g, double s) {
        double yaw = yaw0 + k * s, x, z;
        if (Math.abs(k) < 1e-9) {
            x = x0 + dx(yaw0) * s;
            z = z0 + dz(yaw0) * s;
        } else {
            x = x0 + (Math.cos(yaw) - Math.cos(yaw0)) / k;
            z = z0 + (Math.sin(yaw) - Math.sin(yaw0)) / k;
        }
        return new double[] {x, y0 + g * s, z, yaw};
    }

    /** Ближайшая к (px, pz) точка оси: {s, расстояние по горизонтали}. */
    static double[] nearest(double x0, double y0, double z0, double yaw0, double k, double g, double len, double px, double pz) {
        double best = 0, bestD = Double.MAX_VALUE;
        double step = 0.25;
        for (double s = 0; s <= len + 1e-9; s += step) {
            double[] p = at(x0, y0, z0, yaw0, k, g, Math.min(s, len));
            double d = Math.hypot(p[0] - px, p[2] - pz);
            if (d < bestD) { bestD = d; best = Math.min(s, len); }
        }
        double lo = Math.max(0, best - step), hi = Math.min(len, best + step);
        for (double s = lo; s <= hi + 1e-9; s += 0.02) {
            double[] p = at(x0, y0, z0, yaw0, k, g, Math.min(s, len));
            double d = Math.hypot(p[0] - px, p[2] - pz);
            if (d < bestD) { bestD = d; best = Math.min(s, len); }
        }
        return new double[] {best, bestD};
    }

    /** Итог расчёта: кривизна, длина, уклон, курс в конце — или текст ошибки. */
    record Plan(double k, double len, double slope, double endYaw, String error) {
        boolean ok() { return error == null; }
        double radius() { return Math.abs(k) < 1e-9 ? Double.POSITIVE_INFINITY : 1 / Math.abs(k); }
    }

    private static Plan fail(String text) { return new Plan(0, 0, 0, 0, text); }

    /** Прямая или дуга, касательная к курсу в начале и проходящая через цель. */
    static Plan plan(double x0, double y0, double z0, double yaw0, double tx, double ty, double tz) {
        double dX = tx - x0, dZ = tz - z0;
        double dist = Math.hypot(dX, dZ);
        if (dist < MIN_LEN) return fail("Слишком близко: нужно минимум " + (int) MIN_LEN + " блока");
        double a = dX * dx(yaw0) + dZ * dz(yaw0);                 // вперёд
        double b = dX * -Math.cos(yaw0) + dZ * -Math.sin(yaw0);   // вбок, в сторону растущего курса
        if (a <= 0) return fail("Точка позади: путь должен идти вперёд по курсу начала");
        double alpha = Math.atan2(b, a);
        double len, k, endYaw;
        if (Math.abs(alpha) < Math.toRadians(1.0)) {
            len = dist;
            k = 0;
            endYaw = yaw0;
        } else {
            double radius = dist / (2 * Math.sin(Math.abs(alpha)));
            double turn = 2 * Math.abs(alpha);
            if (radius < R_MIN) return fail(String.format("Слишком крутой поворот: радиус %.1f, нужен от %.0f", radius, R_MIN));
            if (turn > MAX_TURN) return fail("Поворот больше 135° — разбейте на два участка");
            len = radius * turn;
            k = Math.signum(b) / radius;
            endYaw = yaw0 + 2 * alpha;
        }
        if (len > MAX_LEN) return fail("Участок длиннее " + (int) MAX_LEN + " блоков — разбейте на части");
        double slope = (ty - y0) / len;
        if (Math.abs(slope) > MAX_GRADE) {
            return fail(String.format("Слишком крутой уклон: %.0f%%, допустимо %.0f%%", Math.abs(slope) * 100, MAX_GRADE * 100));
        }
        return new Plan(k, len, slope, endYaw, null);
    }
}
