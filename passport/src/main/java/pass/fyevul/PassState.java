package pass.fyevul;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

/** Главный реестр граждан: у каждого игрока не больше одного паспорта. */
final class PassState extends PersistentState {
    static final Type<PassState> TYPE = new Type<>(PassState::new, PassState::load, null);

    final Map<UUID, NbtCompound> docs = new HashMap<>();
    int serial;

    static PassState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "fyevulpass");
    }

    static PassState load(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        PassState state = new PassState();
        state.serial = nbt.getInt("serial");
        NbtCompound all = nbt.getCompound("docs");
        for (String key : all.getKeys()) {
            try {
                state.docs.put(UUID.fromString(key), all.getCompound(key));
            } catch (IllegalArgumentException ignored) {
                // битая запись пропускается
            }
        }
        return state;
    }

    @Override public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        nbt.putInt("serial", serial);
        NbtCompound all = new NbtCompound();
        docs.forEach((id, data) -> all.put(id.toString(), data.copy()));
        nbt.put("docs", all);
        return nbt;
    }
}
