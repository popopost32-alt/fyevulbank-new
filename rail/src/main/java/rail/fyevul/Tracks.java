package rail.fyevul;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/** Серверная логика путей: поиск соседей, привязка точек, укладка, развилки и стрелки. */
final class Tracks {
    private Tracks() {}

    static final double NODE_H = 1.6, NODE_V = 2.5, ON_LINE = 0.9, EDGE = 0.4;
    static final double SAME_H = 0.3, SAME_V = 0.8;
    static final double KINK = Math.toRadians(12), SIDE = Math.toRadians(60);

    /** Конец участка. */
    record End(TrackEntity seg, boolean start, double x, double y, double z) {
        double into() { return seg.inward(start); }
        double out() { return seg.outward(start); }
        boolean off() { return seg.flag(start ? TrackEntity.OFF_START : TrackEntity.OFF_END); }
        boolean isSwitch() { return seg.flag(start ? TrackEntity.SWITCH_START : TrackEntity.SWITCH_END); }
        void setOff(boolean on) { seg.setBit(start ? TrackEntity.OFF_START : TrackEntity.OFF_END, on); }
        void setSwitch(boolean on) { seg.setBit(start ? TrackEntity.SWITCH_START : TrackEntity.SWITCH_END, on); }
    }

    /** Точка начала укладки: где, куда смотрит и к чему привязана. */
    record Point(double x, double y, double z, double yaw, boolean node, TrackEntity splitSeg, double splitAt) {}

    /** Итог укладки. */
    record Result(boolean ok, String message, Point next) {}

    static List<TrackEntity> near(World world, double x, double y, double z) {
        Box box = new Box(x - 100, y - 16, z - 100, x + 100, y + 16, z + 100);
        return world.getEntitiesByClass(TrackEntity.class, box, e -> !e.isRemoved());
    }

    static List<End> ends(List<TrackEntity> segs) {
        List<End> out = new ArrayList<>();
        for (TrackEntity t : segs) {
            double[] a = t.endPos(true), b = t.endPos(false);
            out.add(new End(t, true, a[0], a[1], a[2]));
            out.add(new End(t, false, b[0], b[1], b[2]));
        }
        return out;
    }

    private static double yawOf(double px, double pz) { return Math.atan2(-px, pz); }

    private static double diff(double a, double b) { return Math.abs(TrackGeo.wrap(a - b)); }

    /** Ближайший конец в пределах радиуса привязки. */
    static End nearestEnd(List<End> ends, double x, double y, double z, double h, double v) {
        End best = null;
        double bd = Double.MAX_VALUE;
        for (End e : ends) {
            double d = Math.hypot(e.x - x, e.z - z);
            if (d <= h && Math.abs(e.y - y) <= v && d < bd) { bd = d; best = e; }
        }
        return best;
    }

    /** Ближайший к точке участок: {seg, s, расстояние}. */
    static Object[] nearestLine(List<TrackEntity> segs, double x, double y, double z, double maxDist) {
        TrackEntity bs = null;
        double bsS = 0, bd = maxDist;
        for (TrackEntity t : segs) {
            double[] n = TrackGeo.nearest(t.getX(), t.getY(), t.getZ(), t.yaw0(), t.k(), t.slope(), t.len(), x, z);
            double[] p = t.at(n[0]);
            if (Math.abs(p[1] - y) > NODE_V) continue;
            if (n[1] < bd) { bd = n[1]; bs = t; bsS = n[0]; }
        }
        return bs == null ? null : new Object[] {bs, bsS, bd};
    }

    /** Все концы, лежащие в той же точке, что и e. */
    static List<End> atNode(List<End> all, End e) {
        List<End> out = new ArrayList<>();
        for (End o : all) {
            if (Math.hypot(o.x - e.x, o.z - e.z) <= SAME_H && Math.abs(o.y - e.y) <= SAME_V) out.add(o);
        }
        return out;
    }

