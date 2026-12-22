package rail.fyevul;

import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/** Внутренность вагонов: столкновения игрока с кузовом и мебелью, выбор места, преобразование координат. */
public final class Interior {
    private Interior() {}

    /** Место: kind 0 — сесть, 1 — сесть или лечь, 2 — только лечь. yaw — куда смотрит сидящий, lie — вдоль чего лежит. */
    record Seat(int kind, double x, double y, double z, double yaw, double lie, double[] box) {}

    static final double R = 0.3, H = 1.8;

    /** Из мира в систему модели (центр кузова, перед +z). */
    static double[] toModel(double x, double y, double z, double yawRad, double pitchRad) {
        double x1 = x * Math.cos(yawRad) + z * Math.sin(yawRad);
        double z1 = -x * Math.sin(yawRad) + z * Math.cos(yawRad);
        return new double[] {x1, y * Math.cos(pitchRad) + z1 * Math.sin(pitchRad), -y * Math.sin(pitchRad) + z1 * Math.cos(pitchRad)};
    }

    static double[] toWorld(double x, double y, double z, double yawRad, double pitchRad) {
        double y1 = y * Math.cos(pitchRad) - z * Math.sin(pitchRad);
        double z1 = y * Math.sin(pitchRad) + z * Math.cos(pitchRad);
        return new double[] {x * Math.cos(yawRad) - z1 * Math.sin(yawRad), y1, x * Math.sin(yawRad) + z1 * Math.cos(yawRad)};
    }

    static double[] model(TrainEntity t, double wx, double wy, double wz) {
        return toModel(wx - t.getX(), wy - t.getY(), wz - t.getZ(), Math.toRadians(t.getYaw()), Math.toRadians(t.getPitch()));
    }

    static Vec3d world(TrainEntity t, double x, double y, double z) {
        double[] w = toWorld(x, y, z, Math.toRadians(t.getYaw()), Math.toRadians(t.getPitch()));
        return new Vec3d(t.getX() + w[0], t.getY() + w[1], t.getZ() + w[2]);
    }

    /** Внутри ли салона (по плану кузова). */
    static boolean inside(TrainEntity t, Vec3d p) {
        if (!t.hasInterior()) return false;
        double[] m = model(t, p.x, p.y, p.z);
        return Math.abs(m[0]) < 1.45 && Math.abs(m[2]) < t.model().length() / 2 && m[1] > 0.7 && m[1] < 4.4;
    }

    private static boolean open(TrainEntity t, double[] s) { return s[6] >= 0 && t.doorOpen((int) s[6]); }

    // ------------------------------------------------------------------ движение

    private static double sweep(double[] pos, int axis, double delta, List<double[]> solids, TrainEntity t, double ext, double extLow) {
        for (double[] s : solids) {
            if (open(t, s)) continue;
            boolean hit = true;
            for (int j = 0; j < 3 && hit; j++) {
                if (j == axis) continue;
                double hi = j == 1 ? H : R, lo = j == 1 ? 0 : R;
                hit = pos[j] - lo < s[j + 3] - 1e-6 && pos[j] + hi > s[j] + 1e-6;
            }
            if (!hit) continue;
            if (delta > 0) {
                double gap = s[axis] - (pos[axis] + ext);
                if (gap >= -1e-4 && gap < delta) delta = Math.max(0, gap);
            } else if (delta < 0) {
                double gap = s[axis + 3] - (pos[axis] - extLow);
                if (gap <= 1e-4 && gap > delta) delta = Math.min(0, gap);
            }
        }
        return delta;
    }

    /** Вагоны с салоном, чей габарит пересекает область. */
    public static List<TrainEntity> trains(net.minecraft.world.World w, net.minecraft.util.math.Box area) {
        List<TrainEntity> out = new java.util.ArrayList<>();
        for (TrainEntity t : TrainEntity.ALL) {
            if (t.isRemoved() || t.getWorld() != w || !t.hasInterior()) continue;
            if (t.getBoundingBox().intersects(area)) out.add(t);
        }
        return out;
    }

    /** Один проход: сначала вверх-вниз, затем по x и z. */
    private static double[] pass(double[] start, double[] d, List<double[]> solids, TrainEntity t) {
        double[] pos = start.clone(), out = new double[3];
        out[1] = sweep(pos, 1, d[1], solids, t, H, 0);
        pos[1] += out[1];
        out[0] = sweep(pos, 0, d[0], solids, t, R, R);
        pos[0] += out[0];
        out[2] = sweep(pos, 2, d[2], solids, t, R, R);
        return out;
    }

