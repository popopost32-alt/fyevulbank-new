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
    private static final int FULL = LightmapTextureManager.MAX_LIGHT_COORDINATE;

    TrainRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override public Identifier getTexture(TrainEntity entity) { return TEX; }

    @Override public void render(TrainEntity e, float yaw, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light) {
        TrainShapes.Mesh mesh = TrainShapes.mesh(e.model());
        int[] colors = TrainShapes.FIXED.clone();
        colors[TrainShapes.BODY] = e.main();
        colors[TrainShapes.STRIPE] = e.stripe();
        colors[TrainShapes.ROOF] = e.roof();
        colors[TrainShapes.UNDER] = e.under();
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(e.getPitch(tickDelta)));
        VertexConsumer out = consumers.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX));
        MatrixStack.Entry entry = matrices.peek();
        for (int q = 0; q < mesh.q; q++) {
            int role = mesh.role[q];
            int c = colors[role];
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            int l = role == TrainShapes.LAMP || role == TrainShapes.RED ? FULL : light;
            float nx = mesh.n[q * 3], ny = mesh.n[q * 3 + 1], nz = mesh.n[q * 3 + 2];
            for (int i = 0; i < 4; i++) {
                int at = q * 20 + i * 5;
                out.vertex(entry, mesh.v[at], mesh.v[at + 1], mesh.v[at + 2]).color(r, g, b, 255)
                    .texture(mesh.v[at + 3], mesh.v[at + 4]).overlay(OverlayTexture.DEFAULT_UV).light(l)
                    .normal(entry, nx, ny, nz);
            }
        }
        matrices.pop();
    }
}
