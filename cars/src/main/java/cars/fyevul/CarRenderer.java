package cars.fyevul;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/** Рисует машину: снаружи коробки, а пока внутри кто-то сидит — ещё и салон с приборами. */
final class CarRenderer extends EntityRenderer<CarEntity> {
    private static final Identifier FLAT = Cars.id("textures/entity/flat.png");
    private static final int FULL = LightmapTextureManager.MAX_LIGHT_COORDINATE;

    CarRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override public Identifier getTexture(CarEntity entity) { return FLAT; }

    @Override public boolean shouldRender(CarEntity entity, Frustum frustum, double x, double y, double z) {
        return true; // прицеп далеко выходит за габариты сущности
    }

    /** Слой рисования: буфер берётся заново при каждой отрисовке, иначе смена слоя закрывает старый буфер. */
    private record Layer(VertexConsumerProvider provider, RenderLayer layer) {}

    private static void draw(Mesh mesh, MatrixStack matrices, Layer target, int light, float mul) {
        VertexConsumer buffer = target.provider().getBuffer(target.layer());
        MatrixStack.Entry entry = matrices.peek();
        for (Mesh.Quad quad : mesh.quads) {
            float[] p = quad.points();
            float ax = p[6] - p[0], ay = p[7] - p[1], az = p[8] - p[2];
            float bx = p[9] - p[3], by = p[10] - p[4], bz = p[11] - p[5];
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length < 1.0e-8f) continue;
            int argb = quad.color();
            float alpha = (argb >>> 24) == 0 ? 1f : (argb >>> 24) / 255f;
            float r = (argb >> 16 & 255) / 255f * mul, g = (argb >> 8 & 255) / 255f * mul, b = (argb & 255) / 255f * mul;
            for (int i = 0; i < 4; i++) {
                buffer.vertex(entry.getPositionMatrix(), p[i * 3], p[i * 3 + 1], p[i * 3 + 2])
                    .color(r, g, b, alpha).texture(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0)
                    .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx / length, ny / length, nz / length);
            }
        }
    }

    @Override public void render(CarEntity car, float yaw, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light) {
        Models.Model model = car.model();
        String mat = car.material();
        CarModels.Spec spec = CarModels.spec(model);
        Layer solid = new Layer(consumers, RenderLayer.getEntityCutoutNoCull(FLAT));
        Layer glass = new Layer(consumers, RenderLayer.getEntityTranslucent(FLAT));
        int paint = CarModels.paint(model, mat);
        boolean truck = model.truck();
        float spin = MathHelper.lerp(tickDelta, car.prevSpin, car.spin);
        float steer = MathHelper.lerp(tickDelta, car.prevSteer, car.steer);
        float wiper = MathHelper.lerp(tickDelta, car.prevWiper, car.wiper);
        boolean head = car.flag(CarEntity.HEAD), brake = car.braking && car.engineOn();
        boolean blink = car.age / 6 % 2 == 0;
        boolean left = car.flag(CarEntity.LEFT) && blink, right = car.flag(CarEntity.RIGHT) && blink;

        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));

        draw(CarModels.cached("body:" + model.id() + mat, () -> truck ? CarModels.truckBody(paint) : CarModels.carBody(paint)),
            matrices, solid, light, 1f);
        Mesh headMesh = CarModels.cached("head:" + model.id(), () -> truck ? CarModels.truckHead() : CarModels.carHead());
        Mesh tailMesh = CarModels.cached("tail:" + model.id(), () -> truck ? CarModels.truckTail() : CarModels.carTail());
        draw(headMesh, matrices, solid, head ? FULL : light, head ? 1f : 0.5f);
        draw(tailMesh, matrices, solid, head || brake ? FULL : light, brake ? 1f : head ? 0.7f : 0.45f);
        for (boolean side : new boolean[] {true, false}) {
            boolean on = side ? left : right;
            draw(CarModels.cached("sig" + side + model.id(),
                () -> truck ? CarModels.truckSignal(side) : CarModels.carSignal(side)),
                matrices, solid, on ? FULL : light, on ? 1f : 0.45f);
        }

        Mesh wheel = CarModels.cached("wheel" + spec.radius, () -> CarModels.wheel(spec.radius, spec.width));
        for (int i = 0; i < spec.wheels.length; i++) {
            matrices.push();
            matrices.translate(spec.wheels[i][0], spec.radius, spec.wheels[i][1]);
            if (spec.wheels[i][1] > 1) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(steer * 28));
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(spin));
            draw(wheel, matrices, solid, light, 1f);
            matrices.pop();
        }

        Mesh wiperMesh = CarModels.cached("wiper" + spec.wiperLength, () -> CarModels.wiper(spec.wiperLength));
        float sweep = (float) (Math.sin(wiper) * 0.5 + 0.5) * 70f;
        for (double[] at : spec.wipers) {
            matrices.push();
            matrices.translate(at[0], at[1], at[2]);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-sweep));
            draw(wiperMesh, matrices, solid, light, 1f);
            matrices.pop();
        }

        if (car.hasPassengers()) interior(car, spec, matrices, solid, light, steer);

        if (truck) trailer(car, yaw, tickDelta, matrices, solid, light, head, brake, left, right, mat, spin);

        draw(CarModels.cached("glass:" + model.id(), () -> truck ? CarModels.truckGlass() : CarModels.carGlass()),
            matrices, glass, light, 1f);
        if (head) {
            for (double s : new double[] {-1, 1}) {
                double[] at = truck ? new double[] {s * 1.2, 1.6, 2.6} : new double[] {s * 0.9, 0.82, 2.55};
                draw(CarModels.cached("beam" + model.id() + s, () -> CarModels.beam(at[0], at[1], at[2])),
                    matrices, glass, FULL, 1f);
            }
        }
        matrices.pop();
    }

    private void interior(CarEntity car, CarModels.Spec spec, MatrixStack matrices, Layer solid, int light,
                          float steer) {
        boolean truck = car.model().truck();
        draw(CarModels.cached("in:" + truck, () -> truck ? CarModels.truckInterior() : CarModels.carInterior()),
            matrices, solid, light, 1f);
        matrices.push();
        matrices.translate(spec.wheelAt[0], spec.wheelAt[1], spec.wheelAt[2]);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) -spec.wheelTilt));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-steer * 90));
        draw(CarModels.cached("steer" + truck, () -> CarModels.steering(truck ? 0.3 : 0.2)), matrices, solid, light, 1f);
        matrices.pop();
        double top = car.model().top();
        double ratio = Math.min(1.0, Math.abs(car.visSpeed) / top);
        double fuel = Math.min(1.0, car.fuel() / (double) car.model().tank());
        Mesh needle = CarModels.cached("needle" + truck, () -> CarModels.needle(truck ? 0.1 : 0.08));
        matrices.push();
        matrices.translate(spec.speedAt[0], spec.speedAt[1], spec.speedAt[2] - 0.004);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) (-135 + ratio * 270)));
        draw(needle, matrices, solid, FULL, 1f);
        matrices.pop();
        matrices.push();
        matrices.translate(spec.fuelAt[0], spec.fuelAt[1], spec.fuelAt[2] - 0.004);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) (-60 + fuel * 120)));
        draw(needle, matrices, solid, FULL, 1f);
        matrices.pop();
    }

    private void trailer(CarEntity car, float yaw, float tickDelta, MatrixStack matrices, Layer solid,
                         int light, boolean head, boolean brake, boolean left, boolean right, String mat, float spin) {
        if (car.trailerId().isEmpty()) return;
        Models.Trailer type = Models.trailer(car.trailerId());
        float trailerYaw = MathHelper.lerp(tickDelta, car.prevVisTrailer, car.visTrailer);
        matrices.push();
        matrices.translate(0, 0, CarModels.KINGPIN);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw - trailerYaw));
        draw(CarModels.cached("tframe", CarModels::trailerFrame), matrices, solid, light, 1f);
        draw(CarModels.cached("tbody" + type.id() + mat, () -> CarModels.trailerBody(type, mat)), matrices, solid, light, 1f);
        draw(CarModels.cached("ttail", CarModels::trailerTail), matrices, solid,
            head || brake ? FULL : light, brake ? 1f : head ? 0.7f : 0.45f);
        draw(CarModels.cached("tsigL", () -> CarModels.trailerSignal(true)), matrices, solid, left ? FULL : light, left ? 1f : 0.45f);
        draw(CarModels.cached("tsigR", () -> CarModels.trailerSignal(false)), matrices, solid, right ? FULL : light, right ? 1f : 0.45f);
        Mesh wheel = CarModels.cached("twheel", () -> CarModels.wheel(CarModels.TRAILER_RADIUS, CarModels.TRAILER_WIDTH));
        for (double[] w : CarModels.TRAILER_WHEELS) {
            matrices.push();
            matrices.translate(w[0], CarModels.TRAILER_RADIUS, w[1]);
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(spin * 1.1f));
            draw(wheel, matrices, solid, light, 1f);
            matrices.pop();
        }
        matrices.pop();
    }
}