    /** Обрезает движение игрока по вагонам рядом; res — уже учтённое обычными блоками движение. */
    public static Vec3d clip(PlayerEntity p, Vec3d req, Vec3d res) {
        if (p.isSpectator()) return res;
        List<TrainEntity> trains = trains(p.getWorld(), p.getBoundingBox().expand(2.0 + res.length()));
        for (TrainEntity t : trains) {
            List<double[]> solids = TrainShapes.built(t.model()).solids();
            double yaw = Math.toRadians(t.getYaw()), pitch = Math.toRadians(t.getPitch());
            double[] a = model(t, p.getX(), p.getY(), p.getZ());
            double[] d = toModel(res.x, res.y, res.z, yaw, pitch);
            double[] mv = pass(a, d, solids, t);
            boolean blocked = Math.abs(mv[0]) + 1e-4 < Math.abs(d[0]) || Math.abs(mv[2]) + 1e-4 < Math.abs(d[2]);
            if (blocked && p.isOnGround() && d[1] <= 0.01) {
                // ступенька до 0.6 блока, как у обычных блоков
                double[] up = {0, 0.6, 0};
                double[] u = pass(a, up, solids, t);
                double[] a2 = {a[0], a[1] + u[1], a[2]};
                double[] h = pass(a2, new double[] {d[0], 0, d[2]}, solids, t);
                double[] a3 = {a2[0] + h[0], a2[1], a2[2] + h[2]};
                double[] down = pass(a3, new double[] {0, -(u[1]) - 0.001, 0}, solids, t);
                double gainH = Math.hypot(h[0], h[2]) - Math.hypot(mv[0], mv[2]);
                if (u[1] > 0.02 && gainH > 0.005) mv = new double[] {h[0], u[1] + down[1], h[2]};
            }
            double[] w = toWorld(mv[0], mv[1], mv[2], yaw, pitch);
            res = new Vec3d(w[0], w[1], w[2]);
        }
        return res;
    }

    /** Выталкивает игрока из твёрдого (дверь закрылась, поезд поставили на него); null — всё в порядке. */
    static Vec3d unstick(TrainEntity t, PlayerEntity p) {
        double[] a = model(t, p.getX(), p.getY(), p.getZ());
        for (double[] s : TrainShapes.built(t.model()).solids()) {
            if (open(t, s)) continue;
            double ox = Math.min(a[0] + R, s[3]) - Math.max(a[0] - R, s[0]);
            double oy = Math.min(a[1] + H, s[4]) - Math.max(a[1], s[1]);
            double oz = Math.min(a[2] + R, s[5]) - Math.max(a[2] - R, s[2]);
            if (ox <= 0.02 || oy <= 0.02 || oz <= 0.02) continue;
            double up = s[4] - a[1];
            double[] best = null;
            double bd = Double.MAX_VALUE;
            double[][] opts = {{a[0] + (s[0] - R - a[0]), a[1], a[2], ox}, {s[3] + R, a[1], a[2], ox},
                {a[0], a[1], s[2] - R, oz}, {a[0], a[1], s[5] + R, oz}, {a[0], s[4], a[2], up <= 0.7 ? up : 99}};
            for (double[] o : opts) if (o[3] < bd) { bd = o[3]; best = o; }
            if (best == null) return null;
            return world(t, best[0], best[1], best[2]);
        }
        return null;
    }

    /** Зона, при игроке в которой дверь открывается: m — положение в системе модели, h — полудлина. */
    static boolean sensor(int door, double[] m, double h) {
        if (m[1] < -0.5 || m[1] > 3.6) return false;
        if (door < 4) {
            double zd = (door % 2 == 0 ? 1 : -1) * (h - 1.1);
            boolean left = door < 2;
            boolean x = left ? m[0] < -0.2 && m[0] > -3.4 : m[0] > 0.2 && m[0] < 3.4;
            return x && Math.abs(m[2] - zd) < 1.2;
        }
        double z = door == 4 ? h : -h;
        return Math.abs(m[0]) < 1.0 && Math.abs(m[2] - z) < 1.3;
    }

    // ------------------------------------------------------------------ выбор места

    private static double rayBox(double[] o, double[] d, double[] b, double reach) {
        double t0 = 0, t1 = reach;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-9) {
                if (o[i] < b[i] || o[i] > b[i + 3]) return -1;
            } else {
                double x = (b[i] - o[i]) / d[i], y = (b[i + 3] - o[i]) / d[i];
                if (x > y) { double q = x; x = y; y = q; }
                t0 = Math.max(t0, x);
                t1 = Math.min(t1, y);
                if (t0 > t1) return -1;
            }
        }
        return t0;
    }

    /** Место, на которое смотрит игрок, или null. */
    static Object[] pickSeat(TrainEntity t, PlayerEntity p) {
        if (!t.hasInterior()) return null;
        Vec3d eye = p.getEyePos(), look = Vec3d.fromPolar(p.getPitch(), p.getYaw());
        double yaw = Math.toRadians(t.getYaw()), pitch = Math.toRadians(t.getPitch());
        double[] o = model(t, eye.x, eye.y, eye.z), d = toModel(look.x, look.y, look.z, yaw, pitch);
        List<Seat> seats = TrainShapes.built(t.model()).seats();
        int best = -1;
        double bd = 4.5;
        for (int i = 0; i < seats.size(); i++) {
            Seat sc = seats.get(i);
            double[] bx = sc.box();
            if (sc.kind() == 3 && t.doorOpen((int) sc.yaw())) bx = new double[] {bx[0], bx[1], bx[2] + 0.8, bx[3], bx[4], bx[5] + 0.8};
            double r = rayBox(o, d, bx, 4.5);
            if (r >= 0 && r < bd) { bd = r; best = i; }
        }
        return best < 0 ? null : new Object[] {best, seats.get(best)};
    }

    /** Лежит ли игрок на месте (для позы). */
    public static boolean lying(Entity vehicle) { return vehicle instanceof SeatEntity s && s.lying(); }
}
