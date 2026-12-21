package rail.fyevul;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Клиент → сервер: «я кликнул по месту index в вагоне train». */
public record SitPayload(int train, int index) implements CustomPayload {
    public static final Id<SitPayload> ID = new Id<>(Identifier.of("fyevulrail", "sit"));
    public static final PacketCodec<RegistryByteBuf, SitPayload> CODEC = PacketCodec.tuple(
        PacketCodecs.VAR_INT, SitPayload::train, PacketCodecs.VAR_INT, SitPayload::index, SitPayload::new);

    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
