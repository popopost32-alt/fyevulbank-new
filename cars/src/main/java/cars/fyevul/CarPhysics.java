package cars.fyevul;

/** Физика езды без классов Minecraft: коробка передач, разгон, торможение, руль и излом прицепа. */
final class CarPhysics {
    private CarPhysics() {}

    /** Расстояние от оси тягача до оси прицепа, блоков. */
    static final double HITCH = 7.5;
    static final double MAX_FOLD = 80;

    static final class State {
        double speed;
        float yaw, trailerYaw;
        final Perf.State box = new Perf.State();
        int gear() { return box.gear; }
    }

    /**
     * Один тик. forward: +1 газ, −1 тормоз (в автомате — и задний ход). side: +1 влево (клавиша A).
     * manual — ручная коробка: передачу выбирает игрок, S только тормозит.
     */
    static void step(State s, Perf.Drive d, float forward, float side, boolean engine, boolean manual, boolean towing, boolean truck) {
        Perf.State b = s.box;
        double v = s.speed;
        boolean throttle = false, braking = false;
        if (!manual) {
            if (forward > 0) {
                if (v < -0.02) braking = true;
                else {
                    throttle = engine;
                    if (b.gear < 1) {
                        b.gear = 1;
                        b.shift = Perf.SHIFT_AUTO;
                    }
                }
            } else if (forward < 0) {
                if (v > 0.02) braking = true;
                else {
                    throttle = engine;
                    if (b.gear != -1) {
                        b.gear = -1;
                        b.shift = Perf.SHIFT_AUTO;
                    }
                }
            }
            if (engine && b.gear >= 1) d.autoShift(b, Math.max(0, v));
        } else {
            throttle = engine && forward > 0;
            braking = forward < 0;
        }
        if (b.shift > 0) b.shift--;

        double load = towing ? 0.8 : 1.0;
        if (braking) {
            v = v > 0 ? Math.max(0, v - d.brake) : Math.min(0, v + d.brake);
        } else if (engine && throttle && b.shift == 0 && b.gear >= 1) {
            double vm = d.vmax[b.gear];
            if (v > vm) v = Math.max(vm, v - Math.min(0.03, 0.01 + (v - vm) * 0.1));   // двигатель тормозит перегазовку
            else v += d.thrust(b.gear, Math.max(0, v)) * load;
            v -= d.rolling(v, true) * (v > 0 ? 1 : 0);
        } else if (engine && throttle && b.shift == 0 && b.gear == -1) {
            double vr = d.reverse;
            double a = d.pull * 0.8 * Math.max(0, 1 - (-v) / vr);
            v -= a * load;
            if (v > 0) v = Math.max(0, v - d.rolling(v, false));
        } else {
            // выбег: качение и воздух, на передаче с работающим двигателем ещё и торможение им
            double decel = d.rolling(v, false) + (engine && b.gear != 0 && !throttle ? 0.0025 : 0);
            if (b.gear >= 1 && engine && v > d.vmax[b.gear]) decel += Math.min(0.03, (v - d.vmax[b.gear]) * 0.1);
            v = v > 0 ? Math.max(0, v - decel) : Math.min(0, v + decel);
        }
        v = Math.min(v, d.top);
        if (Math.abs(v) < 0.0004 && !throttle) v = 0;
        s.speed = v;
        b.rpm = b.gear >= 1 ? Math.min(1.2, Math.max(0, v) / d.vmax[b.gear]) : b.gear == -1 ? Math.min(1, -v / d.reverse) : 0;

        // руль: плавно, и чем быстрее едем, тем меньше угол поворота
        b.steer += (side - b.steer) * (side == 0 ? 0.35 : 0.2);
        double speed = Math.abs(v);
        double limit = speed < 1e-4 ? d.rate : Math.min(d.rate, Math.toDegrees(d.grip / speed));
        double grip = Math.min(1, speed / 0.1);
        s.yaw -= (float) (Math.signum(v) * b.steer * limit * grip);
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
