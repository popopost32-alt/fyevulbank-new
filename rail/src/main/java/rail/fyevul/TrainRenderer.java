package rail.fyevul;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/** Рисует вагон или локомотив по готовой сетке TrainShapes в цветах окраски. */
final class TrainRenderer extends EntityRenderer<TrainEntity> {
    static final Identifier TEX = Rail.id("textures/entity/train.png");
    /** Только для проверок: прятать крышу и потолок, чтобы снимать салон сверху. */
    static volatile boolean hideRoof, hideWalls;
    private static final int FULL = LightmapTextureManager.MAX_LIGHT_COORDINATE;

    TrainRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override public Identifier getTexture(TrainEntity entity) { return TEX; }

    /** Рисует четырёхугольники сетки; glass — только стёкла (полупрозрачные) или всё остальное. */
    private static void draw(TrainShapes.Mesh mesh, VertexConsumer out, MatrixStack.Entry entry, int[] colors, int light, boolean glass) {
        int interior = LightmapTextureManager.pack(Math.max(LightmapTextureManager.getBlockLightCoordinates(light), 9),
            LightmapTextureManager.getSkyLightCoordinates(light));
        for (int q = 0; q < mesh.q; q++) {
            int role = mesh.role[q];
            if (hideRoof && (role == TrainShapes.ROOF || role == TrainShapes.CEIL)) continue;
            if (hideWalls && (role == TrainShapes.BODY || role == TrainShapes.LINEN || role == TrainShapes.STRIPE || role == TrainShapes.PANE)) continue;
            if ((role == TrainShapes.PANE) != glass) continue;
            int c = colors[role];
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, a = glass ? 70 : 255;
            int l = role == TrainShapes.LAMP || role == TrainShapes.RED ? FULL : role >= TrainShapes.WOOD && !glass ? interior : light;
            float nx = mesh.n[q * 3], ny = mesh.n[q * 3 + 1], nz = mesh.n[q * 3 + 2];
            for (int i = 0; i < 4; i++) {
                int at = q * 20 + i * 5;
                out.vertex(entry, mesh.v[at], mesh.v[at + 1], mesh.v[at + 2]).color(r, g, b, a)
                    .texture(mesh.v[at + 3], mesh.v[at + 4]).overlay(OverlayTexture.DEFAULT_UV).light(l)
                    .normal(entry, nx, ny, nz);
            }
        }
    }

    @Override public void render(TrainEntity e, float yaw, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light) {
        TrainShapes.Built built = TrainShapes.built(e.model());
        int[] colors = TrainShapes.FIXED.clone();
        colors[TrainShapes.BODY] = e.main();
        colors[TrainShapes.STRIPE] = e.stripe();
        colors[TrainShapes.ROOF] = e.roof();
        colors[TrainShapes.UNDER] = e.under();
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(e.getPitch(tickDelta)));
        // сначала всё непрозрачное, потом стёкла: два слоя нельзя рисовать вперемешку
        for (int pass = 0; pass < 2; pass++) {
            boolean glassPass = pass == 1;
            VertexConsumer out = consumers.getBuffer(glassPass ? RenderLayer.getEntityTranslucent(TEX) : RenderLayer.getEntityCutoutNoCull(TEX));
            draw(built.mesh(), out, matrices.peek(), colors, light, glassPass);
            for (int i = 0; i < built.leaves().length; i++) {
                TrainShapes.Mesh leaf = built.leaves()[i];
                if (leaf == null) continue;
                float open = Math.max(0f, Math.min(1f, e.anim[i] + (e.doorOpen(i) ? 1 : -1) * 0.12f * tickDelta));
                matrices.push();
                if (i < 4) {
                    float side = i < 2 ? -1 : 1, dz = i % 2 == 0 ? -1 : 1;
                    matrices.translate(side * 0.07f * open, 0, dz * 0.95f * open);
                } else {
                    matrices.translate(1.05f * open, 0, (i == 4 ? 1 : -1) * 0.04f * open);
                }
                draw(leaf, out, matrices.peek(), colors, light, glassPass);
                matrices.pop();
            }
            double[] dz = built.doorZ();
            for (int k = 0; k < dz.length; k++) {
                int i = 6 + k;
                float open = Math.max(0f, Math.min(1f, e.anim[i] + (e.doorOpen(i) ? 1 : -1) * 0.12f * tickDelta));
                matrices.push();
                matrices.translate(0, 0, dz[k] + 0.8f * open);
                draw(built.door(), out, matrices.peek(), colors, light, glassPass);
                matrices.pop();
            }
        }
        matrices.pop();
    }
}
