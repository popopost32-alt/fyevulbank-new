package oil.fyevul;

import net.minecraft.item.ItemStack;
import net.minecraft.client.MinecraftClient;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.RotationAxis;

public final class OilClient implements ClientModInitializer {
    static volatile int wellFrames, tankFrames, machineFrames; // для проверки, что всё рисуется

    private static final Shapes BASE = Shapes.wellBase(), BEAM = Shapes.wellBeam(), CRANK = Shapes.wellCrank();
    private static final Shapes[] MACHINES = new Shapes[6];
    static {
        for (int i = 0; i < 5; i++) MACHINES[i] = Shapes.machine(i, Oil.MACHINES[i].product().color);
        MACHINES[5] = Shapes.machine(5, 0x3f8a66);
    }

    /** Шланги перекачки: номер → линия и время последнего обновления. */
    private record Seen(Hoses.Line line, long time) {}
    private static final Map<Integer, Seen> HOSES = new HashMap<>();

    private static void drawHoses(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || HOSES.isEmpty() || context.consumers() == null) return;
        long now = mc.world.getTime();
        HOSES.values().removeIf(seen -> now - seen.time > 12);
        var cam = context.camera().getPos();
        for (Seen seen : HOSES.values()) {
            Hoses.Line l = seen.line;
            double mx = (l.x1() + l.x2()) / 2, mz = (l.z1() + l.z2()) / 2;
            double low = Math.min(l.y1(), l.y2()) - 0.7;
            double[] points = new double[13 * 3];
            for (int i = 0; i <= 12; i++) { // провисающая кривая
                double t = i / 12.0, a = (1 - t) * (1 - t), b = 2 * t * (1 - t), c = t * t;
                points[i * 3] = a * l.x1() + b * mx + c * l.x2() - cam.x;
                points[i * 3 + 1] = Math.max(Math.floor(Math.min(l.y1(), l.y2())) + 0.06,
                    a * l.y1() + b * low + c * l.y2()) - cam.y;
                points[i * 3 + 2] = a * l.z1() + b * mz + c * l.z2() - cam.z;
            }
            draw(Shapes.hose(points), new MatrixStack(), context.consumers(), 15728880,
                net.minecraft.client.render.OverlayTexture.DEFAULT_UV);
        }
    }

    @Override public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Hoses.Line.ID, (payload, context) -> {
            if (context.client().world != null) {
                HOSES.put(payload.id(), new Seen(payload, context.client().world.getTime()));
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(OilClient::drawHoses);
        HandledScreens.register(Oil.MENU, MachineScreen::new);
        BlockEntityRendererFactories.register(Oil.WELL_ENTITY, context -> new WellRenderer());
        BlockEntityRendererFactories.register(Oil.TANK_ENTITY, context -> new TankRenderer());

        BlockEntityRendererFactories.register(Oil.MACHINE_ENTITY, context -> new MachineRenderer());
        BlockEntityRendererFactories.register(Oil.COLUMN_ENTITY, context -> new ColumnRenderer());
        BlockEntityRendererFactories.register(Oil.BARREL_ENTITY, context -> new BarrelRenderer());
        for (Fuel.Barrel barrel : new Fuel.Barrel[] {Oil.DIESEL_BARREL, Oil.FUEL_BARREL}) {
            Shapes shape = barrel.fluid == Fluid.DIESEL ? DIESEL_BARREL : FUEL_BARREL;
            BuiltinItemRendererRegistry.INSTANCE.register(barrel.asItem(), (stack, mode, matrices, consumers, light, overlay) -> {
                fit(matrices, 1f / 5.4f, 1f / 5.4f, 0, 1.5f, 1);
                draw(shape, matrices, consumers, light, overlay);
                matrices.pop();
            });
        }
        for (int i = 0; i < 6; i++) {
            Shapes model = MACHINES[i];
            BuiltinItemRendererRegistry.INSTANCE.register((i < 5 ? Oil.MACHINES[i] : Oil.RUBBER_UNIT).asItem(), (stack, mode, matrices, consumers, light, overlay) -> {
                fit(matrices, 1f / 14, 1f / 17, 0, 8, 3.5f);
                draw(model, matrices, consumers, light, overlay);
                matrices.pop();
            });
        }
        Shapes reservoir = Shapes.wellTank(0);
        Shapes tank = Shapes.tank(Shapes.STEEL, 0), plant = Shapes.refinery();
        BuiltinItemRendererRegistry.INSTANCE.register(Oil.WELL.asItem(), (stack, mode, matrices, consumers, light, overlay) -> {
            fit(matrices, 1f / 10, 1f / 10, 0, 2.4f, 4.75f);
            well(matrices, consumers, light, overlay, 0.6);
            draw(reservoir, matrices, consumers, light, overlay);
            matrices.pop();
        });
        BuiltinItemRendererRegistry.INSTANCE.register(Oil.TANK.asItem(), (stack, mode, matrices, consumers, light, overlay) -> {
            fit(matrices, 1f / 14, 1f / 14, 0, 7, 2);
            draw(tank, matrices, consumers, light, overlay);
            matrices.pop();
        });
        BuiltinItemRendererRegistry.INSTANCE.register(Oil.REFINERY, (stack, mode, matrices, consumers, light, overlay) -> {
            fit(matrices, 1f / 165, 1f / 100, 0, 25, 75);
            draw(plant, matrices, consumers, light, overlay);
            matrices.pop();
        });
    }

    private static void fit(MatrixStack matrices, float scale, float tall, float x, float y, float z) {
        matrices.push();
        matrices.translate(0.5, 0.5, 0.5);
        matrices.scale(scale, tall, scale);
        matrices.translate(-x, -y, -z);
    }

    private static void draw(Shapes shapes, MatrixStack matrices, VertexConsumerProvider consumers,
                             int light, int overlay) {
        VertexConsumer buffer = consumers.getBuffer(
            RenderLayer.getEntityCutoutNoCull(Oil.id("textures/block/flat.png")));
        MatrixStack.Entry entry = matrices.peek();
        for (Shapes.Quad quad : shapes.quads) {
            float[] p = quad.points();
            float ax = p[6] - p[0], ay = p[7] - p[1], az = p[8] - p[2];
            float bx = p[9] - p[3], by = p[10] - p[4], bz = p[11] - p[5];
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length < 1.0e-8f) continue;
            float r = (quad.color() >> 16 & 255) / 255f, g = (quad.color() >> 8 & 255) / 255f,
                b = (quad.color() & 255) / 255f;
            for (int i = 0; i < 4; i++) {
                buffer.vertex(entry.getPositionMatrix(), p[i * 3], p[i * 3 + 1], p[i * 3 + 2])
                    .color(r, g, b, 1f).texture(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0)
                    .overlay(overlay).light(light).normal(entry, nx / length, ny / length, nz / length);
            }
        }
    }

    private static void well(MatrixStack matrices, VertexConsumerProvider consumers, int light, int overlay,
                             double theta) {
        double phi = Shapes.beamAngle(theta);
        draw(BASE, matrices, consumers, light, overlay);
        draw(Shapes.wellLinks(theta, phi), matrices, consumers, light, overlay);
        matrices.push();
        matrices.translate(0, Shapes.PIVOT_Y, Shapes.PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotation((float) -phi));
        draw(BEAM, matrices, consumers, light, overlay);
        matrices.pop();
        matrices.push();
        matrices.translate(0, Shapes.CRANK_Y, Shapes.CRANK_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotation((float) -theta));
        draw(CRANK, matrices, consumers, light, overlay);
        matrices.pop();
    }

    private static void turn(MatrixStack matrices, net.minecraft.block.entity.BlockEntity entity) {
        matrices.push();
        matrices.translate(0.5, 0, 0.5);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(
            -entity.getCachedState().get(Properties.HORIZONTAL_FACING).asRotation()));
    }

    private static final class WellRenderer implements BlockEntityRenderer<Big.WellEntity> {
        @Override public void render(Big.WellEntity entity, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light, int overlay) {
            if (!entity.getCachedState().contains(Properties.LIT) || entity.getWorld() == null) return;
            wellFrames++;
            turn(matrices, entity);
            double theta = entity.getCachedState().get(Properties.LIT)
                ? (entity.getWorld().getTime() % 100000 + tickDelta) * 0.12 : 0.6;
            well(matrices, consumers, light, overlay, theta);
            draw(Shapes.wellTank((double) entity.stored / Big.WellEntity.CAPACITY), matrices, consumers, light, overlay);
            matrices.pop();
        }

        @Override public boolean rendersOutsideBoundingBox(Big.WellEntity entity) { return true; }
        @Override public int getRenderDistance() { return 128; }
    }

    private static final Shapes DIESEL_BARREL = Shapes.barrel(0xd6aa22), FUEL_BARREL = Shapes.barrel(0xc43228);

    private static final class BarrelRenderer implements BlockEntityRenderer<Fuel.BarrelEntity> {
        @Override public void render(Fuel.BarrelEntity barrel, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light, int overlay) {
            if (!barrel.getCachedState().contains(Properties.HORIZONTAL_FACING)) return;
            var back = barrel.getCachedState().get(Properties.HORIZONTAL_FACING).getOpposite();
            matrices.push();
            matrices.translate(0.5, 0, 0.5);
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(-back.asRotation()));
            draw(barrel.fluid() == Fluid.DIESEL ? DIESEL_BARREL : FUEL_BARREL, matrices, consumers, light, overlay);
            matrices.pop();
        }

        @Override public boolean rendersOutsideBoundingBox(Fuel.BarrelEntity barrel) { return true; }
    }

    /** Шланг колонки: висит петлёй сбоку или тянется к руке игрока с пистолетом. */
    private static final class ColumnRenderer implements BlockEntityRenderer<Fuel.ColumnEntity> {
        @Override public void render(Fuel.ColumnEntity column, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light, int overlay) {
            if (!column.getCachedState().contains(Properties.HORIZONTAL_FACING)) return;
            var side = column.getCachedState().get(Properties.HORIZONTAL_FACING).rotateYCounterclockwise();
            int dx = side.getOffsetX(), dz = side.getOffsetZ();
            double sx = 0.5 + dx * 0.39, sz = 0.5 + dz * 0.39; // выход шланга прямо на стенке колонки
            var holder = column.getWorld().getEntityById(column.holderId);
            double ex, ey, ez, low;
            if (holder == null) { // пистолет в гнезде
                ex = 0.5 + dx * 0.70;
                ey = 0.95;
                ez = 0.5 + dz * 0.70;
                low = -0.1;
                matrices.push();
                matrices.translate(0.5 + dx * 0.53, 1.35, 0.5 + dz * 0.53);
                matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(-side.asRotation()));
                matrices.scale(0.85f, 0.85f, 0.85f);
                MinecraftClient.getInstance().getItemRenderer().renderItem(new ItemStack(Oil.NOZZLE),
                    net.minecraft.client.render.model.json.ModelTransformationMode.NONE, light, overlay, matrices,
                    consumers, column.getWorld(), 0);
                matrices.pop();
            } else {
                var at = holder.getLerpedPos(tickDelta);
                double yaw = Math.toRadians(holder.getYaw(tickDelta));
                ex = at.x - column.getPos().getX() - Math.cos(yaw) * 0.35 - Math.sin(yaw) * 0.35;
                ey = at.y - column.getPos().getY() + 0.7;
                ez = at.z - column.getPos().getZ() - Math.sin(yaw) * 0.35 + Math.cos(yaw) * 0.35;
                low = -0.3;
            }
            double[] points = new double[13 * 3];
            double mx = holder == null ? 0.5 + dx * 1.0 : (sx + ex) / 2;
            double mz = holder == null ? 0.5 + dz * 1.0 : (sz + ez) / 2;
            for (int i = 0; i <= 12; i++) { // кривая Безье с провисом
                double t = i / 12.0, a = (1 - t) * (1 - t), b = 2 * t * (1 - t), c = t * t;
                points[i * 3] = a * sx + b * mx + c * ex;
                points[i * 3 + 1] = Math.max(0.06, a * 0.3 + b * low + c * ey);
                points[i * 3 + 2] = a * sz + b * mz + c * ez;
            }
            draw(Shapes.hose(points), matrices, consumers, light, overlay);
        }

        @Override public boolean rendersOutsideBoundingBox(Fuel.ColumnEntity column) { return true; }
    }

    private static final class MachineRenderer implements BlockEntityRenderer<MachineEntity> {
        @Override public void render(MachineEntity entity, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light, int overlay) {
            if (!entity.getCachedState().contains(Properties.HORIZONTAL_FACING)) return;
            machineFrames++;
            turn(matrices, entity);
            draw(MACHINES[((Big.Core) entity.getCachedState().getBlock()).kind - Big.MACHINE], matrices, consumers, light, overlay);
            matrices.pop();
        }

        @Override public boolean rendersOutsideBoundingBox(MachineEntity entity) { return true; }
        @Override public int getRenderDistance() { return 160; }
    }

    private static final class TankRenderer implements BlockEntityRenderer<Big.TankEntity> {
        @Override public void render(Big.TankEntity entity, float tickDelta, MatrixStack matrices,
                                     VertexConsumerProvider consumers, int light, int overlay) {
            if (!entity.getCachedState().contains(Properties.HORIZONTAL_FACING)) return;
            tankFrames++;
            turn(matrices, entity);
            int color = entity.fluid == Fluid.NONE ? Shapes.STEEL : entity.fluid.color;
            draw(Shapes.tank(color, (double) entity.amount / Big.TankEntity.CAPACITY),
                matrices, consumers, light, overlay);
            matrices.pop();
        }

        @Override public boolean rendersOutsideBoundingBox(Big.TankEntity entity) { return true; }
        @Override public int getRenderDistance() { return 192; }
    }
}
