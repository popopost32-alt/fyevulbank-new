package rail.fyevul.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rail.fyevul.Interior;

/** Лёжа на полке глаза у подушки, а не у ног (тело рисуется от ног). */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPos(double x, double y, double z);

    @Shadow public abstract Vec3d getPos();

    @Inject(method = "update", at = @At("TAIL"))
    private void fyevulrail$lying(BlockView area, Entity focused, boolean thirdPerson, boolean inverse, float tickDelta, CallbackInfo ci) {
        if (thirdPerson || focused == null || !Interior.lying(focused.getVehicle())) return;
        double f = Math.toRadians(focused.getVehicle().getYaw());
        Vec3d p = getPos();
        setPos(p.x - 1.55 * Math.cos(f), p.y + 0.12, p.z + 1.55 * Math.sin(f));
    }
}
