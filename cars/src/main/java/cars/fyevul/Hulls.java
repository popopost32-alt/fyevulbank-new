package cars.fyevul;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;

/**
 * Твёрдые габариты машин: кузов, кабина и прицеп — повёрнутые коробки. Игрок и мобы в них не проходят и не толкают их,
 * сама машина не въезжает в блоки выше {@link #STEP}, в другие машины и в живых существ.
 */
public final class Hulls {
    private Hulls() {}

    /** Низкие ступени (плиты, рельсы) машина берёт сама, блок и выше — нет. */
    static final double STEP = 0.6;

    /** Повёрнутая коробка: центр, полуразмеры, поворот и высота относительно ног машины. */
    record Hull(double cx, double cz, double hx, double hz, double cos, double sin, double dy0, double dy1) {
        double reach() { return Math.hypot(hx, hz); }
    }

    // ------------------------------------------------------------------ габариты

    private static void add(List<Hull> out, double x, double z, double yawRad, double lx0, double lx1, double lz0,
                            double lz1, double dy0, double dy1) {
        double cos = Math.cos(yawRad), sin = Math.sin(yawRad);
        double mx = (lx0 + lx1) / 2, mz = (lz0 + lz1) / 2;
        out.add(new Hull(x + cos * mx - sin * mz, z + sin * mx + cos * mz, (lx1 - lx0) / 2, (lz1 - lz0) / 2,
            cos, sin, dy0, dy1));
    }

    /** Габариты машины в заданной позе: легковая — одна коробка; грузовик — кабина, рама и прицеп. */
    static List<Hull> of(Models.Model model, String trailerId, double x, double z, double yawDeg, double trailerYawDeg) {
        List<Hull> out = new ArrayList<>(3);
        double yaw = Math.toRadians(yawDeg);
        if (!model.truck()) {
            double[] h = CarStyles.hull(CarStyles.of(model));
            add(out, x, z, yaw, -h[0], h[0], h[1], h[2], 0, h[3]);
            return out;
        }
        CarModels.TS ts = CarModels.ts(model);
        double roof = ts.fairing == 2 ? 4.75 : ts.fairing == 1 ? 4.35 : 4.0;
        add(out, x, z, yaw, -1.55, 1.55, 0.6, 2.62, 0, roof);
        add(out, x, z, yaw, -1.4, 1.4, -2.62, 0.6, 0, 1.4);
        if (!trailerId.isEmpty()) {
            double top = switch (trailerId) {
                case "timber" -> 4.75;
                case "bulk" -> 4.95;
                default -> 5.05;
            };
            double px = x + (-Math.sin(yaw)) * CarModels.KINGPIN, pz = z + Math.cos(yaw) * CarModels.KINGPIN;
            add(out, px, pz, Math.toRadians(trailerYawDeg), -1.55, 1.55, -9.45, 0.85, 0, top);
        }
        return out;
    }

    static List<Hull> of(CarEntity car) {
        return of(car.model(), car.trailerId(), car.getX(), car.getZ(), car.getYaw(), car.st.trailerYaw);
    }

    /** Габарит прицепа, стоящего отдельно: одна коробка вокруг центра сущности. */
    static List<Hull> of(TrailerEntity trailer) {
        double top = switch (trailer.kind()) {
            case "timber" -> 4.75;
            case "bulk" -> 4.95;
            default -> 5.05;
        };
        List<Hull> out = new ArrayList<>(1);
        double half = 5.15;
        double yaw = Math.toRadians(trailer.getYaw());
        // основной корпус до земли; носовая часть над седлом приподнята, чтобы тягач мог заехать под неё
        add(out, trailer.getX(), trailer.getZ(), yaw, -1.55, 1.55, -half, 1.6, 0, top);
        add(out, trailer.getX(), trailer.getZ(), yaw, -1.55, 1.55, 1.6, half, 1.45, top);
        return out;
    }

    static List<Hull> of(Entity e) {
        if (e instanceof CarEntity car) return of(car);
        if (e instanceof TrailerEntity trailer) return of(trailer);
        return List.of();
    }

    /** Живые машины мира (обеих сторон). */
    static final java.util.Set<Entity> ALL = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Машина реально стоит в мире (а не создана и брошена, как при неудачной установке). */
    static boolean live(Entity e) {
        return !e.isRemoved() && e.getWorld().getEntityById(e.getId()) == e;
    }

    // ------------------------------------------------------------------ геометрия

