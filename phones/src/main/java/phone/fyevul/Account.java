package phone.fyevul;

import java.util.UUID;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

/**
 * Номер, деньги и тариф лежат на сим-карте, а пока она в телефоне — на телефоне.
 * Банк пополняет телефон по тем же ключам.
 */
final class Account {
    private Account() {}

    static final String NUMBER = "fyevul_number", MONEY = "fyevul_money", UNTIL = "fyevul_until";
    static final String[] TARIFFS = {"Мини", "Стандарт", "Макс"};
    static final int[] PRICE = {20, 50, 200};     // фьелы
    static final int[] MINUTES = {20, 60, 300};   // минуты работы сервера

    static NbtCompound data(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    static void ensureNumber(ItemStack phone, MinecraftServer server) {
        if (data(phone).getInt(NUMBER) != 0) return;
        int number = Numbers.get(server).next();
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, phone, nbt -> nbt.putInt(NUMBER, number));
    }

    /** Переносит номер, деньги и тариф между сим-картой и телефоном. */
    static void move(ItemStack from, ItemStack to) {
        NbtCompound source = data(from);
        if (source.getInt(NUMBER) == 0) return;
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, to, nbt -> {
            nbt.putInt(NUMBER, source.getInt(NUMBER));
            nbt.putLong(MONEY, source.getLong(MONEY));
            nbt.putLong(UNTIL, source.getLong(UNTIL));
        });
    }

    static void clear(ItemStack stack) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> {
            nbt.remove(NUMBER);
            nbt.remove(MONEY);
            nbt.remove(UNTIL);
        });
    }

    static long minutesLeft(ItemStack phone, MinecraftServer server) {
        long left = data(phone).getLong(UNTIL) - server.getOverworld().getTime();
        return left <= 0 ? 0 : (left + 1199) / 1200;
    }

    static boolean buy(ItemStack phone, int tariff, MinecraftServer server) {
        NbtCompound nbt = data(phone);
        long price = PRICE[tariff] * 100L; // деньги хранятся в фьевах
        if (nbt.getLong(MONEY) < price) return false;
        long until = Math.max(nbt.getLong(UNTIL), server.getOverworld().getTime()) + MINUTES[tariff] * 1200L;
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, phone, data -> {
            data.putLong(MONEY, nbt.getLong(MONEY) - price);
            data.putLong(UNTIL, until);
        });
        return true;
    }

    /** Счётчик выданных номеров. */
    static final class Numbers extends PersistentState {
        private static final Type<Numbers> TYPE = new Type<>(Numbers::new, Numbers::read, null);
        private int last = 100000;

        static Numbers get(MinecraftServer server) {
            return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "fyevulphone_numbers");
        }

        int next() {
            markDirty();
            return ++last;
        }

        private static Numbers read(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            Numbers numbers = new Numbers();
            numbers.last = Math.max(100000, nbt.getInt("last"));
            return numbers;
        }

        @Override public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            nbt.putInt("last", last);
            return nbt;
        }
    }
}
