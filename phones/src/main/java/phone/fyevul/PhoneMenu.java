package phone.fyevul;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.util.Hand;

public final class PhoneMenu extends ScreenHandler {
    static final int INSERT_SIM = 1;
    static final int EMPTY = 0, INSERTED = 1, NO_CARD = 2;
    private static final String SIM_KEY = "fyevul_sim";

    private final Property sim = Property.create();
    private final Property model = Property.create();
    private final ItemStack phone; // на клиенте null
    private final Hand hand;

    /** Клиентская сторона: значения приходят с сервера. */
    PhoneMenu(int syncId, PlayerInventory inventory) {
        this(syncId, null, Hand.MAIN_HAND, 0);
    }

    PhoneMenu(int syncId, ItemStack phone, Hand hand, int modelIndex) {
        super(Phones.MENU, syncId);
        this.phone = phone;
        this.hand = hand;
        addProperty(sim);
        addProperty(model);
        model.set(modelIndex);
        if (phone != null && hasSim(phone)) sim.set(INSERTED);
    }

    int sim() { return sim.get(); }
    int model() { return model.get(); }

    static boolean hasSim(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT)
            .copyNbt().getBoolean(SIM_KEY);
    }

    @Override public boolean onButtonClick(PlayerEntity player, int button) {
        if (button != INSERT_SIM || phone == null || !canUse(player) || hasSim(phone)) return false;
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isOf(Phones.SIM)) continue;
            stack.decrement(1);
            NbtComponent.set(DataComponentTypes.CUSTOM_DATA, phone,
                nbt -> nbt.putBoolean(SIM_KEY, true));
            sim.set(INSERTED);
            return true;
        }
        sim.set(NO_CARD);
        return true;
    }

    @Override public boolean canUse(PlayerEntity player) {
        return phone == null || (!phone.isEmpty() && player.getStackInHand(hand) == phone);
    }

    @Override public ItemStack quickMove(PlayerEntity player, int slot) {
        return ItemStack.EMPTY;
    }
}
