package phone.fyevul;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** Вся логика телефона выполняется на сервере: клиент только нажимает кнопки. */
public final class PhoneMenu extends ScreenHandler {
    // экраны
    static final int NO_SIM = 0, LOCK = 1, HOME = 2, SETTINGS = 3, ABOUT = 4, MEMORY = 5,
        SECURITY = 6, PIN_NEW = 7, PIN_REPEAT = 8, STORE = 9, APP = 10, GAMES = 19; // APP + номер приложения
    // кнопки
    static final int INSERT_SIM = 1, OPEN_SETTINGS = 2, OPEN_STORE = 3, OPEN_GAMES = 4, OPEN_ABOUT = 6,
        OPEN_MEMORY = 7, OPEN_SECURITY = 8, EJECT_SIM = 9, SET_PIN = 10, REMOVE_PIN = 11,
        BACK = 12, ERASE = 13, TARIFF = 60, CALL = 70, HANGUP = 71, ACCEPT = 72, DIGIT = 20, INSTALL = 30, UNINSTALL = 40, OPEN_APP = 50;
    static final int EMPTY = 0, INSERTED = 1, NO_CARD = 2; // состояние сим-карты
    static final int WRONG_PIN = 1, MISMATCH = 2, SAVED = 3, NO_SPACE = 4, NO_MONEY = 5, BOUGHT = 6,
        NO_TARIFF = 7, NO_NET = 8, UNAVAILABLE = 9, BUSY = 10; // сообщения
    static final int PIN_LENGTH = 4;
    private static final String SIM_KEY = "fyevul_sim";
    static final String APPS_KEY = "fyevul_apps";

    private final Property sim = Property.create();
    private final Property model = Property.create();
    private final Property charge = Property.create();
    private final Property charging = Property.create();
    private final Property screen = Property.create();
    private final Property apps = Property.create();
    private final Property hasPin = Property.create();
    private final Property typedLength = Property.create();
    private final Property message = Property.create();

    private final Property signal = Property.create();
    private final Property numberHigh = Property.create();
    private final Property numberLow = Property.create();
    private final Property money = Property.create();
    private final Property minutes = Property.create();

    private final Property callState = Property.create();
    private final Property peerHigh = Property.create();
    private final Property peerLow = Property.create();
    private final Property dialHigh = Property.create();
    private final Property dialLow = Property.create();

    private final ItemStack phone; // на клиенте null
    private final Hand hand;
    private World world;           // только на сервере
    private net.minecraft.util.math.BlockPos holderPos = net.minecraft.util.math.BlockPos.ORIGIN;
    private PlayerEntity owner;
    private String typed = "";
    private String firstPin = "";

    /** Клиентская сторона: значения приходят с сервера. */
    PhoneMenu(int syncId, PlayerInventory inventory) {
        this(syncId, null, Hand.MAIN_HAND, 0);
        charge.set(100);
    }

    PhoneMenu(int syncId, ItemStack phone, Hand hand, int modelIndex, World world, PlayerEntity owner) {
        this(syncId, phone, hand, modelIndex);
        this.owner = owner;
        this.holderPos = owner.getBlockPos();
        this.world = world;
        if (hasSim(phone)) Account.ensureNumber(phone, world.getServer());
        charge.set(PhoneItem.charge(phone));
        apps.set(data(phone).getInt(APPS_KEY));
        sim.set(hasSim(phone) ? INSERTED : EMPTY);
        boolean locked = PinStore.get(world.getServer()).has(PhoneItem.phoneId(phone));
        hasPin.set(locked ? 1 : 0);
        screen.set(locked ? LOCK : unlockedScreen());
    }

    private PhoneMenu(int syncId, ItemStack phone, Hand hand, int modelIndex) {
        super(Phones.MENU, syncId);
        this.phone = phone;
        this.hand = hand;
        for (Property property : new Property[] {sim, model, charge, charging, screen, apps,
                hasPin, typedLength, message, signal, numberHigh, numberLow, money, minutes,
                callState, peerHigh, peerLow, dialHigh, dialLow}) addProperty(property);
        model.set(modelIndex);
    }

    int sim() { return sim.get(); }
    int model() { return model.get(); }
    int charge() { return charge.get(); }
    boolean charging() { return charging.get() == 1; }
    int screen() { return screen.get(); }
    int apps() { return apps.get(); }
    boolean hasPin() { return hasPin.get() == 1; }
    int typedLength() { return typedLength.get(); }
    int message() { return message.get(); }
    int signal() { return signal.get(); }
    int number() { return numberHigh.get() * 1000 + numberLow.get(); }
    int money() { return money.get(); }
    int minutes() { return minutes.get(); }
    int callState() { return callState.get(); }
    int peer() { return peerHigh.get() * 1000 + peerLow.get(); }
    int dialed() { return dialHigh.get() * 1000 + dialLow.get(); }

