package phone.fyevul;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

/** Пароли хранятся только на сервере и клиенту не отправляются. */
final class PinStore extends PersistentState {
    private static final Type<PinStore> TYPE = new Type<>(PinStore::new, PinStore::read, null);
    private final Map<UUID, String> pins = new HashMap<>();

    static PinStore get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "fyevulphone_pins");
    }

    boolean has(UUID phone) { return phone != null && pins.containsKey(phone); }
    boolean matches(UUID phone, String pin) { return pin.equals(pins.get(phone)); }
    void set(UUID phone, String pin) { pins.put(phone, pin); markDirty(); }
    void remove(UUID phone) { pins.remove(phone); markDirty(); }

    private static PinStore read(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        PinStore store = new PinStore();
        NbtCompound saved = nbt.getCompound("pins");
        for (String key : saved.getKeys()) store.pins.put(UUID.fromString(key), saved.getString(key));
        return store;
    }

    @Override public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        NbtCompound saved = new NbtCompound();
        pins.forEach((phone, pin) -> saved.putString(phone.toString(), pin));
        nbt.put("pins", saved);
        return nbt;
    }
}