    /** Разбивает концы узла на «стороны»: те, что уходят в одну сторону, образуют стрелку. */
    static List<List<End>> sides(List<End> group) {
        List<List<End>> out = new ArrayList<>();
        for (End e : group) {
            List<End> home = null;
            for (List<End> s : out) {
                if (diff(s.get(0).into(), e.into()) <= SIDE) { home = s; break; }
            }
            if (home == null) { home = new ArrayList<>(); out.add(home); }
            home.add(e);
        }
        return out;
    }

    // ---- твёрдое основание ----

    /** Высота ходовой поверхности над уровнем пути (на уровне шпал). */
    static final double SURFACE = 0.25;

    /** Клетки, которые занимает участок: позиция → высота основания в 1/16 блока. */
    static Map<BlockPos, Integer> cells(TrackEntity t) {
        Map<BlockPos, Integer> out = new HashMap<>();
        double len = t.len();
        for (double s = 0; s <= len + 1e-6; s += 0.25) {
            double[] p = t.at(Math.min(s, len));
            double sx = -Math.cos(p[3]), sz = -Math.sin(p[3]);
            double top = p[1] + SURFACE;
            int cy = (int) Math.ceil(top - 1e-6) - 1;
            int h = Math.max(1, Math.min(16, (int) Math.ceil((top - cy) * 16 - 1e-6)));
            for (double o = -1.2; o <= 1.2001; o += 0.4) {
                BlockPos bp = new BlockPos((int) Math.floor(p[0] + sx * o), cy, (int) Math.floor(p[2] + sz * o));
                out.merge(bp, h, Math::max);
            }
        }
        return out;
    }

    /** Ставит основание под участком; чужие блоки не трогает, кроме травы и подобного. */
    static void sync(World world, TrackEntity t) {
        for (Map.Entry<BlockPos, Integer> c : cells(t).entrySet()) {
            BlockPos bp = c.getKey();
            if (!world.isChunkLoaded(bp)) continue;
            BlockState now = world.getBlockState(bp);
            int h = c.getValue();
            if (now.isOf(Rail.BED)) h = Math.max(h, now.get(BedBlock.H));
            else if (!now.isAir() && !now.isReplaceable()) continue;
            if (now.isOf(Rail.BED) && now.get(BedBlock.H) == h) continue;
            world.setBlockState(bp, Rail.BED.getDefaultState().with(BedBlock.H, h), 2);
        }
    }

    /** Убирает основание участка, оставляя то, что нужно другим путям. */
    static void unsync(World world, TrackEntity gone, Map<BlockPos, Integer> mine) {
        Map<BlockPos, Integer> keep = new HashMap<>();
        for (TrackEntity o : near(world, gone.getX(), gone.getY(), gone.getZ())) {
            if (o == gone) continue;
            cells(o).forEach((k, v) -> keep.merge(k, v, Math::max));
        }
        for (BlockPos bp : mine.keySet()) {
            if (!world.isChunkLoaded(bp) || !world.getBlockState(bp).isOf(Rail.BED)) continue;
            Integer need = keep.get(bp);
            if (need == null) world.setBlockState(bp, net.minecraft.block.Blocks.AIR.getDefaultState(), 2);
            else world.setBlockState(bp, Rail.BED.getDefaultState().with(BedBlock.H, need), 2);
        }
    }

    // ---- привязка точек ----

