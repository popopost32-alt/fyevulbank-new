package rail.fyevul.mixin;

import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rail.fyevul.Interior;

/** Лёжа на полке игрок принимает позу сна. */
@Mixin(PlayerEntity.class)
public abstract class PlayerPoseMixin {
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void fyevulrail$lying(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (Interior.lying(self.getVehicle())) {
            self.setPose(EntityPose.SLEEPING);
            ci.cancel();
        }
    }
}