    /** Пересекаются ли два повёрнутых прямоугольника на плоскости (касание — не пересечение). */
    static boolean rects(double ax, double az, double ahx, double ahz, double ac, double as,
                         double bx, double bz, double bhx, double bhz, double bc, double bs) {
        double dx = bx - ax, dz = bz - az;
        double[][] axes = {{ac, as}, {-as, ac}, {bc, bs}, {-bs, bc}};
        for (double[] u : axes) {
            double d = Math.abs(dx * u[0] + dz * u[1]);
            double ra = ahx * Math.abs(ac * u[0] + as * u[1]) + ahz * Math.abs(-as * u[0] + ac * u[1]);
            double rb = bhx * Math.abs(bc * u[0] + bs * u[1]) + bhz * Math.abs(-bs * u[0] + bc * u[1]);
            if (d >= ra + rb - 1e-6) return false;
        }
        return true;
    }

    static boolean hits(Hull h, double baseY, Box b) {
        if (b.maxY <= baseY + h.dy0() + 1e-6 || b.minY >= baseY + h.dy1() - 1e-6) return false;
        return rects(h.cx(), h.cz(), h.hx(), h.hz(), h.cos(), h.sin(),
            (b.minX + b.maxX) / 2, (b.minZ + b.maxZ) / 2, (b.maxX - b.minX) / 2, (b.maxZ - b.minZ) / 2, 1, 0);
    }

    static boolean hits(Hull a, double ay, Hull b, double by) {
        if (ay + a.dy1() <= by + b.dy0() || by + b.dy1() <= ay + a.dy0()) return false;
        return rects(a.cx(), a.cz(), a.hx(), a.hz(), a.cos(), a.sin(), b.cx(), b.cz(), b.hx(), b.hz(), b.cos(), b.sin());
    }

    static Box area(List<Hull> hulls, double y) {
        double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z0 = x0, z1 = x1, top = 0;
        for (Hull h : hulls) {
            double ex = Math.abs(h.cos()) * h.hx() + Math.abs(h.sin()) * h.hz();
            double ez = Math.abs(h.sin()) * h.hx() + Math.abs(h.cos()) * h.hz();
            x0 = Math.min(x0, h.cx() - ex);
            x1 = Math.max(x1, h.cx() + ex);
            z0 = Math.min(z0, h.cz() - ez);
            z1 = Math.max(z1, h.cz() + ez);
            top = Math.max(top, h.dy1());
        }
        return new Box(x0, y, z0, x1, y + top, z1);
    }

    // ------------------------------------------------------------------ вокруг машины

    /** То, во что машина может упереться: блоки, чужие габариты и живые существа. */
    static final class Scene {
        final List<Box> blocks = new ArrayList<>();
        final List<Hull> others = new ArrayList<>();
        final List<Double> otherY = new ArrayList<>();
        final List<Box> living = new ArrayList<>();

        static Scene around(Entity car, Box region) { return around(car, region, false); }

