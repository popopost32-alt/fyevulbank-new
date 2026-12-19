package rail.fyevul;

import java.util.Arrays;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Рисует участок пути: щебень, шпалы, два рельса и (на развилках) цветные указатели стрелок. */
final class TrackRenderer extends EntityRenderer<TrackEntity> {
    private static final Identifier TEX = Rail.id("textures/entity/track.png");
    private static final int FULL = LightmapTextureManager.MAX_LIGHT_COORDINATE;
    static final double STEP = 0.5, SLEEPER_GAP = 0.8;
    // высоты над поверхностью земли
    static final float BALLAST = 0.125f, SLEEPER_TOP = 0.225f, RAIL_TOP = 0.36f;

    TrackRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override public Identifier getTexture(TrackEntity entity) { return TEX; }

    /** Набор четырёхугольников с номером опорной точки (для света). */
    static final class Mesh {
        float[] v = new float[1024];
        int[] sample = new int[128];
        int quads;
        int[] lights = new int[0];
        long lit = Long.MIN_VALUE / 2;
        double[] samplePos = new double[0];

        void quad(int s, float nx, float ny, float nz, float u0, float v0, float u1, float v1,
                  float... p) {
            int at = quads * 20;
            if (at + 20 > v.length) v = Arrays.copyOf(v, v.length * 2);
            if (quads >= sample.length) sample = Arrays.copyOf(sample, sample.length * 2);
            float[] us = {u0, u1, u1, u0}, vs = {v0, v0, v1, v1};
            for (int i = 0; i < 4; i++) {
                v[at + i * 5] = p[i * 3];
                v[at + i * 5 + 1] = p[i * 3 + 1];
                v[at + i * 5 + 2] = p[i * 3 + 2];
                v[at + i * 5 + 3] = us[i];
                v[at + i * 5 + 4] = vs[i];
            }
            // нормаль храним в отдельном массиве
            normals = grow(normals, quads * 3 + 3);
            normals[quads * 3] = nx;
            normals[quads * 3 + 1] = ny;
            normals[quads * 3 + 2] = nz;
            sample[quads++] = s;
        }

        float[] normals = new float[384];

        private static float[] grow(float[] a, int need) {
            return need <= a.length ? a : Arrays.copyOf(a, Math.max(need, a.length * 2));
        }
    }

    /** Ячейка текстуры 64x32: колонка, строка → границы UV. */
    private static float tu(int col) { return col * 0.25f; }

    private static float tv(int row) { return row * 0.5f; }