    /** Начало укладки: узел пути, точка на пути (будет разрезан) или просто место на земле. */
    static Point snapStart(World world, double hx, double hy, double hz, double playerYawDeg) {
        double py = Math.toRadians(playerYawDeg);
        List<TrackEntity> segs = near(world, hx, hy, hz);
        List<End> ends = ends(segs);
        End e0 = nearestEnd(ends, hx, hy, hz, NODE_H, NODE_V);
        if (e0 != null) {
            End pick = null;
            double bd = Double.MAX_VALUE;
            for (End e : atNode(ends, e0)) {
                double d = diff(e.out(), py);
                if (d < bd) { bd = d; pick = e; }
            }
            return new Point(pick.x, pick.y, pick.z, pick.out(), true, null, 0);
        }
        Object[] ln = nearestLine(segs, hx, hy, hz, ON_LINE);
        if (ln != null) {
            TrackEntity t = (TrackEntity) ln[0];
            double s = (Double) ln[1];
            if (s >= EDGE && s <= t.len() - EDGE) {
                double[] p = t.at(s);
                double fwd = p[3];
                double yaw = diff(fwd, py) <= diff(fwd + Math.PI, py) ? fwd : fwd + Math.PI;
                return new Point(p[0], p[1], p[2], yaw, true, t, s);
            }
        }
        double step = Math.toRadians(15);
        double snapped = Math.round(py / step) * step;
        return new Point(hx, hy, hz, snapped, false, null, 0);
    }

    // ---- укладка ----

    static Result build(World world, Point st, double hx, double hy, double hz) {
        double tx = hx, ty = hy, tz = hz;
        List<TrackEntity> segs = near(world, st.x, st.y, st.z);
        List<End> ends = ends(segs);
        End targetEnd = nearestEnd(ends, tx, ty, tz, NODE_H, NODE_V);
        TrackEntity midSeg = null;
        double midS = 0;
        if (targetEnd != null) {
            tx = targetEnd.x; ty = targetEnd.y; tz = targetEnd.z;
        } else {
            Object[] ln = nearestLine(segs, tx, ty, tz, ON_LINE);
            if (ln != null && (Double) ln[1] >= EDGE && (Double) ln[1] <= ((TrackEntity) ln[0]).len() - EDGE) {
                midSeg = (TrackEntity) ln[0];
                midS = (Double) ln[1];
                double[] p = midSeg.at(midS);
                tx = p[0]; ty = p[1]; tz = p[2];
            }
        }
        TrackGeo.Plan plan = TrackGeo.plan(st.x, st.y, st.z, st.yaw, tx, ty, tz);
        if (!plan.ok()) return new Result(false, plan.error(), st);
        String note = "";
        if (targetEnd != null) {
            double best = Double.MAX_VALUE;
            for (End e : atNode(ends, targetEnd)) best = Math.min(best, diff(plan.endYaw(), e.into()));
            if (best > KINK) {
                return new Result(false, String.format("Стык с изломом %.0f° (допустимо %.0f°): сдвинь точку или курс начала",
                    Math.toDegrees(best), Math.toDegrees(KINK)), st);
            }
        }
        boolean joinMid = false;
        if (midSeg != null) {
            double tang = midSeg.at(midS)[3];
            double d = Math.min(diff(plan.endYaw(), tang), diff(plan.endYaw(), tang + Math.PI));
            if (d <= Math.toRadians(20)) joinMid = true;
            else note = " (на чужом пути стык не сделан: угол " + Math.round(Math.toDegrees(d)) + "°)";
        }
        // разрезаем чужие участки там, где с ними соединяемся
        if (st.splitSeg != null && !st.splitSeg.isRemoved()) {
            TrackEntity rest = split(world, st.splitSeg, st.splitAt);
            if (joinMid && rest != null && midSeg == st.splitSeg && midS > st.splitAt) {
                midSeg = rest;
                midS -= st.splitAt;
            }
        }
        if (joinMid) split(world, midSeg, midS);

        TrackEntity t = Rail.TRACK_TYPE.create(world);
        if (t == null) return new Result(false, "Не удалось создать путь", st);
        t.refreshPositionAndAngles(st.x, st.y, st.z, 0, 0);
        t.setShape(st.yaw, plan.k(), plan.len(), plan.slope());
        world.spawnEntity(t);
        sync(world, t);
        refresh(world, st.x, st.y, st.z);
        double[] e = t.endPos(false);
        refresh(world, e[0], e[1], e[2]);
        boolean joined = targetEnd != null || joinMid;
        String shape = plan.radius() == Double.POSITIVE_INFINITY ? "прямая"
            : String.format("радиус %.0f", plan.radius());
        String text = String.format("Путь %.0f бл., %s, уклон %.0f%%", plan.len(), shape, plan.slope() * 100) + note;
        Point next = joined ? null : new Point(e[0], e[1], e[2], t.endYaw(), true, null, 0);
        return new Result(true, text, next);
    }

