package cars.fyevul;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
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

    /** Очередь вершин по материалам: всё считается на процессоре и отправляется одним куском на материал. */
    private static final class Batch {
        static final int STRIDE = 13;
        final float[][] data = new float[Mesh.COUNT][];
        final int[] size = new int[Mesh.COUNT];
        final boolean inside;
        final Vector3f tmp = new Vector3f(), tmpN = new Vector3f();

        Batch(boolean inside) { this.inside = inside; }

        void add(Mesh mesh, MatrixStack matrices, int light, float mul) {
            Matrix4f pos = matrices.peek().getPositionMatrix();
            Matrix3f nor = matrices.peek().getNormalMatrix();
            float lightBits = Float.intBitsToFloat(light);
            for (Mesh.Quad q : mesh.quads) {
                int mat = q.mat();
                int argb = q.color();
                float alpha = (argb >>> 24) == 0 ? 1f : (argb >>> 24) / 255f;
                if (mat == Mesh.GLASS && inside) {
                    mat = Mesh.GLASS_IN;
                    alpha = 0.22f;
                }
                float r = (argb >> 16 & 255) / 255f * mul, g = (argb >> 8 & 255) / 255f * mul, b = (argb & 255) / 255f * mul;
                nor.transform(q.n()[0], q.n()[1], q.n()[2], tmpN);
                float[] buf = data[mat];
                int at = size[mat];
                if (buf == null) buf = data[mat] = new float[STRIDE * 4 * 64];
                if (at + STRIDE * 4 > buf.length) buf = data[mat] = java.util.Arrays.copyOf(buf, buf.length * 2);
                for (int i = 0; i < 4; i++) {
                    pos.transformPosition(q.p()[i * 3], q.p()[i * 3 + 1], q.p()[i * 3 + 2], tmp);
                    buf[at++] = tmp.x;
                    buf[at++] = tmp.y;
                    buf[at++] = tmp.z;
                    buf[at++] = q.uv()[i * 2];
                    buf[at++] = q.uv()[i * 2 + 1];
                    buf[at++] = r;
                    buf[at++] = g;
                    buf[at++] = b;
                    buf[at++] = alpha;
                    buf[at++] = tmpN.x;
                    buf[at++] = tmpN.y;
                    buf[at++] = tmpN.z;
                    buf[at++] = lightBits;
                }
                size[mat] = at;
            }
        }

        void flush(VertexConsumerProvider provider) {
            for (int mat = 0; mat < Mesh.COUNT; mat++) {
                if (size[mat] == 0) continue;
                if (mat == Mesh.GLASS_IN) continue; // прозрачное рисуется последним
                emit(provider, mat, RenderLayer.getEntityCutoutNoCull(TEXTURES[mat]));
            }
            if (size[Mesh.GLASS_IN] > 0) emit(provider, Mesh.GLASS_IN, RenderLayer.getEntityTranslucent(TEXTURES[Mesh.GLASS_IN]));
        }

        private void emit(VertexConsumerProvider provider, int mat, RenderLayer layer) {
            VertexConsumer out = provider.getBuffer(layer);
            float[] d = data[mat];
            for (int at = 0; at < size[mat]; at += STRIDE) {
                out.vertex(d[at], d[at + 1], d[at + 2]).color(d[at + 5], d[at + 6], d[at + 7], d[at + 8])
                    .texture(d[at + 3], d[at + 4]).overlay(OverlayTexture.DEFAULT_UV)
                    .light(Float.floatToRawIntBits(d[at + 12])).normal(d[at + 9], d[at + 10], d[at + 11]);
            }
        }
    }

    private static final Identifier[] TEXTURES = new Identifier[Mesh.COUNT];

    static {
        for (int i = 0; i < Mesh.COUNT; i++) TEXTURES[i] = Cars.id("textures/entity/" + Mesh.NAMES[i] + ".png");
    }

    /** Сидит ли в этой машине тот, кто сейчас смотрит (от первого лица) — тогда видно салон и стёкла прозрачны. */
    /** Только для проверочных снимков: салон виден снаружи. */
    static boolean xray;

    private static boolean seenFromInside(CarEntity car) {
        if (xray) return true;
        MinecraftClient client = MinecraftClient.getInstance();
        Entity camera = client.getCameraEntity();
        return camera != null && camera.getVehicle() == car && client.options.getPerspective().isFirstPerson();
    }

    @Override public void render(CarEntity car, float yaw, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider consumers, int light) {
        Models.Model model = car.model();
        String mat = car.material();
        CarModels.Spec spec = CarModels.spec(model);
        boolean inside = seenFromInside(car);
        Batch solid = new Batch(inside);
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

        solid.add(CarModels.cached("body:" + model.id() + mat, () -> truck ? CarModels.truckBody(model, paint) : CarModels.carBody(model, paint)),
            matrices, light, 1f);
        Mesh headMesh = CarModels.cached("head:" + model.id(), () -> truck ? CarModels.truckHead() : CarModels.carHead(model));
        Mesh tailMesh = CarModels.cached("tail:" + model.id(), () -> truck ? CarModels.truckTail() : CarModels.carTail(model));
        solid.add(headMesh, matrices, head ? FULL : light, head ? 1f : 0.5f);
        solid.add(tailMesh, matrices, head || brake ? FULL : light, brake ? 1f : head ? 0.7f : 0.45f);
        for (boolean side : new boolean[] {true, false}) {
            boolean on = side ? left : right;
            solid.add(CarModels.cached("sig" + side + model.id(),
                () -> truck ? CarModels.truckSignal(side) : CarModels.carSignal(model, side)),
                matrices, on ? FULL : light, on ? 1f : 0.45f);
        }

        Mesh wheel = CarModels.cached("wheel" + spec.radius, () -> CarModels.wheel(spec.radius, spec.width));
        for (int i = 0; i < spec.wheels.length; i++) {
            matrices.push();
            matrices.translate(spec.wheels[i][0], spec.radius, spec.wheels[i][1]);
            if (spec.wheels[i][1] > 1) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(steer * 28));
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(spin));
            solid.add(wheel, matrices, light, 1f);
            matrices.pop();
        }

        Mesh wiperMesh = CarModels.cached("wiper" + spec.wiperLength, () -> CarModels.wiper(spec.wiperLength));
        float sweep = (float) (Math.sin(wiper) * 0.5 + 0.5) * 70f;
        for (double[] at : spec.wipers) {
            matrices.push();
            matrices.translate(at[0], at[1] + 0.01, at[2] + 0.01);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) -spec.windshieldTilt));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-sweep));
            solid.add(wiperMesh, matrices, light, 1f);
            matrices.pop();
        }

        if (inside) interior(car, spec, matrices, solid, light, steer);

        if (truck) trailer(car, yaw, tickDelta, matrices, solid, light, head, brake, left, right, mat, spin);

        matrices.pop();
        solid.flush(consumers);
    }

    /** Прицеп, стоящий отдельно: та же модель, что и за тягачом, только без движения. */
    static final class Standalone extends EntityRenderer<TrailerEntity> {
        Standalone(EntityRendererFactory.Context context) { super(context); }

        @Override public Identifier getTexture(TrailerEntity entity) { return FLAT; }

        @Override public boolean shouldRender(TrailerEntity entity, Frustum frustum, double x, double y, double z) {
            return true;
        }

        @Override public void render(TrailerEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light) {
            Models.Trailer type = Models.trailer(entity.kind());
            String mat = entity.material();
            Batch solid = new Batch(false);
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
            matrices.translate(0, 0, TrailerEntity.OFFSET);
            solid.add(CarModels.cached("tframe", CarModels::trailerFrame), matrices, light, 1f);
            solid.add(CarModels.cached("tbody" + type.id() + mat, () -> CarModels.trailerBody(type, mat)), matrices, light, 1f);
            solid.add(CarModels.cached("ttail", CarModels::trailerTail), matrices, light, 0.45f);
            solid.add(CarModels.cached("tsigL", () -> CarModels.trailerSignal(true)), matrices, light, 0.45f);
            solid.add(CarModels.cached("tsigR", () -> CarModels.trailerSignal(false)), matrices, light, 0.45f);
            Mesh wheel = CarModels.cached("twheel", () -> CarModels.wheel(CarModels.TRAILER_RADIUS, CarModels.TRAILER_WIDTH));
            for (double[] w : CarModels.TRAILER_WHEELS) {
                matrices.push();
                matrices.translate(w[0], CarModels.TRAILER_RADIUS, w[1]);
                solid.add(wheel, matrices, light, 1f);
                matrices.pop();
            }
            matrices.pop();
            solid.flush(consumers);
        }
    }

    private void interior(CarEntity car, CarModels.Spec spec, MatrixStack matrices, Batch solid, int light,
                          float steer) {
        boolean truck = car.model().truck();
        Models.Model model = car.model();
        String key = truck ? "true" : model.id();
        solid.add(CarModels.cached("in:" + key, () -> truck ? CarModels.truckInterior() : CarModels.carInterior(model)), matrices, light, 1f);
        solid.add(CarModels.cached("lining:" + key, () -> truck ? CarModels.truckLining() : CarModels.carLining(model)), matrices, light, 1f);
        matrices.push();
        matrices.translate(spec.wheelAt[0], spec.wheelAt[1], spec.wheelAt[2]);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) spec.wheelTilt));
        double length = spec.column;
        solid.add(CarModels.cached("column" + truck + length, () -> CarModels.column(length, truck ? 0.05 : 0.035)),
            matrices, light, 1f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-steer * 90));
        solid.add(CarModels.cached("steer" + truck, () -> CarModels.steering(truck ? 0.3 : 0.2)), matrices, light, 1f);
        matrices.pop();
        double top = Perf.of(car.model()).top;
        double ratio = Math.min(1.0, Math.abs(car.visSpeed) / top);
        double fuel = Math.min(1.0, car.fuel() / (double) car.model().tank());
        Mesh needle = CarModels.cached("needle" + truck, () -> CarModels.needle(truck ? 0.1 : 0.08));
        matrices.push();
        matrices.translate(spec.speedAt[0], spec.speedAt[1], spec.speedAt[2] - 0.004);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) (-135 + ratio * 270)));
        solid.add(needle, matrices, FULL, 1f);
        matrices.pop();
        matrices.push();
        matrices.translate(spec.fuelAt[0], spec.fuelAt[1], spec.fuelAt[2] - 0.004);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) (-60 + fuel * 120)));
        solid.add(needle, matrices, FULL, 1f);
        matrices.pop();
    }

    private void trailer(CarEntity car, float yaw, float tickDelta, MatrixStack matrices, Batch solid,
                         int light, boolean head, boolean brake, boolean left, boolean right, String mat, float spin) {
        if (car.trailerId().isEmpty()) return;
        Models.Trailer type = Models.trailer(car.trailerId());
        String tmat = car.trailerMaterial();
        float trailerYaw = MathHelper.lerp(tickDelta, car.prevVisTrailer, car.visTrailer);
        matrices.push();
        matrices.translate(0, 0, CarModels.KINGPIN);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw - trailerYaw));
        solid.add(CarModels.cached("tframe", CarModels::trailerFrame), matrices, light, 1f);
        solid.add(CarModels.cached("tbody" + type.id() + tmat, () -> CarModels.trailerBody(type, tmat)), matrices, light, 1f);
        solid.add(CarModels.cached("ttail", CarModels::trailerTail), matrices, head || brake ? FULL : light, brake ? 1f : head ? 0.7f : 0.45f);
        solid.add(CarModels.cached("tsigL", () -> CarModels.trailerSignal(true)), matrices, left ? FULL : light, left ? 1f : 0.45f);
        solid.add(CarModels.cached("tsigR", () -> CarModels.trailerSignal(false)), matrices, right ? FULL : light, right ? 1f : 0.45f);
        Mesh wheel = CarModels.cached("twheel", () -> CarModels.wheel(CarModels.TRAILER_RADIUS, CarModels.TRAILER_WIDTH));
        for (double[] w : CarModels.TRAILER_WHEELS) {
            matrices.push();
            matrices.translate(w[0], CarModels.TRAILER_RADIUS, w[1]);
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(spin * 1.1f));
            solid.add(wheel, matrices, light, 1f);
            matrices.pop();
        }
        matrices.pop();
    }
}