        /** placing — ставим машину: люди и мобы рядом не мешают (они просто выйдут из габарита). */
        static Scene around(Entity car, Box region, boolean placing) {
            Scene s = new Scene();
            World world = car.getWorld();
            Box wide = region.expand(0.3, 0, 0.3).withMinY(region.minY - 2.5).withMaxY(region.maxY + 0.1);
            for (VoxelShape shape : world.getBlockCollisions(car, wide)) s.blocks.addAll(shape.getBoundingBoxes());
            for (Entity other : ALL) {
                if (other == car || !live(other) || other.getWorld() != world) continue;
                if (other.squaredDistanceTo(car) > 60 * 60) continue;
                for (Hull h : of(other)) {
                    s.others.add(h);
                    s.otherY.add(other.getY());
                }
            }
            if (!placing) for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, wide, e ->
                !e.isSpectator() && !car.hasPassenger(e) && e.getVehicle() == null)) {
                s.living.add(e.getBoundingBox());
            }
            return s;
        }

        /** Самая высокая опора под машиной, на которую она может встать (ступень до {@link #STEP}); иначе −∞. */
        double ground(List<Hull> mine, double y) {
            double best = Double.NEGATIVE_INFINITY;
            for (Hull h : mine) {
                for (Box b : blocks) {
                    if (b.maxY > y + STEP + 1e-4 || b.maxY <= best) continue;
                    if (rects(h.cx(), h.cz(), h.hx(), h.hz(), h.cos(), h.sin(),
                        (b.minX + b.maxX) / 2, (b.minZ + b.maxZ) / 2, (b.maxX - b.minX) / 2, (b.maxZ - b.minZ) / 2, 1, 0)) {
                        best = b.maxY;
                    }
                }
            }
            return best;
        }

        /** Свободна ли поза: нет блоков выше ступени, чужих машин и существ внутри габаритов. */
        boolean free(List<Hull> mine, double y) {
            for (Hull h : mine) {
                for (Box b : blocks) {
                    if (b.maxY <= y + STEP + 1e-4) continue;
                    if (hits(h, y, b)) return false;
                }
                for (int i = 0; i < others.size(); i++) if (hits(h, y, others.get(i), otherY.get(i))) return false;
                for (Box b : living) if (hits(h, y, b)) return false;
            }
            return true;
        }
    }

    /** Помещается ли машина в этой позе (для установки на землю). */
    static boolean fits(Entity car) {
        List<Hull> mine = of(car);
        Scene scene = Scene.around(car, area(mine, car.getY()), true);
        return scene.free(mine, car.getY());
    }

    // ------------------------------------------------------------------ игрок и мобы

    /** Обрезает движение существа по твёрдым габаритам машин рядом; res — уже учтённое обычными блоками движение. */
    public static Vec3d clip(Entity e, Vec3d res) {
        if (ALL.isEmpty() || e instanceof CarEntity || e instanceof TrailerEntity || e.isSpectator() || e.hasVehicle()) return res;
        Box box = e.getBoundingBox();
        Box reach = box.stretch(res).expand(0.5);
        double hxE = (box.maxX - box.minX) / 2, hzE = (box.maxZ - box.minZ) / 2;
        for (Entity car : ALL) {
            if (!live(car) || car.getWorld() != e.getWorld()) continue;
            if (car.squaredDistanceTo(e) > 40 * 40) continue;
            for (Hull h : of(car)) {
                double y0 = car.getY() + h.dy0(), y1 = car.getY() + h.dy1();
                if (reach.maxY <= y0 || reach.minY >= y1) continue;
                if (Math.hypot(box.getCenter().x - h.cx(), box.getCenter().z - h.cz()) > h.reach() + res.length() + 2) continue;
                res = clipOne(box, hxE, hzE, h, y0, y1, res);
            }
        }
        return res;
    }

    private static Vec3d clipOne(Box box, double hxE, double hzE, Hull h, double y0, double y1, Vec3d d) {
        double c = h.cos(), s = h.sin();
        double px = box.getCenter().x - h.cx(), pz = box.getCenter().z - h.cz();
        double lx = px * c + pz * s, lz = -px * s + pz * c;
        double ex = hxE * Math.abs(c) + hzE * Math.abs(s), ez = hxE * Math.abs(s) + hzE * Math.abs(c);
        double dx = d.x * c + d.z * s, dz = -d.x * s + d.z * c, dy = d.y;
        double minY = box.minY, maxY = box.maxY;
        // сначала по вертикали (встать на крышу), потом по x и z габарита
        dy = sweep(minY, maxY, dy, y0, y1, lx - ex, lx + ex, h.hx() * -1, h.hx(), lz - ez, lz + ez, -h.hz(), h.hz());
        minY += dy;
        maxY += dy;
        if (minY < y1 - 1e-6 && maxY > y0 + 1e-6) {
            dx = sweep(lx - ex, lx + ex, dx, -h.hx(), h.hx(), minY, maxY, y0, y1, lz - ez, lz + ez, -h.hz(), h.hz());
            lx += dx;
            dz = sweep(lz - ez, lz + ez, dz, -h.hz(), h.hz(), minY, maxY, y0, y1, lx - ex, lx + ex, -h.hx(), h.hx());
        }
        double wx = dx * c - dz * s, wz = dx * s + dz * c;
        return new Vec3d(wx, dy, wz);
    }

    /**
     * Движение отрезка [a0,a1] на delta по оси; препятствие — [b0,b1] по этой оси; другие две оси
     * (по парам) должны перекрываться, иначе препятствия нет.
     */
    private static double sweep(double a0, double a1, double delta, double b0, double b1,
                                double o0, double o1, double p0, double p1, double q0, double q1, double r0, double r1) {
        if (!(o0 < p1 - 1e-6 && o1 > p0 + 1e-6 && q0 < r1 - 1e-6 && q1 > r0 + 1e-6)) return delta;
        if (delta > 0) {
            double gap = b0 - a1;
            if (gap >= -1e-4 && gap < delta) return Math.max(0, gap);
        } else if (delta < 0) {
            double gap = b1 - a0;
            if (gap <= 1e-4 && gap > delta) return Math.min(0, gap);
        }
        return delta;
    }
}
