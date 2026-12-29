package phone.fyevul;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.option.KeyBinding;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Микрофон и динамик. Микрофон работает только во время принятого звонка. */
final class VoiceClient {
    private VoiceClient() {}

    private static final AudioFormat FORMAT = new AudioFormat(8000, 16, 1, true, false);
    static volatile boolean muted;
    static volatile boolean noMicrophone;
    private static volatile Thread capture;
    private static SourceDataLine speaker;
    private static volatile int callState, callPeer; // из пакета Status
    private static KeyBinding answerKey, hangupKey;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Calls.Line.ID,
            (payload, context) -> set(context.client(), payload.open()));
        ClientPlayNetworking.registerGlobalReceiver(Calls.Voice.ID,
            (payload, context) -> play(payload.audio()));
        ClientPlayNetworking.registerGlobalReceiver(Calls.Status.ID, (payload, context) -> {
            callState = payload.state();
            callPeer = payload.peer();
        });
        answerKey = KeyBindingHelper.registerKeyBinding(
            new KeyBinding("key.fyevulphone.answer", GLFW.GLFW_KEY_Y, "key.categories.fyevulphone"));
        hangupKey = KeyBindingHelper.registerKeyBinding(
            new KeyBinding("key.fyevulphone.hangup", GLFW.GLFW_KEY_N, "key.categories.fyevulphone"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (answerKey.wasPressed()) {
                if (callState == Calls.INCOMING && ClientPlayNetworking.canSend(Calls.Action.ID)) {
                    ClientPlayNetworking.send(new Calls.Action(1));
                }
            }
            while (hangupKey.wasPressed()) {
                if (callState != Calls.NONE && ClientPlayNetworking.canSend(Calls.Action.ID)) {
                    ClientPlayNetworking.send(new Calls.Action(2));
                }
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            callState = Calls.NONE;
            set(client, false);
        });
        HudRenderCallback.EVENT.register((context, counter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (callState == Calls.INCOMING) {
                context.fill(4, 16, 190, 44, 0xc0101722);
                context.drawTextWithShadow(mc.textRenderer, Text.literal("☎ Вам звонит " + callPeer), 8, 20, 0xffffff80);
                context.drawTextWithShadow(mc.textRenderer, Text.literal("[Y] принять   [N] отклонить"), 8, 31, 0xffffffff);
            } else if (callState == Calls.OUTGOING) {
                context.fill(4, 16, 190, 44, 0xc0101722);
                context.drawTextWithShadow(mc.textRenderer, Text.literal("☎ Звоним " + callPeer + "..."), 8, 20, 0xffffff80);
                context.drawTextWithShadow(mc.textRenderer, Text.literal("[N] сбросить"), 8, 31, 0xffffffff);
            } else if (callState == Calls.ACTIVE) {
                context.drawTextWithShadow(mc.textRenderer, Text.literal("[N] завершить звонок"), 4, 16, 0xffffffff);
            }
            if (capture == null) return;
            String mic = noMicrophone ? "микрофон не найден" : muted ? "микрофон выключен" : "микрофон включён";
            context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer,
                Text.literal("☎ Звонок: " + mic), 4, 4, 0xff80f0a0);
        });
    }

    static void set(MinecraftClient client, boolean open) {
        if (open && capture == null) {
            muted = false;
            noMicrophone = false;
            Thread thread = new Thread(() -> record(client), "fyevulphone-mic");
            thread.setDaemon(true);
            capture = thread;
            thread.start();
        } else if (!open) {
            capture = null;
            if (speaker != null) {
                speaker.close();
                speaker = null;
            }
        }
    }

    private static void record(MinecraftClient client) {
        Thread self = Thread.currentThread();
        try (TargetDataLine line = AudioSystem.getTargetDataLine(FORMAT)) {
            line.open(FORMAT, Calls.MAX_CHUNK * 4);
            line.start();
            byte[] buffer = new byte[Calls.MAX_CHUNK];
            while (capture == self) {
                int read = line.read(buffer, 0, buffer.length);
                if (read != buffer.length || muted) continue;
                byte[] chunk = buffer.clone();
                client.execute(() -> {
                    if (capture == self && ClientPlayNetworking.canSend(Calls.Voice.ID)) {
                        ClientPlayNetworking.send(new Calls.Voice(chunk));
                    }
                });
            }
        } catch (Exception error) { // нет микрофона или доступ запрещён
            noMicrophone = true;
        }
    }

    private static void play(byte[] audio) {
        if (capture == null || audio.length > Calls.MAX_CHUNK || audio.length % 2 != 0) return;
        try {
            if (speaker == null) {
                speaker = AudioSystem.getSourceDataLine(FORMAT);
                speaker.open(FORMAT, Calls.MAX_CHUNK * 8);
                speaker.start();
            }
            if (speaker.available() >= audio.length) speaker.write(audio, 0, audio.length); // без накопления задержки
        } catch (Exception error) {
            speaker = null;
        }
    }
}
