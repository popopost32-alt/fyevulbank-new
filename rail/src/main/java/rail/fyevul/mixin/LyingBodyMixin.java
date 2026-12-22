package rail.fyevul.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rail.fyevul.Interior;

/** От первого лица лёжа на полке собственное тело не рисуем (камера уже у подушки). */
@Mixin(LivingEntityRenderer.class)
public abstract class LyingBodyMixin {
    @Inject(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At("HEAD"), cancellable = true)
    private void fyevulrail$hideOwn(LivingEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                                    VertexConsumerProvider consumers, int light, CallbackInfo ci) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (entity == c.player && c.options.getPerspective().isFirstPerson() && Interior.lying(entity.getVehicle())) ci.cancel();
    }
}
