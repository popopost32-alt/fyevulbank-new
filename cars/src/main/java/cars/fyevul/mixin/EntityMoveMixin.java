package cars.fyevul.mixin;

import cars.fyevul.Hulls;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Игрок и мобы упираются в кузов, кабину и прицеп машин так же, как в блоки. */
@Mixin(Entity.class)
public abstract class EntityMoveMixin {
    @Inject(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
        at = @At("RETURN"), cancellable = true)
    private void fyevulcars$hulls(Vec3d movement, CallbackInfoReturnable<Vec3d> cir) {
        cir.setReturnValue(Hulls.clip((Entity) (Object) this, cir.getReturnValue()));
    }
}
