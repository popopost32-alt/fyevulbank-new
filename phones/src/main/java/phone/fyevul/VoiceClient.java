package phone.fyevul;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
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

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(Calls.Line.ID,
            (payload, context) -> set(context.client(), payload.open()));
        ClientPlayNetworking.registerGlobalReceiver(Calls.Voice.ID,
            (payload, context) -> play(payload.audio()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> set(client, false));
        HudRenderCallback.EVENT.register((context, counter) -> {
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
