package oil.fyevul;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Шланг между двумя ёмкостями: бочка, колонка, цистерна-прицеп. Нажми шлангом по первой
 * (откуда), потом по второй (куда): топливо потечёт само, пока игрок рядом.
 */
final class Hoses {
    private Hoses() {}

    static final int RATE = 8;      // литров за тик (160 л/с): полная цистерна за минуту-две
    static final double LENGTH = 14; // дальше этого шланг не тянется

    /** Один конец шланга. */
    interface End {
        Fluid fluid();
        int amount();
        int capacity();
        int add(Fluid fluid, int liters);   // сколько принято
        int remove(int liters);             // сколько забрано
        Vec3d point();
        boolean valid();
        String title();
        String key();
    }

    /** Линия шланга для клиента: рисуется, пока приходят обновления. */
    record Line(int id, double x1, double y1, double z1, double x2, double y2, double z2) implements CustomPayload {
        static final Id<Line> ID = new Id<>(Oil.id("hose_line"));
        static final PacketCodec<RegistryByteBuf, Line> CODEC = new PacketCodec<>() {
            @Override public Line decode(RegistryByteBuf buf) {
                return new Line(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble());
            }

            @Override public void encode(RegistryByteBuf buf, Line v) {
                buf.writeVarInt(v.id);
                buf.writeDouble(v.x1).writeDouble(v.y1).writeDouble(v.z1);
                buf.writeDouble(v.x2).writeDouble(v.y2).writeDouble(v.z2);
            }
        };
        @Override public Id<Line> getId() { return ID; }
    }

    static final class Job {
        final End from, to;
        final Fluid fluid;
        final UUID player;
        final int id;
        int moved;
        Job(End from, End to, Fluid fluid, UUID player, int id) {
            this.from = from;
            this.to = to;
            this.fluid = fluid;
            this.player = player;
            this.id = id;
        }
    }

    static final List<Job> JOBS = new ArrayList<>();
    private static int nextId;

