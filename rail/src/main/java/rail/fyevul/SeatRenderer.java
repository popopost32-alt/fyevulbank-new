package rail.fyevul;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Место не рисуется. */
final class SeatRenderer extends EntityRenderer<SeatEntity> {
    SeatRenderer(EntityRendererFactory.Context context) { super(context); }

    @Override public Identifier getTexture(SeatEntity entity) { return TrainRenderer.TEX; }

    @Override public void render(SeatEntity e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider consumers, int light) {}
}
