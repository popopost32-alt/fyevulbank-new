package pass.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;

public final class PassClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        Pass.openMayor = pos -> MinecraftClient.getInstance().setScreen(new MayorScreen(pos));
        Pass.openPassport = stack -> {
            var data = Docs.data(stack);
            if (data.contains("name")) MinecraftClient.getInstance().setScreen(new PassportScreen(data));
        };
        ClientPlayNetworking.registerGlobalReceiver(Pass.Result.ID, (payload, context) -> {
            if (context.client().currentScreen instanceof MayorScreen screen) {
                screen.result(payload.ok(), payload.message());
            } else if (context.client().player != null) {
                context.client().player.sendMessage(net.minecraft.text.Text.literal(payload.message()), false);
            }
        });
    }
}
