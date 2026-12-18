package pass.fyevul;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import org.lwjgl.glfw.GLFW;

/** Проверка в живой игре: стол, окно мэрии, выдача, дубликат, страницы паспорта. */
public final class PassSmoke implements ClientModInitializer {
    private int ticks;
    private boolean started;
    private volatile BlockPos desk;

    private static void shot(MinecraftClient client, String name) {
        net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(client.runDirectory, name,
            client.getFramebuffer(), text -> {});
    }

    private static void type(Screen screen, String text) {
        for (char c : text.toCharArray()) screen.charTyped(c, 0);
    }

    private static void press(Screen screen, String label) {
        for (var child : screen.children()) {
            if (child instanceof ButtonWidget button && button.getMessage().getString().contains(label)) {
                button.onPress();
                return;
            }
        }
        System.out.println("SMOKE FAIL no button " + label);
    }

    private static int count(ServerPlayerEntity p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().size(); i++) if (p.getInventory().getStack(i).isOf(Pass.PASSPORT)) n++;
        return n;
    }

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "SMOKE ok " : "SMOKE FAIL ") + what);
    }

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!started) {
                if (client.getOverlay() != null || client.currentScreen == null || ++ticks < 40) return;
                started = true;
                ticks = 0;
                client.options.pauseOnLostFocus = false;
                client.createIntegratedServerLoader().createAndStart("smoke",
                    new LevelInfo("smoke", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(0L, false, false),
                    registries -> registries.getWrapperOrThrow(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(WorldPresets.FLAT).value().createDimensionsRegistryHolder(),
                    client.currentScreen);
                return;
            }
            if (client.world == null || client.player == null || client.getServer() == null) return;
            ticks++;
            var server = client.getServer();
            if (ticks == 40) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                p.getServerWorld().setTimeOfDay(6000);
                BlockPos base = p.getBlockPos().add(0, -1, 5);
                desk = base.up();
                p.getServerWorld().setBlockState(desk, Pass.MAYOR.getDefaultState());
                p.getServerWorld().setBlockState(desk.east(), Pass.MAYOR.getDefaultState()
                    .with(Mayor.FACING, net.minecraft.util.math.Direction.WEST));
                p.getAbilities().flying = true;
                p.sendAbilitiesUpdate();
                p.teleport(p.getServerWorld(), desk.getX() + 1.5, desk.getY() + 1.6, desk.getZ() - 2.2, 0, 25);
            });
            if (ticks == 120) shot(client, "pass_desk.png");
            if (ticks == 125) {
                client.setScreen(new MayorScreen(desk));
                type(client.currentScreen, "Ivan Petrov");
                client.currentScreen.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
                type(client.currentScreen, "5");
                press(client.currentScreen, "Получить");
            }
            if (ticks == 135) shot(client, "pass_form_error.png");
            if (ticks == 138) {
                client.setScreen(new MayorScreen(desk));
                type(client.currentScreen, "иван петров");
                client.currentScreen.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
                type(client.currentScreen, "27");
                press(client.currentScreen, "Женский");
            }
            if (ticks == 145) shot(client, "pass_form.png");
            if (ticks == 148) press(client.currentScreen, "Получить");
            if (ticks == 170) server.execute(() -> {
                ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
                check(count(p) == 1, "passport issued: " + count(p));
                var st = PassState.get(server);
                var doc = st.docs.get(p.getUuid());
                check(doc != null && doc.getString("name").equals("Иван Петров") && doc.getInt("age") == 27
                    && doc.getBoolean("female"), "doc stored " + doc);
                check(client.currentScreen == null, "screen closed");
                // повторная заявка с паспортом на руках — отказ
                Pass.apply(p, new Pass.Apply(desk, "Other Name", 30, false));
                check(count(p) == 1, "no second passport");
                // чужие/плохие данные
                check(Docs.validate("Иван Petrov", 20) != null, "mixed alphabets rejected");
                check(Docs.validate("", 20) != null, "empty name rejected");
                check(Docs.validate("X1", 20) != null, "digits rejected");
                check(Docs.validate("Ivan", 13) != null, "age 13 rejected");
                check(Docs.validate("Ivan Petrov", 99) == null && Docs.validate("Анна-Мария", 14) == null, "valid accepted");
                // дальняя заявка
                p.teleport(p.getServerWorld(), desk.getX() + 40, desk.getY() + 2, desk.getZ(), 0, 0);
                for (int i = 0; i < p.getInventory().size(); i++) {
                    if (p.getInventory().getStack(i).isOf(Pass.PASSPORT)) p.getInventory().setStack(i, ItemStack.EMPTY);
                }
                Pass.apply(p, new Pass.Apply(desk, "Other Name", 30, false));
                check(count(p) == 0, "far desk refused");
                p.teleport(p.getServerWorld(), desk.getX() + 1.5, desk.getY() + 1.6, desk.getZ() - 2.2, 0, 25);
                Pass.apply(p, new Pass.Apply(desk, "Other Name", 30, false));
                check(count(p) == 1, "duplicate issued after loss");
            });
            if (ticks == 200) {
                var inv = client.player.getInventory();
                ItemStack found = ItemStack.EMPTY;
                for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(Pass.PASSPORT)) found = inv.getStack(i);
                check(!found.isEmpty() && Docs.data(found).getString("name").equals("Иван Петров"), "duplicate has same data");
                client.setScreen(new PassportScreen(Docs.data(found)));
            }
            if (ticks == 210) shot(client, "pass_p1.png");
            if (ticks == 212) client.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
            if (ticks == 220) shot(client, "pass_p2.png");
            if (ticks == 222) for (int i = 0; i < 2; i++) client.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
            if (ticks == 230) shot(client, "pass_p4.png");
            if (ticks == 232) client.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
            if (ticks == 240) shot(client, "pass_p5.png");
            if (ticks == 242) client.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
            if (ticks == 250) shot(client, "pass_p6.png");
            if (ticks == 252) client.currentScreen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
            if (ticks == 260) shot(client, "pass_p7.png");
            if (ticks == 262) {
                client.setScreen(null);
            }
            if (ticks == 270) {
                System.out.println("SMOKE pass done");
                client.scheduleStop();
            }
        });
    }
}
