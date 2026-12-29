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
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.lwjgl.glfw.GLFW;

public final class CarsClient implements ClientModInitializer {
    private static final String CATEGORY = "key.categories.fyevulcars";

    private static KeyBinding key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.fyevulcars." + name, InputUtil.Type.KEYSYM, code, CATEGORY));
    }

    /** Все клавиши управления: R — мотор, H — фары, V — дворники, запятая/точка — поворотники, K — аварийка. */
    static final KeyBinding ENGINE = key("engine", GLFW.GLFW_KEY_R), HEAD = key("head", GLFW.GLFW_KEY_H),
        WIPERS = key("wipers", GLFW.GLFW_KEY_V), LEFT = key("left", GLFW.GLFW_KEY_COMMA),
        RIGHT = key("right", GLFW.GLFW_KEY_PERIOD), HAZARD = key("hazard", GLFW.GLFW_KEY_K),
        COUPLE = key("couple", GLFW.GLFW_KEY_G), GEAR_UP = key("gear_up", GLFW.GLFW_KEY_X),
        GEAR_DOWN = key("gear_down", GLFW.GLFW_KEY_Z), GEARBOX = key("gearbox", GLFW.GLFW_KEY_N);

    private static java.nio.file.Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("fyevulcars-gearbox.txt");
    }

    private static void loadGearbox() {
        try {
            String text = java.nio.file.Files.readString(file()).trim();
            Gearbox.manual = text.equals("manual");
            Gearbox.chosen = text.equals("manual") || text.equals("auto");
        } catch (Exception ignored) {
            Gearbox.chosen = false;
        }
    }

    static void chooseGearbox(boolean manual) {
        Gearbox.manual = manual;
        Gearbox.chosen = true;
        try {
            java.nio.file.Files.writeString(file(), manual ? "manual" : "auto");
        } catch (Exception ignored) {
            // не записалось — просто спросим снова в следующий раз
        }
    }

    /** Окно при первой посадке: автомат или механика. */
    static final class GearboxScreen extends Screen {
        GearboxScreen() { super(Text.literal("Коробка передач")); }

        @Override protected void init() {
            int cx = width / 2, cy = height / 2;
            addDrawableChild(ButtonWidget.builder(Text.literal("Автомат"), b -> pick(false))
                .dimensions(cx - 105, cy + 4, 100, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Механика"), b -> pick(true))
                .dimensions(cx + 5, cy + 4, 100, 20).build());
        }

        private void pick(boolean manual) {
            chooseGearbox(manual);
            close();
        }

        @Override public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
            c.fill(0, 0, width, height, 0xa0000000);   // без размытия: иначе текст не читается
        }

        @Override public void render(DrawContext c, int mouseX, int mouseY, float delta) {
            super.render(c, mouseX, mouseY, delta);
            int cx = width / 2, cy = height / 2;
            c.drawCenteredTextWithShadow(textRenderer, Text.literal("Коробка передач"), cx, cy - 40, 0xffffff);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal("Автомат — передачи переключаются сами."), cx, cy - 24, 0xc0c0c0);
            c.drawCenteredTextWithShadow(textRenderer, Text.literal("Механика — передачи переключаете вы клавишами "
                + GEAR_UP.getBoundKeyLocalizedText().getString() + " и " + GEAR_DOWN.getBoundKeyLocalizedText().getString() + "."),
                cx, cy - 12, 0xc0c0c0);
        }

        @Override public boolean shouldPause() { return false; }

        @Override public void close() {
            if (!Gearbox.chosen) chooseGearbox(false);
            super.close();
        }
    }

    @Override public void onInitializeClient() {
        for (Station.Kind kind : Station.Kind.values()) HandledScreens.register(Cars.MENUS.get(kind), StationScreen::new);
        EntityRendererRegistry.register(Cars.CAR_TYPE, CarRenderer::new);
        EntityRendererRegistry.register(Cars.TRUCK_TYPE, CarRenderer::new);
        EntityRendererRegistry.register(Cars.TRAILER_TYPE, CarRenderer.Standalone::new);
        loadGearbox();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean driving = client.player != null && client.player.getVehicle() instanceof CarEntity;
            if (driving) {
                CarEntity mine = (CarEntity) client.player.getVehicle();
                if (mine.getControllingPassenger() == client.player) {
                    if (!Gearbox.chosen && client.currentScreen == null) client.setScreen(new GearboxScreen());
                    while (GEAR_UP.wasPressed()) if (Gearbox.manual) mine.shiftGear(1);
                    while (GEAR_DOWN.wasPressed()) if (Gearbox.manual) mine.shiftGear(-1);
                    while (GEARBOX.wasPressed()) {
                        chooseGearbox(!Gearbox.manual);
                        client.player.sendMessage(Text.literal(Gearbox.manual ? "Механическая коробка" : "Автоматическая коробка"), true);
                    }
                }
            }
            send(COUPLE, CarEntity.CMD_COUPLE, driving);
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

    /** Приборная плашка у водителя: скорость, передача, топливо, включённое, подсказки. */
    private static void hud(DrawContext context, net.minecraft.client.render.RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !(client.player.getVehicle() instanceof CarEntity car)
            || car.getControllingPassenger() != client.player || client.options.hudHidden) return;
        Models.Model model = car.model();
        Perf.Drive drive = Perf.of(model);
        int kmh = (int) Math.round(Math.abs(car.visSpeed) * Perf.KMH);
        int fuel = Math.round(car.fuel());
        int w = context.getScaledWindowWidth(), h = context.getScaledWindowHeight();
        boolean manual = Gearbox.manual;
        int height = manual ? 74 : 62;
        int x = w - 198, y = h - height - 14;
        context.fill(x - 2, y - 2, x + 196, y + height, 0xff101014);
        context.fill(x, y, x + 194, y + height - 2, 0xc0202a36);
        context.fill(x, y, x + 194, y + 2, car.engineOn() ? 0xff3cc060 : 0xffffa23a);
        var text = client.textRenderer;
        int gear = car.st.box.gear;
        String gearText = gear == -1 ? "R" : gear == 0 ? "N" : (manual ? "" : "D") + gear;
        context.drawText(text, Text.literal(kmh + " км/ч"), x + 6, y + 6, 0xffffff, true);
        context.drawText(text, Text.literal("§7Передача §f" + gearText + (manual ? " §7мех." : " §7авто")), x + 84, y + 6, 0xffffff, false);
        double rpm = Math.min(1.0, car.st.box.rpm);
        int bar = (int) Math.round(rpm * 182);
        context.fill(x + 6, y + 17, x + 188, y + 21, 0xff0c1016);
        context.fill(x + 6, y + 17, x + 6 + bar, y + 21, rpm > 0.93 ? 0xffe05030 : 0xff3cc060);
        context.drawText(text, Text.literal(car.engineOn() ? "§aДвигатель" : "§7Заглушен"), x + 6, y + 25, 0xffffff, false);
        String low = fuel < model.tank() / 8 ? "§c" : "§f";
        context.drawText(text, Text.literal(low + fuel + " / " + model.tank() + " л"), x + 6, y + 37, 0xffffff, false);
        String marks = (car.flag(CarEntity.HEAD) ? "§eФ " : "§8Ф ") + (car.flag(CarEntity.WIPERS) ? "§bД " : "§8Д ")
            + (car.flag(CarEntity.LEFT) ? "§6< " : "§8< ") + (car.flag(CarEntity.RIGHT) ? "§6>" : "§8>");
        context.drawText(text, Text.literal(marks), x + 130, y + 37, 0xffffff, false);
        context.drawText(text, Text.literal("§7R · H · V · , · . · K"), x + 6, y + 49, 0xffffff, false);
        if (manual) {
            context.drawText(text, Text.literal("§7[" + GEAR_UP.getBoundKeyLocalizedText().getString() + "] §fПередача +1"),
                x + 6, y + 61, 0xffffff, false);
            context.drawText(text, Text.literal("§7[" + GEAR_DOWN.getBoundKeyLocalizedText().getString() + "] §fПередача −1"),
                x + 100, y + 61, 0xffffff, false);
        }
        // сцепка: окошко сбоку, пока сцепить или отцепить можно
        String hint = null;
        if (model.truck()) {
            if (car.trailerId().isEmpty() && car.couplable() != null) hint = "Можно прицепить";
            else if (!car.trailerId().isEmpty() && car.uncouplable()) hint = "Можно отцепить";
        }
        if (hint != null) {
            String label = hint + "  [" + COUPLE.getBoundKeyLocalizedText().getString() + "]";
            int width = text.getWidth(label) + 14;
            int hx = w - width - 10, hy = y - 26;
            context.fill(hx - 2, hy - 2, hx + width + 2, hy + 20, 0xff101014);
            context.fill(hx, hy, hx + width, hy + 18, 0xe0203a28);
            context.fill(hx, hy, hx + 2, hy + 18, 0xff3cc060);
            context.drawText(text, Text.literal("§a" + label), hx + 8, hy + 5, 0xffffff, false);
        }
    }
}