    static void register() {
        PayloadTypeRegistry.playS2C().register(Line.ID, Line.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(Hoses::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> JOBS.clear());
    }

    private static void say(PlayerEntity player, String text) { player.sendMessage(Text.literal(text), true); }

    // ---- концы ----

    static final class BarrelEnd implements End {
        final Fuel.BarrelEntity barrel;
        BarrelEnd(Fuel.BarrelEntity barrel) { this.barrel = barrel; }
        @Override public Fluid fluid() { return barrel.amount > 0 ? barrel.fluid() : Fluid.NONE; }
        @Override public int amount() { return barrel.amount; }
        @Override public int capacity() { return Fuel.BarrelEntity.CAPACITY; }
        @Override public int add(Fluid fluid, int liters) { return barrel.accept(fluid, liters); }
        @Override public int remove(int liters) {
            int taken = Math.min(liters, barrel.amount);
            barrel.amount -= taken;
            if (taken > 0) barrel.markDirty();
            return taken;
        }
        @Override public Vec3d point() { return barrel.getPos().toCenterPos().add(0, -0.1, 0); }
        @Override public boolean valid() { return !barrel.isRemoved(); }
        @Override public String title() { return "бочка (" + barrel.fluid().title.toLowerCase() + ")"; }
        @Override public String key() { return "b:" + barrel.getPos().asLong(); }
        /** Бочка принимает только своё топливо. */
        boolean accepts(Fluid fluid) { return barrel.fluid() == fluid; }
    }

    static final class ColumnEnd implements End {
        final Fuel.ColumnEntity column;
        ColumnEnd(Fuel.ColumnEntity column) { this.column = column; }
        @Override public Fluid fluid() { return column.amount > 0 ? column.fluid : Fluid.NONE; }
        @Override public int amount() { return column.amount; }
        @Override public int capacity() { return Fuel.ColumnEntity.CAPACITY; }
        @Override public int add(Fluid fluid, int liters) {
            if (column.amount > 0 && column.fluid != fluid) return 0;
            int taken = Math.min(liters, capacity() - column.amount);
            if (taken <= 0) return 0;
            column.fluid = fluid;
            column.amount += taken;
            column.sync();
            return taken;
        }
        @Override public int remove(int liters) {
            int taken = Math.min(liters, column.amount);
            column.amount -= taken;
            if (column.amount == 0) column.fluid = Fluid.NONE;
            if (taken > 0) column.sync();
            return taken;
        }
        @Override public Vec3d point() { return column.getPos().toCenterPos().add(0, 0.2, 0); }
        @Override public boolean valid() { return !column.isRemoved(); }
        @Override public String title() { return "колонка"; }
        @Override public String key() { return "b:" + column.getPos().asLong(); }
    }

    /** Цистерна из ФьевулАвто: методы fuel*() ищутся по имени, чтобы моды не зависели друг от друга. */
    static final class EntityEnd implements End {
        private record Api(Method fluid, Method amount, Method capacity, Method add, Method remove, Method point) {}
        private static final Map<Class<?>, Api> APIS = new HashMap<>();
        final Entity entity;
        private final Api api;

        private EntityEnd(Entity entity, Api api) {
            this.entity = entity;
            this.api = api;
        }

        static EntityEnd of(Entity entity) {
            Api api = APIS.computeIfAbsent(entity.getClass(), type -> {
                try {
                    return new Api(method(type, "fuelFluid"), method(type, "fuelAmount"), method(type, "fuelCapacity"),
                        method(type, "fuelAdd", String.class, int.class), method(type, "fuelRemove", int.class),
                        method(type, "fuelPoint"));
                } catch (ReflectiveOperationException e) {
                    return null;
                }
            });
            if (api == null) return null;
            EntityEnd end = new EntityEnd(entity, api);
            return end.capacity() > 0 ? end : null; // не цистерна
        }

        private static Method method(Class<?> type, String name, Class<?>... args) throws NoSuchMethodException {
            Method method = type.getDeclaredMethod(name, args);
            method.setAccessible(true);
            return method;
        }

        private Object call(Method method, Object... args) {
            try {
                return method.invoke(entity, args);
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }

        @Override public Fluid fluid() {
            Object name = call(api.fluid);
            return name instanceof String s && !s.isEmpty() ? Fluid.valueOf(s) : Fluid.NONE;
        }
        @Override public int amount() { return call(api.amount) instanceof Integer i ? i : 0; }
        @Override public int capacity() { return call(api.capacity) instanceof Integer i ? i : 0; }
        @Override public int add(Fluid fluid, int liters) {
            return call(api.add, fluid.name(), liters) instanceof Integer i ? i : 0;
        }
        @Override public int remove(int liters) { return call(api.remove, liters) instanceof Integer i ? i : 0; }
        @Override public Vec3d point() { return call(api.point) instanceof Vec3d v ? v : entity.getPos(); }
        @Override public boolean valid() { return !entity.isRemoved(); }
        @Override public String title() { return "цистерна"; }
        @Override public String key() { return "e:" + entity.getUuid(); }
    }

    // ---- нажатия ----

    private static NbtCompound data(ItemStack stack) {
        NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
        return data == null ? new NbtCompound() : data.copyNbt();
    }

    private static void select(ItemStack hose, String key) {
        NbtCompound nbt = data(hose);
        if (key.isEmpty()) nbt.remove("from"); else nbt.putString("from", key);
        hose.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    private static End resolve(World world, String key) {
        if (key.startsWith("e:")) {
            if (world instanceof ServerWorld server) {
                Entity entity = server.getEntity(UUID.fromString(key.substring(2)));
                return entity == null ? null : EntityEnd.of(entity);
            }
            return null;
        }
        if (key.startsWith("b:")) {
            BlockPos pos = BlockPos.fromLong(Long.parseLong(key.substring(2)));
            if (world.getBlockEntity(pos) instanceof Fuel.BarrelEntity barrel) return new BarrelEnd(barrel);
            if (world.getBlockEntity(pos) instanceof Fuel.ColumnEntity column) return new ColumnEnd(column);
        }
        return null;
    }

    static void clear(ItemStack hose) { select(hose, ""); }

    /** Шланг в руке нажали по концу: первый раз — «откуда», второй — «куда», и начинается перекачка. */
    static void click(PlayerEntity player, ItemStack hose, End end) {
        String saved = data(hose).getString("from");
        End from = saved.isEmpty() ? null : resolve(player.getWorld(), saved);
        if (from == null || !from.valid()) {
            select(hose, end.key());
            say(player, "Шланг подключён: §e" + end.title() + " (" + end.amount() + " л)§r. Теперь нажми по тому, "
                + "куда лить §7(Shift + ПКМ по воздуху — отменить)");
            return;
        }
        select(hose, "");
        if (from.key().equals(end.key())) {
            say(player, "Шланг отключён");
            return;
        }
        if (from.amount() <= 0 || from.fluid() == Fluid.NONE) {
            say(player, "§e" + cap(from.title()) + " пустая — качать нечего");
            return;
        }
        Fluid fluid = from.fluid();
        if (end.fluid() != Fluid.NONE && end.fluid() != fluid
            || end instanceof BarrelEnd barrel && !barrel.accepts(fluid)) {
            say(player, "§eТам другое топливо: " + (end.fluid() == Fluid.NONE ? "бочка для другого" : end.fluid().title));
            return;
        }
        if (end.amount() >= end.capacity()) {
            say(player, "§e" + cap(end.title()) + " полная");
            return;
        }
        if (player.getPos().distanceTo(from.point()) > LENGTH || player.getPos().distanceTo(end.point()) > LENGTH) {
            say(player, "§eШланг не достаёт: подойди ближе (" + (int) LENGTH + " блоков)");
            return;
        }
        JOBS.removeIf(job -> job.from.key().equals(from.key()) && job.to.key().equals(end.key()));
        JOBS.add(new Job(from, end, fluid, player.getUuid(), ++nextId));
        say(player, "Перекачка: §e" + from.title() + " → " + end.title() + "§r, " + fluid.title.toLowerCase()
            + ". Не уходи далеко от шланга");
        player.getWorld().playSound(null, BlockPos.ofFloored(from.point()), SoundEvents.ITEM_BUCKET_FILL,
            SoundCategory.BLOCKS, 0.8f, 1f);
    }

    private static String cap(String text) { return text.substring(0, 1).toUpperCase() + text.substring(1); }

    private static void tick(MinecraftServer server) {
        if (JOBS.isEmpty()) return;
        Iterator<Job> it = JOBS.iterator();
        while (it.hasNext()) {
            Job job = it.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(job.player);
            String stop = null;
            if (!job.from.valid() || !job.to.valid()) stop = "Шланг отсоединился";
            else if (player == null || !player.isAlive()) stop = "";
            else if (player.getPos().distanceTo(job.from.point()) > LENGTH
                || player.getPos().distanceTo(job.to.point()) > LENGTH) stop = "§eШланг натянулся и отсоединился";
            else if (job.from.amount() <= 0) stop = "§aГотово: перелито " + job.moved + " л (источник пуст)";
            else if (job.to.amount() >= job.to.capacity()) stop = "§aГотово: перелито " + job.moved + " л (ёмкость полная)";
            if (stop == null) {
                int want = Math.min(RATE, job.from.amount());
                int taken = job.to.add(job.fluid, want);
                if (taken <= 0) {
                    stop = "§eТам другое топливо или нет места. Перелито " + job.moved + " л";
                } else {
                    job.from.remove(taken);
                    job.moved += taken;
                }
            }
            if (stop != null) {
                if (player != null && !stop.isEmpty()) player.sendMessage(Text.literal(stop), true);
                it.remove();
                continue;
            }
            long time = server.getOverworld().getTime();
            if (player != null && time % 16 == 0) {
                player.getWorld().playSound(null, BlockPos.ofFloored(job.to.point()), SoundEvents.BLOCK_WATER_AMBIENT,
                    SoundCategory.BLOCKS, 0.35f, 1.5f);
            }
            if (player != null && time % 10 == 0) {
                player.sendMessage(Text.literal("Перекачка: " + job.moved + " л  ·  в «" + job.to.title() + "» "
                    + job.to.amount() + " / " + job.to.capacity()), true);
            }
            if (time % 4 == 0) {
                Vec3d a = job.from.point(), b = job.to.point();
                Line line = new Line(job.id, a.x, a.y, a.z, b.x, b.y, b.z);
                for (ServerPlayerEntity viewer : server.getPlayerManager().getPlayerList()) {
                    if (viewer.getWorld() == player.getWorld() && viewer.getPos().squaredDistanceTo(a) < 96 * 96) {
                        ServerPlayNetworking.send(viewer, line);
                    }
                }
            }
        }
    }
}
