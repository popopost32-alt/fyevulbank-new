package phone.fyevul;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

/** Звонки: вызов, проверка связи и пересылка голоса собеседнику. */
final class Calls {
    private Calls() {}

    static final int NONE = 0, OUTGOING = 1, INCOMING = 2, ACTIVE = 3;
    static final int MAX_CHUNK = 640; // 40 мс звука

    /** Кусочек звука: 8 кГц, 16 бит, моно. */
    record Voice(byte[] audio) implements CustomPayload {
        static final Id<Voice> ID = new Id<>(Phones.id("voice"));
        static final PacketCodec<RegistryByteBuf, Voice> CODEC =
            PacketCodec.tuple(PacketCodecs.BYTE_ARRAY, Voice::audio, Voice::new);
        @Override public Id<Voice> getId() { return ID; }
    }

    /** Сообщает клиенту, когда включать и выключать микрофон. */
    record Line(boolean open) implements CustomPayload {
        static final Id<Line> ID = new Id<>(Phones.id("line"));
        static final PacketCodec<RegistryByteBuf, Line> CODEC =
            PacketCodec.tuple(PacketCodecs.BOOL, Line::open, Line::new);
        @Override public Id<Line> getId() { return ID; }
    }

    /** Состояние звонка для экрана-подсказки (HUD): работает без открытого телефона. */
    record Status(int state, int peer) implements CustomPayload {
        static final Id<Status> ID = new Id<>(Phones.id("status"));
        static final PacketCodec<RegistryByteBuf, Status> CODEC =
            PacketCodec.tuple(PacketCodecs.VAR_INT, Status::state, PacketCodecs.VAR_INT, Status::peer, Status::new);
        @Override public Id<Status> getId() { return ID; }
    }

    /** Ответить (1) или положить трубку (2) без открытого телефона. */
    record Action(int code) implements CustomPayload {
        static final Id<Action> ID = new Id<>(Phones.id("action"));
        static final PacketCodec<RegistryByteBuf, Action> CODEC =
            PacketCodec.tuple(PacketCodecs.VAR_INT, Action::code, Action::new);
        @Override public Id<Action> getId() { return ID; }
    }

    static final class Call {
        final UUID from, to;
        final int fromNumber, toNumber;
        boolean accepted;
        int age, packetsFrom, packetsTo;

        Call(UUID from, UUID to, int fromNumber, int toNumber) {
            this.from = from;
            this.to = to;
            this.fromNumber = fromNumber;
            this.toNumber = toNumber;
        }
    }

    private static final Map<UUID, Call> CALLS = new HashMap<>();

