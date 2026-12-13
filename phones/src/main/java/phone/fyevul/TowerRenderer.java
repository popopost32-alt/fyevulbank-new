package phone.fyevul;

import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.client.util.math.MatrixStack;

/** Рисует вышку целиком от блока-основания, а также её модель в инвентаре. */
final class TowerRenderer implements BlockEntityRenderer<Towers.TowerEntity> {
    private static final List<List<TowerShapes.Quad>> PLACED = List.of(
        TowerShapes.build(0, 1f), TowerShapes.build(1, 1f), TowerShapes.build(2, 1f));
    // в инвентаре тонкие детали делаются толще, иначе их не видно
    private static final List<List<TowerShapes.Quad>> ITEM = List.of(
        TowerShapes.build(0, 1.6f), TowerShapes.build(1, 2.5f), TowerShapes.build(2, 2.8f));
    private static final float[] ITEM_HEIGHT = {5.5f, 21f, 31.5f};
    private static final float[] ITEM_STRETCH = {2.2f, 3.2f, 2.0f};

    static void register() {
        BlockEntityRendererFactories.register(Towers.entity, context -> new TowerRenderer());
        for (int kind = 0; kind < 3; kind++) {
            int k = kind;
            BuiltinItemRendererRegistry.INSTANCE.register(Towers.ITEMS[kind],
                (stack, mode, matrices, consumers, light, overlay) -> {
                    matrices.push();
                    matrices.translate(0.5, 0, 0.5);
                    float scale = 1f / ITEM_HEIGHT[k];
                    matrices.scale(scale * ITEM_STRETCH[k], scale, scale * ITEM_STRETCH[k]);
                    draw(ITEM.get(k), matrices, consumers, light, overlay);
                    matrices.pop();
                });
        }
    }

    private static void draw(List<TowerShapes.Quad> quads, MatrixStack matrices,
                             VertexConsumerProvider consumers, int light, int overlay) {
        VertexConsumer buffer = consumers.getBuffer(
            RenderLayer.getEntityCutoutNoCull(Phones.id("textures/block/flat.png")));
        MatrixStack.Entry entry = matrices.peek();
        for (TowerShapes.Quad quad : quads) {
            float[] p = quad.points();
            float ax = p[6] - p[0], ay = p[7] - p[1], az = p[8] - p[2];
            float bx = p[9] - p[3], by = p[10] - p[4], bz = p[11] - p[5];
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length < 1.0e-8f) continue;
            float r = (quad.color() >> 16 & 255) / 255f, g = (quad.color() >> 8 & 255) / 255f,
                b = (quad.color() & 255) / 255f;
            int lit = quad.glow() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
            for (int i = 0; i < 4; i++) {
                buffer.vertex(entry.getPositionMatrix(), p[i * 3], p[i * 3 + 1], p[i * 3 + 2])
                    .color(r, g, b, 1f).texture(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0)
                    .overlay(overlay).light(lit).normal(entry, nx / length, ny / length, nz / length);
            }
        }
    }

    @Override public void render(Towers.TowerEntity tower, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light, int overlay) {
        if (!(tower.getCachedState().getBlock() instanceof Towers.Core core)) return;
        frames++;
        matrices.push();
        matrices.translate(0.5, 0, 0.5);
        draw(PLACED.get(core.kind), matrices, consumers, light, overlay);
        matrices.pop();
    }

    static volatile int frames; // для проверки, что вышка действительно рисуется

    @Override public boolean rendersOutsideBoundingBox(Towers.TowerEntity tower) { return true; }
    @Override public int getRenderDistance() { return 256; }
}
