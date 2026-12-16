package cars.fyevul;

/** Простая физика езды без классов Minecraft: скорость, поворот и излом прицепа. */
final class CarPhysics {
    private CarPhysics() {}

    static final double ACCEL = 0.02, BRAKE = 0.05, FRICTION = 0.01, REVERSE = 0.35;
    /** Расстояние от оси тягача до оси прицепа, блоков. */
    static final double HITCH = 7.5;
    static final double MAX_FOLD = 80;

    static final class State {
        double speed;
        float yaw, trailerYaw;
    }

    /** Один тик. forward: +1 газ, −1 тормоз/назад. side: +1 влево (клавиша A). */
    static void step(State s, float forward, float side, boolean engine, double top, boolean truck) {
        double speed = s.speed;
        if (engine && forward > 0) {
            speed = speed < 0 ? Math.min(0, speed + BRAKE) : Math.min(top, speed + ACCEL * (1 - 0.6 * speed / top));
        } else if (engine && forward < 0) {
            speed = speed > 0 ? Math.max(0, speed - BRAKE) : Math.max(-top * REVERSE, speed - ACCEL);
        } else if (forward < 0) { // двигатель заглушен: тормоз всё равно работает
            speed = speed > 0 ? Math.max(0, speed - BRAKE) : Math.min(0, speed + BRAKE);
        } else {
            speed = speed > 0 ? Math.max(0, speed - FRICTION) : Math.min(0, speed + FRICTION);
        }
        s.speed = speed;
        double grip = Math.min(1, Math.abs(speed) / 0.25) * (1 - 0.45 * Math.abs(speed) / top);
        s.yaw -= (float) (Math.signum(speed) * side * 3.2 * grip);
        if (truck) trailer(s);
    }

    /** Прицеп догоняет тягач; при движении назад складывается. */
    static void trailer(State s) {
        double diff = wrap(s.yaw - s.trailerYaw);
        double turn = Math.toDegrees(s.speed / HITCH * Math.sin(Math.toRadians(diff)));
        s.trailerYaw = (float) (s.yaw - Math.max(-MAX_FOLD, Math.min(MAX_FOLD, diff - turn)));
    }

    static double wrap(double degrees) {
        double d = degrees % 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
