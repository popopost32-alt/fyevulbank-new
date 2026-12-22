package rail.fyevul.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rail.fyevul.Interior;

/** Лёжа на полке рука от первого лица не висит в воздухе. */
@Mixin(GameRenderer.class)
public abstract class HandMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void fyevulrail$noHand(Camera camera, float tickDelta, Matrix4f matrix, CallbackInfo ci) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player != null && Interior.lying(c.player.getVehicle())) ci.cancel();
    }
}