    /** Разрезает участок на два в точке s. */
    static TrackEntity split(World world, TrackEntity seg, double s) {
        double len = seg.len();
        if (s < 0.2 || s > len - 0.2) return null;
        double[] p = seg.at(s);
        TrackEntity b = Rail.TRACK_TYPE.create(world);
        if (b == null) return null;
        b.refreshPositionAndAngles(p[0], p[1], p[2], 0, 0);
        b.setShape(p[3], seg.k(), len - s, seg.slope());
        int endBits = seg.flags() & (TrackEntity.OFF_END | TrackEntity.SWITCH_END);
        b.setBit(endBits, true);
        seg.setBit(TrackEntity.OFF_END | TrackEntity.SWITCH_END, false);
        seg.setShape(seg.yaw0(), seg.k(), s, seg.slope());
        world.spawnEntity(b);
        refresh(world, p[0], p[1], p[2]);
        double[] e = b.endPos(false);
        refresh(world, e[0], e[1], e[2]);
        return b;
    }

    /** Пересчитывает развилки в точке: у каждой стороны с двумя и более путями ровно один включён. */
    static void refresh(World world, double x, double y, double z) {
        List<End> all = ends(near(world, x, y, z));
        End any = nearestEnd(all, x, y, z, SAME_H, SAME_V);
        if (any == null) return;
        for (List<End> side : sides(atNode(all, any))) {
            if (side.size() < 2) {
                for (End e : side) { e.setSwitch(false); e.setOff(false); }
                continue;
            }
            side.sort(Comparator.comparingInt((End e) -> e.seg().getId()));
            End keep = null;
            for (End e : side) if (!e.off()) { keep = e; break; }
            if (keep == null) keep = side.get(0);
            for (End e : side) {
                e.setSwitch(true);
                e.setOff(e != keep);
            }
        }
    }

    /** Переключает ближайшую стрелку; возвращает текст для игрока. */
    static String toggleNear(World world, double x, double y, double z) {
        List<End> all = ends(near(world, x, y, z));
        End best = null;
        double bd = 3.0;
        for (End e : all) {
            if (!e.isSwitch()) continue;
            double d = Math.hypot(e.x - x, e.z - z);
            if (d < bd && Math.abs(e.y - y) <= NODE_V) { bd = d; best = e; }
        }
        if (best == null) return null;
        End b = best;
        for (List<End> side : sides(atNode(all, b))) {
            if (!side.contains(b) || side.size() < 2) continue;
            List<End> ordered = new ArrayList<>(side);
            ordered.sort(Comparator.comparing((End e) -> e.seg().getUuid().toString()).thenComparing(e -> !e.start()));
            int cur = 0;
            for (int i = 0; i < ordered.size(); i++) if (!ordered.get(i).off()) cur = i;
            int next = (cur + 1) % ordered.size();
            for (int i = 0; i < ordered.size(); i++) ordered.get(i).setOff(i != next);
            return "Стрелка: путь " + (next + 1) + " из " + ordered.size();
        }
        return null;
    }

    /** Убирает ближайший участок; возвращает true, если что-то убрано. */
    static boolean removeNear(World world, double x, double y, double z) {
        List<TrackEntity> segs = near(world, x, y, z);
        Object[] ln = nearestLine(segs, x, y, z, 1.6);
        if (ln == null) return false;
        TrackEntity t = (TrackEntity) ln[0];
        double[] a = t.endPos(true), b = t.endPos(false);
        java.util.Map<BlockPos, Integer> mine = cells(t);
        t.discard();
        unsync(world, t, mine);
        refresh(world, a[0], a[1], a[2]);
        refresh(world, b[0], b[1], b[2]);
        return true;
    }
}