    /** Показывает экран звонка, когда звонок появляется. */
    private void updateCall() {
        if (!(owner instanceof net.minecraft.server.network.ServerPlayerEntity player)) return;
        int state = Calls.state(player.getUuid());
        int number = Calls.peer(player.getUuid());
        boolean appeared = state != Calls.NONE && callState.get() == Calls.NONE;
        callState.set(state);
        peerHigh.set(number / 1000);
        peerLow.set(number % 1000);
        int current = screen.get();
        if (appeared && current != LOCK && current != NO_SIM && current != PIN_NEW && current != PIN_REPEAT
            && PhoneData.installed(apps.get(), PhoneData.CALL_APP)) show(APP + PhoneData.CALL_APP);
    }

    private void call(PlayerEntity player, int button) {
        if (!(player instanceof net.minecraft.server.network.ServerPlayerEntity caller) || !hasSim(phone)) return;
        int state = Calls.state(caller.getUuid());
        if (button == BACK) show(HOME);
        else if (button == HANGUP) Calls.end(caller.server, caller.getUuid(), "Звонок завершён.");
        else if (button == ACCEPT) Calls.accept(caller);
        else if (state == Calls.NONE) {
            if (button >= DIGIT && button < DIGIT + 10 && typed.length() < 6) typed += button - DIGIT;
            else if (button == ERASE && !typed.isEmpty()) typed = typed.substring(0, typed.length() - 1);
            else if (button == CALL && !typed.isEmpty()) {
                message.set(Calls.start(caller, phone, Integer.parseInt(typed)));
            }
            int number = typed.isEmpty() ? 0 : Integer.parseInt(typed);
            dialHigh.set(number / 1000);
            dialLow.set(number % 1000);
        }
        updateCall();
    }