    /** Параллелепипед, повёрнутый вдоль пути: центр (cx,cz), вперёд (fx,fz), вбок (sx,sz). */
    private static void box(Mesh m, int sample, double cx, double cz, double fx, double fz, double sx, double sz,
                            double hl, double hw, double y0, double y1, int col, int row) {
        float u0 = tu(col), u1 = tu(col + 1), v0 = tv(row), v1 = tv(row + 1);
        // углы: (+f,+s) (+f,-s) (-f,-s) (-f,+s)
        double[][] c = {{hl, hw}, {hl, -hw}, {-hl, -hw}, {-hl, hw}};
        float[] x = new float[4], z = new float[4];
        for (int i = 0; i < 4; i++) {
            x[i] = (float) (cx + fx * c[i][0] + sx * c[i][1]);
            z[i] = (float) (cz + fz * c[i][0] + sz * c[i][1]);
        }
        float a = (float) y0, b = (float) y1;
        m.quad(sample, 0, 1, 0, u0, v0, u1, v1, x[0], b, z[0], x[1], b, z[1], x[2], b, z[2], x[3], b, z[3]);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float nx = (float) ((i == 0 ? fx : i == 2 ? -fx : i == 1 ? -sx : sx));
            float nz = (float) ((i == 0 ? fz : i == 2 ? -fz : i == 1 ? -sz : sz));
            m.quad(sample, nx, 0, nz, u0, v0, u1, v1, x[i], b, z[i], x[j], b, z[j], x[j], a, z[j], x[i], a, z[i]);
        }
    }

    private static Mesh build(TrackEntity e) {
        Mesh m = new Mesh();
        double len = e.len();
        int n = Math.max(1, (int) Math.ceil(len / STEP - 1e-9));
        double yo = (e.getUuid().hashCode() & 7) * 0.003;
        double[] cx = new double[n + 1], cy = new double[n + 1], cz = new double[n + 1], sx = new double[n + 1], sz = new double[n + 1];
        m.samplePos = new double[(n + 1) * 3];
        for (int i = 0; i <= n; i++) {
            double s = Math.min(len, i * len / n);
            double[] p = e.at(s);
            cx[i] = p[0] - e.getX();
            cy[i] = p[1] - e.getY() + yo;
            cz[i] = p[2] - e.getZ();
            sx[i] = -Math.cos(p[3]);
            sz[i] = -Math.sin(p[3]);
            m.samplePos[i * 3] = p[0];
            m.samplePos[i * 3 + 1] = p[1];
            m.samplePos[i * 3 + 2] = p[2];
        }
        float gu0 = tu(0), gu1 = tu(1), gv0 = tv(0), gv1 = tv(1);
        double wt = 1.3, wb = 1.65, half = TrackGeo.GAUGE / 2, rw = 0.06;
        for (int i = 0; i < n; i++) {
            int j = i + 1;
            // щебень: верх тремя полосами и два откоса
            for (int k = 0; k < 3; k++) {
                double o0 = -wt + k * wt * 2 / 3, o1 = -wt + (k + 1) * wt * 2 / 3;
                m.quad(i, 0, 1, 0, gu0, gv0, gu1, gv1,
                    (float) (cx[i] + sx[i] * o0), (float) (cy[i] + BALLAST), (float) (cz[i] + sz[i] * o0),
                    (float) (cx[i] + sx[i] * o1), (float) (cy[i] + BALLAST), (float) (cz[i] + sz[i] * o1),
                    (float) (cx[j] + sx[j] * o1), (float) (cy[j] + BALLAST), (float) (cz[j] + sz[j] * o1),
                    (float) (cx[j] + sx[j] * o0), (float) (cy[j] + BALLAST), (float) (cz[j] + sz[j] * o0));
            }
            for (int side = -1; side <= 1; side += 2) {
                m.quad(i, (float) (sx[i] * side * 0.7), 0.7f, (float) (sz[i] * side * 0.7), gu0, gv0, gu1, gv1,
                    (float) (cx[i] + sx[i] * wb * side), (float) cy[i], (float) (cz[i] + sz[i] * wb * side),
                    (float) (cx[i] + sx[i] * wt * side), (float) (cy[i] + BALLAST), (float) (cz[i] + sz[i] * wt * side),
                    (float) (cx[j] + sx[j] * wt * side), (float) (cy[j] + BALLAST), (float) (cz[j] + sz[j] * wt * side),
                    (float) (cx[j] + sx[j] * wb * side), (float) cy[j], (float) (cz[j] + sz[j] * wb * side));
            }
            // рельсы: верх и две боковины
            float su0 = tu(2), su1 = tu(3), sv0 = tv(0), sv1 = tv(1);
            for (int side = -1; side <= 1; side += 2) {
                double a = half * side - rw, b = half * side + rw;
                float y0i = (float) (cy[i] + SLEEPER_TOP), y1i = (float) (cy[i] + RAIL_TOP);
                float y0j = (float) (cy[j] + SLEEPER_TOP), y1j = (float) (cy[j] + RAIL_TOP);
                m.quad(i, 0, 1, 0, su0, sv0, su1, sv1,
                    (float) (cx[i] + sx[i] * a), y1i, (float) (cz[i] + sz[i] * a),
                    (float) (cx[i] + sx[i] * b), y1i, (float) (cz[i] + sz[i] * b),
                    (float) (cx[j] + sx[j] * b), y1j, (float) (cz[j] + sz[j] * b),
                    (float) (cx[j] + sx[j] * a), y1j, (float) (cz[j] + sz[j] * a));
                for (int w = -1; w <= 1; w += 2) {
                    double o = w < 0 ? a : b;
                    m.quad(i, (float) (sx[i] * w), 0, (float) (sz[i] * w), su0, sv0, su1, sv1,
                        (float) (cx[i] + sx[i] * o), y0i, (float) (cz[i] + sz[i] * o),
                        (float) (cx[i] + sx[i] * o), y1i, (float) (cz[i] + sz[i] * o),
                        (float) (cx[j] + sx[j] * o), y1j, (float) (cz[j] + sz[j] * o),
                        (float) (cx[j] + sx[j] * o), y0j, (float) (cz[j] + sz[j] * o));
                }
            }
        }
        // шпалы
        for (double s = 0.3; s < len - 0.1; s += SLEEPER_GAP) {
            double[] p = e.at(s);
            double fx = TrackGeo.dx(p[3]), fz = TrackGeo.dz(p[3]);
            int idx = (int) Math.round(s / len * n);
            double y = p[1] - e.getY() + yo;
            box(m, idx, p[0] - e.getX(), p[2] - e.getZ(), fx, fz, -Math.cos(p[3]), -Math.sin(p[3]),
                0.14, 1.15, y + BALLAST, y + SLEEPER_TOP, 1, 0);
        }
        // указатели стрелок
        for (int end = 0; end < 2; end++) {
            boolean start = end == 0;
            if (!e.flag(start ? TrackEntity.SWITCH_START : TrackEntity.SWITCH_END)) continue;
            boolean off = e.flag(start ? TrackEntity.OFF_START : TrackEntity.OFF_END);
            int lampCol = off ? 1 : 0;
            double s = start ? Math.min(1.4, len / 2) : Math.max(len - 1.4, len / 2);
            double[] p = e.at(s);
            double fx = TrackGeo.dx(p[3]), fz = TrackGeo.dz(p[3]);
            double sx0 = -Math.cos(p[3]), sz0 = -Math.sin(p[3]);
            double y = p[1] - e.getY() + yo;
            double bx = p[0] - e.getX(), bz = p[2] - e.getZ();
            box(m, -1, bx, bz, fx, fz, sx0, sz0, 0.3, 0.3, y + SLEEPER_TOP, y + SLEEPER_TOP + 0.05, lampCol, 1);
            double px = bx + sx0 * 1.55, pz = bz + sz0 * 1.55;
            box(m, 0, px, pz, fx, fz, sx0, sz0, 0.06, 0.06, y, y + 0.8, 3, 0);
            box(m, -1, px, pz, fx, fz, sx0, sz0, 0.14, 0.14, y + 0.8, y + 1.08, lampCol, 1);
        }
        return m;
    }

    private static void refreshLight(Mesh m, TrackEntity e) {
        long now = e.getWorld().getTime();
        if (m.lights.length != m.samplePos.length / 3 || now - m.lit > 40) {
            int n = m.samplePos.length / 3;
            if (m.lights.length != n) m.lights = new int[n];
            BlockPos.Mutable pos = new BlockPos.Mutable();
            for (int i = 0; i < n; i++) {
                pos.set(m.samplePos[i * 3], m.samplePos[i * 3 + 1] + 0.5, m.samplePos[i * 3 + 2]);
                m.lights[i] = WorldRenderer.getLightmapCoordinates(e.getWorld(), pos);
            }
            m.lit = now;
        }
    }

    @Override public void render(TrackEntity e, float yaw, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light) {
        Mesh m;
        if (e.renderCache instanceof Mesh cached) m = cached;
        else {
            m = build(e);
            e.renderCache = m;
        }
        refreshLight(m, e);
        VertexConsumer out = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX));
        MatrixStack.Entry entry = matrices.peek();
        for (int q = 0; q < m.quads; q++) {
            int s = m.sample[q];
            int l = s < 0 ? FULL : m.lights[Math.min(s, m.lights.length - 1)];
            float nx = m.normals[q * 3], ny = m.normals[q * 3 + 1], nz = m.normals[q * 3 + 2];
            for (int i = 0; i < 4; i++) {
                int at = q * 20 + i * 5;
                out.vertex(entry, m.v[at], m.v[at + 1], m.v[at + 2]).color(255, 255, 255, 255)
                    .texture(m.v[at + 3], m.v[at + 4]).overlay(OverlayTexture.DEFAULT_UV).light(l)
                    .normal(entry, nx, ny, nz);
            }
        }
    }
}
