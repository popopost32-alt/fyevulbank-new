package phone.fyevul;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Matrix4f;

/** Рисует провисающий кабель от блока зарядки до руки игрока. */
final class SocketRenderer implements BlockEntityRenderer<SocketEntity> {
    private static final int PARTS = 24;
    static volatile int frames;
    private static final float HALF = 0.022f;

    @Override public void render(SocketEntity socket, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light, int overlay) {
        if (socket.getWorld() == null || socket.holder() == null
            || !socket.getCachedState().isOf(Phones.SOCKET)
            || !socket.getCachedState().get(SocketBlock.CABLE)) return;
        PlayerEntity player = socket.getWorld().getPlayerByUuid(socket.holder());
        if (player == null) return;

        frames++;
        Vec3d start = SocketEntity.port(socket.getPos(), socket.getCachedState());
        Vec3d line = player.getLeashPos(tickDelta).subtract(start);
        double slack = Math.max(0, SocketEntity.LENGTH - line.length());
        double sag = Math.min(0.7, slack * 0.12);
        boolean tight = line.length() > SocketEntity.LENGTH - 1.5; // красный: скоро отсоединится

        matrices.push();
        matrices.translate(start.x - socket.getPos().getX(), start.y - socket.getPos().getY(),
            start.z - socket.getPos().getZ());
        Vec3d side = new Vec3d(-line.z, 0, line.x);
        side = side.lengthSquared() < 1.0e-6 ? new Vec3d(HALF, 0, 0) : side.normalize().multiply(HALF);
        float[] heights = heights(socket, start, line, sag);
        ribbon(consumers, matrices, line, heights, side, tight, light);
        ribbon(consumers, matrices, line, heights, new Vec3d(0, HALF, 0), tight, light);
        matrices.pop();
    }

    /** Высота точек кабеля: там, где он провис бы сквозь пол, он лежит на полу. */
    private static float[] heights(SocketEntity socket, Vec3d start, Vec3d line, double sag) {
        float[] heights = new float[PARTS + 1];
        for (int i = 0; i <= PARTS; i++) {
            double t = (double) i / PARTS;
            double y = start.y + line.y * t - sag * 4 * t * (1 - t);
            BlockPos at = BlockPos.ofFloored(start.x + line.x * t, y, start.z + line.z * t);
            VoxelShape shape = socket.getWorld().getBlockState(at).getCollisionShape(socket.getWorld(), at);
            if (!shape.isEmpty()) {
                double top = at.getY() + shape.getMax(Direction.Axis.Y) + HALF;
                if (top > y && top - y < 0.8) y = top;
            }
            heights[i] = (float) (y - start.y);
        }
        return heights;
    }

    private static void ribbon(VertexConsumerProvider consumers, MatrixStack matrices, Vec3d line,
                               float[] heights, Vec3d side, boolean tight, int light) {
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getLeash());
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        for (int i = 0; i <= PARTS; i++) {
            float t = (float) i / PARTS;
            float x = (float) (line.x * t);
            float y = heights[i];
            float z = (float) (line.z * t);
            float shade = i % 2 == 0 ? 1.0f : 0.85f;
            float r = (tight ? 0.80f : 0.16f) * shade;
            float g = (tight ? 0.12f : 0.17f) * shade;
            float b = (tight ? 0.10f : 0.20f) * shade;
            buffer.vertex(matrix, x - (float) side.x, y - (float) side.y, z - (float) side.z)
                .color(r, g, b, 1f).light(light);
            buffer.vertex(matrix, x + (float) side.x, y + (float) side.y, z + (float) side.z)
                .color(r, g, b, 1f).light(light);
        }
    }

    @Override public boolean rendersOutsideBoundingBox(SocketEntity socket) { return true; }
}
