package rail.fyevul.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rail.fyevul.Interior;

/** Игрок упирается в пол, стены и мебель вагонов так же, как в блоки. */
@Mixin(Entity.class)
public abstract class EntityMoveMixin {
    @Inject(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
        at = @At("RETURN"), cancellable = true)
    private void fyevulrail$trains(Vec3d movement, CallbackInfoReturnable<Vec3d> cir) {
        if (!((Object) this instanceof PlayerEntity player) || player.hasVehicle()) return;
        cir.setReturnValue(Interior.clip(player, movement, cir.getReturnValue()));
    }
}
