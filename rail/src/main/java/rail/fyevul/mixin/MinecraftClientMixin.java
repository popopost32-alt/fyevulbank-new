package rail.fyevul.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rail.fyevul.RailClient;

/** Правый клик по койке или креслу внутри вагона обрабатываем сами: ванильное наведение не находит длинные вагоны. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void fyevulrail$seat(CallbackInfo ci) {
        if (RailClient.tryUse()) ci.cancel();
    }
}
