package phone.fyevul;

import java.util.UUID;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

final class PhoneItem extends Item {
    /** 1% разряда каждые 12 секунд: полный заряд держится 20 минут. */
    static final int DRAIN_TICKS = 240;
    /** 1% заряда каждые 2 секунды: полная зарядка чуть больше 3 минут. */
    static final int CHARGE_TICKS = 40;
    private static final String CHARGE_KEY = "fyevul_charge";
    private static final String ID_KEY = "fyevul_id";

    private final int model;

    PhoneItem(Settings settings, int model) {
        super(settings);
        this.model = model;
    }

    private static NbtCompound data(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    /** Новый телефон заряжен полностью. */
    static int charge(ItemStack stack) {
        NbtCompound nbt = data(stack);
        return nbt.contains(CHARGE_KEY) ? nbt.getInt(CHARGE_KEY) : 100;
    }

    static void setCharge(ItemStack stack, int value) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack,
            nbt -> nbt.putInt(CHARGE_KEY, Math.max(0, Math.min(100, value))));
    }

    static UUID phoneId(ItemStack stack) {
        NbtCompound nbt = data(stack);
        return nbt.containsUuid(ID_KEY) ? nbt.getUuid(ID_KEY) : null;
    }

    static UUID ensureId(ItemStack stack) {
        UUID id = phoneId(stack);
        if (id != null) return id;
        UUID created = UUID.randomUUID();
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> nbt.putUuid(ID_KEY, created));
        return created;
    }

    static boolean isCharging(ItemStack stack, World world) {
        UUID id = phoneId(stack);
        if (id == null) return false;
        Long last = Phones.CHARGING.get(id);
        return last != null && world.getTime() - last <= 1;
    }

    @Override public void inventoryTick(ItemStack stack, World world, Entity entity,
                                        int slot, boolean selected) {
        if (world.isClient) return;
        long time = world.getTime();
        if (isCharging(stack, world)) {
            if (time % CHARGE_TICKS == 0 && charge(stack) < 100) setCharge(stack, charge(stack) + 1);
        } else if (time % DRAIN_TICKS == 0 && charge(stack) > 0) {
            setCharge(stack, charge(stack) - 1);
        }
    }

    // Без этого телефон в руке дёргался бы при каждом изменении заряда.
    @Override public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand,
                                                            ItemStack oldStack, ItemStack newStack) {
        return oldStack.getItem() != newStack.getItem();
    }

    @Override public boolean isItemBarVisible(ItemStack stack) { return true; }

    @Override public int getItemBarStep(ItemStack stack) {
        return Math.round(13f * charge(stack) / 100f);
    }

    @Override public int getItemBarColor(ItemStack stack) {
        int charge = charge(stack);
        return charge > 50 ? 0x40e060 : charge > 20 ? 0xf0c030 : 0xf04040;
    }

    @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack phone = user.getStackInHand(hand);
        if (!world.isClient) {
            // Если игрок держит конец кабеля, ПКМ телефоном подключает его.
            if (user instanceof ServerPlayerEntity player && SocketEntity.plugPending(player, phone)) {
                return TypedActionResult.success(phone, false);
            }
            user.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (syncId, inventory, p) -> new PhoneMenu(syncId, phone, hand, model, world, p),
                phone.getName()));
        }
        return TypedActionResult.success(phone, world.isClient);
    }
}