    static void register() {
        PayloadTypeRegistry.playC2S().register(Voice.ID, Voice.CODEC);
        PayloadTypeRegistry.playS2C().register(Voice.ID, Voice.CODEC);
        PayloadTypeRegistry.playS2C().register(Line.ID, Line.CODEC);
        PayloadTypeRegistry.playS2C().register(Status.ID, Status.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Voice.ID,
            (payload, context) -> relay(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            if (payload.code() == 1) accept(player);
            else if (payload.code() == 2) end(player.server, player.getUuid(), "Звонок завершён.");
        });
        ServerTickEvents.END_SERVER_TICK.register(Calls::tick);
        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> end(server, handler.player.getUuid(), "Собеседник вышел из игры."));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> CALLS.clear());
    }

    static int state(UUID player) {
        Call call = CALLS.get(player);
        if (call == null) return NONE;
        return call.accepted ? ACTIVE : call.from.equals(player) ? OUTGOING : INCOMING;
    }

    static int peer(UUID player) {
        Call call = CALLS.get(player);
        return call == null ? 0 : call.from.equals(player) ? call.toNumber : call.fromNumber;
    }

    /** Телефон игрока с этим номером и сим-картой (заряд не проверяется). */
    private static ItemStack findPhone(ServerPlayerEntity player, int number) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.getItem() instanceof PhoneItem && PhoneMenu.hasSim(stack)
                && Account.data(stack).getInt(Account.NUMBER) == number) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** Телефон с этим номером, который может принять звонок: звонок работает и без приложения. */
    private static ItemStack phoneWith(ServerPlayerEntity player, int number) {
        ItemStack stack = findPhone(player, number);
        return !stack.isEmpty() && PhoneItem.charge(stack) > 0 ? stack : ItemStack.EMPTY;
    }

    private static void status(MinecraftServer server, UUID id) {
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
        if (player != null) ServerPlayNetworking.send(player, new Status(state(id), peer(id)));
    }

    private static boolean online(ServerPlayerEntity player) {
        return player != null && player.isAlive()
            && Towers.signal(player.getServerWorld(), player.getBlockPos()) > 0;
    }

    /** Возвращает 0 или код сообщения для экрана. */
    static int start(ServerPlayerEntity caller, ItemStack phone, int number) {
        MinecraftServer server = caller.server;
        if (CALLS.containsKey(caller.getUuid())) return PhoneMenu.BUSY;
        if (Account.minutesLeft(phone, server) == 0) return PhoneMenu.NO_TARIFF;
        if (!online(caller)) return PhoneMenu.NO_NET;
        int own = Account.data(phone).getInt(Account.NUMBER);
        if (number == own) return PhoneMenu.SELF;
        int reason = PhoneMenu.UNAVAILABLE; // такого номера нет ни у кого из игроков
        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
            if (other == caller) continue;
            ItemStack theirs = findPhone(other, number);
            if (theirs.isEmpty()) continue;
            if (PhoneItem.charge(theirs) == 0) { reason = PhoneMenu.OFF; continue; }
            if (!online(other)) { reason = PhoneMenu.OFFLINE; continue; }
            if (CALLS.containsKey(other.getUuid())) return PhoneMenu.BUSY;
            Call call = new Call(caller.getUuid(), other.getUuid(), own, number);
            CALLS.put(caller.getUuid(), call);
            CALLS.put(other.getUuid(), call);
            other.sendMessage(Text.literal("☎ Вам звонит " + own + ". Нажмите Y — принять, N — сбросить."), false);
            status(server, caller.getUuid());
            status(server, other.getUuid());
            return 0;
        }
        return reason;
    }

    static void accept(ServerPlayerEntity player) {
        Call call = CALLS.get(player.getUuid());
        if (call == null || call.accepted || !call.to.equals(player.getUuid())) return;
        call.accepted = true;
        line(player.server, call.from, true);
        line(player.server, call.to, true);
        status(player.server, call.from);
        status(player.server, call.to);
    }

    static void end(MinecraftServer server, UUID who, String reason) {
        Call call = CALLS.get(who);
        if (call == null) return;
        for (UUID id : new UUID[] {call.from, call.to}) {
            CALLS.remove(id);
            line(server, id, false);
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player != null) player.sendMessage(Text.literal("☎ " + reason), true);
            status(server, id);
        }
    }

    private static void line(MinecraftServer server, UUID id, boolean open) {
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
        if (player != null) ServerPlayNetworking.send(player, new Line(open));
    }

    private static void relay(ServerPlayerEntity sender, Voice voice) {
        Call call = CALLS.get(sender.getUuid());
        if (call == null || !call.accepted || voice.audio().length > MAX_CHUNK) return;
        boolean from = call.from.equals(sender.getUuid());
        // не больше 30 пакетов в секунду от одного игрока
        if ((from ? ++call.packetsFrom : ++call.packetsTo) > 30) return;
        ServerPlayerEntity other = sender.server.getPlayerManager().getPlayer(from ? call.to : call.from);
        if (other != null) ServerPlayNetworking.send(other, voice);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) return;
        for (Call call : new HashSet<>(CALLS.values())) {
            call.packetsFrom = 0;
            call.packetsTo = 0;
            ServerPlayerEntity from = server.getPlayerManager().getPlayer(call.from);
            ServerPlayerEntity to = server.getPlayerManager().getPlayer(call.to);
            if (!online(from) || !online(to)) {
                end(server, call.from, "Связь пропала.");
                continue;
            }
            ItemStack fromPhone = phoneWith(from, call.fromNumber);
            if (fromPhone.isEmpty() || phoneWith(to, call.toNumber).isEmpty()) {
                end(server, call.from, "Звонок прерван: телефон недоступен.");
            } else if (Account.minutesLeft(fromPhone, server) == 0) {
                end(server, call.from, "Тариф закончился.");
            } else if (!call.accepted) {
                if (++call.age > 30) end(server, call.from, "Не отвечает.");
                else to.playSoundToPlayer(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 1f, 1f);
            }
        }
    }
}
