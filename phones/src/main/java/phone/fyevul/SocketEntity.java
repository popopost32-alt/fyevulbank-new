package phone.fyevul;

import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public final class SocketEntity extends BlockEntity {
    /** Длина кабеля в блоках. */
    static final double LENGTH = 8.0;

    private UUID holder; // у кого конец кабеля
    private UUID phone;  // в какой телефон он вставлен; null, пока не вставлен
    private int missing;

    SocketEntity(BlockPos pos, BlockState state) {
        super(Phones.SOCKET_ENTITY, pos, state);
    }

    UUID holder() { return holder; }
    UUID phone() { return phone; }

    /** Точка, где кабель выходит из блока зарядки. */
    static Vec3d port(BlockPos pos, BlockState state) {
        Direction facing = state.get(Properties.HORIZONTAL_FACING);
        return new Vec3d(pos.getX() + 0.5 + facing.getOffsetX() * 0.47, pos.getY() + 7.0 / 16,
            pos.getZ() + 0.5 + facing.getOffsetZ() * 0.47);
    }

    void hold(UUID player) {
        holder = player;
        phone = null;
        missing = 0;
        sync();
    }

    void release() {
        if (holder != null) Phones.PENDING.remove(holder);
        if (phone != null) Phones.CHARGING.remove(phone);
        holder = null;
        phone = null;
        sync();
    }

    boolean plug(ServerPlayerEntity player, ItemStack stack) {
        if (!getCachedState().get(SocketBlock.CABLE) || phone != null
            || !player.getUuid().equals(holder)) return false;
        phone = PhoneItem.ensureId(stack);
        Phones.PENDING.remove(holder);
        sync();
        player.sendMessage(Text.literal("⚡ Телефон заряжается."), true);
        return true;
    }

    static boolean plugPending(ServerPlayerEntity player, ItemStack stack) {
        GlobalPos pending = Phones.PENDING.get(player.getUuid());
        if (pending == null || !pending.dimension().equals(player.getWorld().getRegistryKey())) return false;
        return player.getWorld().getBlockEntity(pending.pos()) instanceof SocketEntity socket
            && socket.plug(player, stack);
    }

    static void tick(World world, BlockPos pos, BlockState state, SocketEntity socket) {
        if (!(world instanceof ServerWorld server) || !state.get(SocketBlock.CABLE)) return;
        if (socket.holder == null) {
            socket.pullOut(null, "");
            return;
        }
        ServerPlayerEntity player = server.getServer().getPlayerManager().getPlayer(socket.holder);
        if (player == null) return; // игрок вышел: кабель ждёт его в розетке
        if (!player.isAlive() || player.getWorld() != world
            || player.getPos().add(0, 1, 0).distanceTo(port(pos, state)) > LENGTH) {
            socket.pullOut(player, "Кабель натянулся и отсоединился.");
            return;
        }
        if (socket.phone == null) {
            Phones.PENDING.put(socket.holder, GlobalPos.create(world.getRegistryKey(), pos.toImmutable()));
            return;
        }
        if (!hasPhone(player, socket.phone)) {
            // небольшая задержка: телефон могли просто перекладывать
            if (++socket.missing > 40) socket.pullOut(player, "Кабель отсоединён: телефона нет.");
            return;
        }
        socket.missing = 0;
        Phones.CHARGING.put(socket.phone, world.getTime());
    }

    private static boolean hasPhone(ServerPlayerEntity player, UUID id) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (id.equals(PhoneItem.phoneId(player.getInventory().getStack(i)))) return true;
        }
        return id.equals(PhoneItem.phoneId(player.currentScreenHandler.getCursorStack()));
    }

    /** Кабель выходит из розетки и возвращается игроку. */
    private void pullOut(ServerPlayerEntity player, String message) {
        release();
        world.setBlockState(pos, getCachedState().with(SocketBlock.CABLE, false));
        if (player != null && player.isAlive()) {
            player.getInventory().offerOrDrop(new ItemStack(Phones.CABLE));
            player.sendMessage(Text.literal(message), true);
        } else {
            ItemScatterer.spawn(world, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Phones.CABLE));
        }
    }

    private void sync() {
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_ALL);
    }

    @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        // Ключ пишется всегда: пустые данные клиент игнорирует и не убрал бы кабель.
        nbt.putBoolean("linked", holder != null);
        if (holder != null) nbt.putUuid("holder", holder);
        if (phone != null) nbt.putUuid("phone", phone);
    }

    @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        holder = nbt.containsUuid("holder") ? nbt.getUuid("holder") : null;
        phone = nbt.containsUuid("phone") ? nbt.getUuid("phone") : null;
    }

    @Override public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }
}
