package cars.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class CarsClient implements ClientModInitializer {
    private static final String CATEGORY = "key.categories.fyevulcars";

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.fyevulcars." + name, InputUtil.Type.KEYSYM, code, CATEGORY));
    }

    /** Все клавиши управления: R — мотор, H — фары, V — дворники, запятая/точка — поворотники, K — аварийка. */
    static final KeyBinding ENGINE = key("engine", GLFW.GLFW_KEY_R), HEAD = key("head", GLFW.GLFW_KEY_H),
        WIPERS = key("wipers", GLFW.GLFW_KEY_V), LEFT = key("left", GLFW.GLFW_KEY_COMMA),
        RIGHT = key("right", GLFW.GLFW_KEY_PERIOD), HAZARD = key("hazard", GLFW.GLFW_KEY_K);

    @Override public void onInitializeClient() {
        for (Station.Kind kind : Station.Kind.values()) HandledScreens.register(Cars.MENUS.get(kind), StationScreen::new);
        EntityRendererRegistry.register(Cars.CAR_TYPE, CarRenderer::new);
        EntityRendererRegistry.register(Cars.TRUCK_TYPE, CarRenderer::new);
        EntityRendererRegistry.register(Cars.TRAILER_TYPE, CarRenderer.Standalone::new);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean driving = client.player != null && client.player.getVehicle() instanceof CarEntity;
            send(ENGINE, CarEntity.CMD_ENGINE, driving);
            send(HEAD, CarEntity.CMD_HEAD, driving);
            send(WIPERS, CarEntity.CMD_WIPERS, driving);
            send(LEFT, CarEntity.CMD_LEFT, driving);
            send(RIGHT, CarEntity.CMD_RIGHT, driving);
            send(HAZARD, CarEntity.CMD_HAZARD, driving);
        });
        HudRenderCallback.EVENT.register(CarsClient::hud);
    }

    private static void send(KeyBinding key, int cmd, boolean driving) {
        while (key.wasPressed()) {
            if (driving) ClientPlayNetworking.send(new Cars.Command(cmd));
        }
    }

    /** Приборная плашка у водителя: скорость, топливо, включённое. */
    private static void hud(DrawContext context, net.minecraft.client.render.RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !(client.player.getVehicle() instanceof CarEntity car)
            || car.getControllingPassenger() != client.player || client.options.hudHidden) return;
        Models.Model model = car.model();
        int kmh = (int) Math.round(Math.abs(car.visSpeed) * 72);
        int fuel = Math.round(car.fuel());
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        int x = w - 136, y = h - 62;
        context.fill(x - 2, y - 2, x + 134, y + 50, 0xff101014);
        context.fill(x, y, x + 132, y + 48, 0xc0202a36);
        context.fill(x, y, x + 132, y + 2, car.engineOn() ? 0xff3cc060 : 0xffffa23a);
        var text = client.textRenderer;
        context.drawText(text, Text.literal(kmh + " км/ч"), x + 6, y + 6, 0xffffff, true);
        context.drawText(text, Text.literal(car.engineOn() ? "§aДвигатель" : "§7Заглушен"), x + 6, y + 18, 0xffffff, false);
        String low = fuel < model.tank() / 8 ? "§c" : "§f";
        context.drawText(text, Text.literal(low + fuel + " / " + model.tank() + " л"), x + 6, y + 30, 0xffffff, false);
        String marks = (car.flag(CarEntity.HEAD) ? "§eФ " : "§8Ф ") + (car.flag(CarEntity.WIPERS) ? "§bД " : "§8Д ")
            + (car.flag(CarEntity.LEFT) ? "§6< " : "§8< ") + (car.flag(CarEntity.RIGHT) ? "§6>" : "§8>");
        context.drawText(text, Text.literal(marks), x + 84, y + 30, 0xffffff, false);
        context.drawText(text, Text.literal("§7R · H · V · , · . · K"), x + 6, y + 40, 0xffffff, false);
    }
}