    private static net.minecraft.nbt.NbtCompound data(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    static boolean hasSim(ItemStack stack) { return data(stack).getBoolean(SIM_KEY); }

    private int unlockedScreen() { return hasSim(phone) ? HOME : NO_SIM; }

    @Override public void sendContentUpdates() {
        if (phone != null && world != null) {
            if (owner != null) holderPos = owner.getBlockPos();
            charge.set(PhoneItem.charge(phone));
            charging.set(PhoneItem.isCharging(phone, world) ? 1 : 0);
            net.minecraft.nbt.NbtCompound nbt = Account.data(phone);
            int number = nbt.getInt(Account.NUMBER);
            numberHigh.set(number / 1000);
            numberLow.set(number % 1000);
            money.set((int) Math.min(32000, nbt.getLong(Account.MONEY) / 100));
            minutes.set((int) Math.min(32000, Account.minutesLeft(phone, world.getServer())));
            signal.set(hasSim(phone) && world.getTime() % 20 == 0 || signal.get() == 0 && hasSim(phone)
                ? Towers.signal((net.minecraft.server.world.ServerWorld) world, holderPos) : signal.get());
        }
        if (phone != null && world != null) updateCall();
        super.sendContentUpdates();
    }

    @Override public boolean onButtonClick(PlayerEntity player, int button) {
        if (phone == null || !canUse(player) || PhoneItem.charge(phone) == 0) return false;
        message.set(0);
        int current = screen.get();
        switch (current) {
            case NO_SIM -> { if (button == INSERT_SIM) insertSim(player); }
            case LOCK, PIN_NEW, PIN_REPEAT -> keypad(button);
            case HOME -> {
                if (button == OPEN_SETTINGS) show(SETTINGS);
                else if (button == OPEN_STORE) show(STORE);
                else if (button == OPEN_GAMES && PhoneData.anyGame(apps.get())) show(GAMES);
                else if (button >= OPEN_APP && button < OPEN_APP + PhoneData.APPS.length
                    && PhoneData.installed(apps.get(), button - OPEN_APP)) show(APP + button - OPEN_APP);
            }
            case GAMES -> {
                if (button == BACK) show(HOME);
                else if (button >= OPEN_APP + PhoneData.FIRST_GAME && button < OPEN_APP + PhoneData.APPS.length
                    && PhoneData.installed(apps.get(), button - OPEN_APP)) show(APP + button - OPEN_APP);
            }
            case SETTINGS -> {
                if (button == OPEN_ABOUT) show(ABOUT);
                else if (button == OPEN_MEMORY) show(MEMORY);
                else if (button == OPEN_SECURITY) show(SECURITY);
                else if (button == EJECT_SIM) ejectSim(player);
                else if (button == BACK) show(HOME);
            }
            case ABOUT, MEMORY -> { if (button == BACK) show(SETTINGS); }
            case SECURITY -> {
                if (button == SET_PIN) show(PIN_NEW);
                else if (button == REMOVE_PIN && hasPin()) {
                    PinStore.get(world.getServer()).remove(PhoneItem.phoneId(phone));
                    hasPin.set(0);
                } else if (button == BACK) show(SETTINGS);
            }
            case STORE -> store(button);
            case APP + 4 -> call(player, button);
            case APP + 3 -> {
                if (button == BACK) show(HOME);
                else if (button >= TARIFF && button < TARIFF + Account.TARIFFS.length && hasSim(phone)) {
                    message.set(Account.buy(phone, button - TARIFF, world.getServer()) ? BOUGHT : NO_MONEY);
                }
            }
            default -> {
                boolean game = current >= APP + PhoneData.FIRST_GAME && current < APP + PhoneData.APPS.length;
                if (button == BACK) show(game ? GAMES : HOME);
            }
        }
        return true;
    }

    private void show(int next) {
        typed = "";
        dialHigh.set(0);
        dialLow.set(0);
        typedLength.set(0);
        screen.set(next);
    }

    private void keypad(int button) {
        int current = screen.get();
        if (button == BACK && current != LOCK) {
            show(SECURITY);
            return;
        }
        if (button == ERASE && !typed.isEmpty()) typed = typed.substring(0, typed.length() - 1);
        if (button >= DIGIT && button < DIGIT + 10) typed += button - DIGIT;
        typedLength.set(typed.length());
        if (typed.length() < PIN_LENGTH) return;

        String entered = typed;
        PinStore pins = PinStore.get(world.getServer());
        if (current == LOCK) {
            if (pins.matches(PhoneItem.phoneId(phone), entered)) show(unlockedScreen());
            else { show(LOCK); message.set(WRONG_PIN); }
        } else if (current == PIN_NEW) {
            firstPin = entered;
            show(PIN_REPEAT);
        } else if (entered.equals(firstPin)) {
            pins.set(PhoneItem.ensureId(phone), entered);
            hasPin.set(1);
            show(SECURITY);
            message.set(SAVED);
        } else {
            show(PIN_NEW);
            message.set(MISMATCH);
        }
    }

    private void store(int button) {
        if (button == BACK) {
            show(HOME);
            return;
        }
        int mask = apps.get();
        for (int app = 0; app < PhoneData.APPS.length; app++) {
            if (button == INSTALL + app && !PhoneData.installed(mask, app)) {
                if (PhoneData.usedGb(mask) + PhoneData.APP_GB[app] > PhoneData.CAPACITY[model.get()]) {
                    message.set(NO_SPACE);
                    return;
                }
                mask |= 1 << app;
            } else if (button == UNINSTALL + app) {
                mask &= ~(1 << app);
            }
        }
        int saved = mask;
        apps.set(saved);
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, phone, nbt -> nbt.putInt(APPS_KEY, saved));
    }

    private void insertSim(PlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isOf(Phones.SIM)) continue;
            Account.move(stack, phone);
            stack.decrement(1);
            Account.ensureNumber(phone, world.getServer());
            NbtComponent.set(DataComponentTypes.CUSTOM_DATA, phone, nbt -> nbt.putBoolean(SIM_KEY, true));
            sim.set(INSERTED);
            show(HOME);
            return;
        }
        sim.set(NO_CARD);
    }

    private void ejectSim(PlayerEntity player) {
        if (!hasSim(phone)) return;
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, phone, nbt -> nbt.putBoolean(SIM_KEY, false));
        ItemStack card = new ItemStack(Phones.SIM);
        Account.move(phone, card);
        Account.clear(phone);
        signal.set(0);
        player.getInventory().offerOrDrop(card);
        sim.set(EMPTY);
        show(NO_SIM);
    }

    @Override public boolean canUse(PlayerEntity player) {
        return phone == null || (!phone.isEmpty() && player.getStackInHand(hand) == phone);
    }

    @Override public ItemStack quickMove(PlayerEntity player, int slot) {
        return ItemStack.EMPTY;
    }
}
