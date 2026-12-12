package bank.fyevul;

import java.util.*;
import com.mojang.serialization.MapCodec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.block.*;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.*;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

public final class Bank implements ModInitializer {
    static final int[] COINS = {1, 2, 5, 10, 25, 50};
    static final int[] BILLS = {1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000};
    static final int MAIN = 0, REVIEW = 1, WITHDRAW = 2, COLLECT = 3, PHONE = 4;
    static final int FINISH = 1, BACK = 2, DEPOSIT = 3, OPEN_WITHDRAW = 4;
    static final int CANCEL = 5, CONFIRM = 6, OPEN_PHONE = 7, TOPUP = 10, TAKE = 20;
    static final int[] TOPUPS = {10, 50, 100, 500};
    static final String CARD_ID = "fyevul_account";

    record Denom(Item item, int face, boolean bill) {
        long value() { return bill ? face * 100L : face; }
        String label() { return face + (bill ? " фьел" : " фьев"); }
    }

    private static final List<Denom> MONEY = new ArrayList<>();
    private static final Map<UUID, Session> ACTIVE = new HashMap<>();
    static final Item CARD = registerItem("card", new Item(new Item.Settings().maxCount(1)));
    static final Terminal ATM = Registry.register(Registries.BLOCK, id("terminal"),
        new Terminal(AbstractBlock.Settings.create().strength(2.5f)
            .pistonBehavior(PistonBehavior.BLOCK)));
    static final Item ATM_ITEM = registerItem("terminal", new BlockItem(ATM, new Item.Settings()));
    static final ExtendedScreenHandlerType<Menu, String> MENU = Registry.register(
        Registries.SCREEN_HANDLER, id("terminal"),
        new ExtendedScreenHandlerType<Menu, String>(Menu::new, PacketCodecs.STRING));

    private static Identifier id(String path) { return Identifier.of("fyevulbank", path); }
    private static Item registerItem(String path, Item item) {
        return Registry.register(Registries.ITEM, id(path), item);
    }
    static Denom denom(int i) { return MONEY.get(i); }
    static int denomCount() { return MONEY.size(); }
    static String format(long value) {
        return (value / 100) + " фьел " + (value % 100) + " фьев";
    }

    @Override public void onInitialize() {
        for (int n : COINS) addMoney(n, false);
        for (int n : BILLS) addMoney(n, true);

        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulbank"))
            .icon(() -> new ItemStack(CARD))
            .entries((context, entries) -> {
                entries.add(ATM_ITEM);
                entries.add(CARD);
                for (Denom d : MONEY) entries.add(d.item());
            })
            .build());

        AttackBlockCallback.EVENT.register((player, world, hand, pos, side) -> {
            if (player.isSpectator() || !player.getMainHandStack().isOf(CARD)
                || !world.getBlockState(pos).isOf(ATM)) return ActionResult.PASS;
            if (player instanceof ServerPlayerEntity p && world instanceof ServerWorld sw) {
                insertCard(p, sw, lower(world.getBlockState(pos), pos));
            }
            return ActionResult.SUCCESS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            BlockPos pos = hit.getBlockPos();
            BlockState state = world.getBlockState(pos);
            if (hand != Hand.MAIN_HAND || player.isSpectator() || !state.isOf(ATM))
                return ActionResult.PASS;
            if (player instanceof ServerPlayerEntity p && world instanceof ServerWorld sw) {
                useTerminal(p, sw, lower(state, pos));
            }
            return ActionResult.SUCCESS;
        });

        ServerPlayConnectionEvents.DISCONNECT.register(
            (handler, server) -> ACTIVE.remove(handler.player.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ACTIVE.clear());

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Ledger db = ledger(server);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                Session s = ACTIVE.get(p.getUuid());
                if (s != null && !valid(p, s)) {
                    if (p.currentScreenHandler instanceof Menu) p.closeHandledScreen();
                    ACTIVE.remove(p.getUuid());
                }
                if (p.isAlive() && !p.isSpectator() && !ACTIVE.containsKey(p.getUuid())
                    && db.held.containsKey(p.getUuid())) {
                    returnHeld(p, db);
                }
            }
        });
    }

    private static void addMoney(int n, boolean bill) {
        MONEY.add(new Denom(registerItem((bill ? "bill_" : "coin_") + n,
            new Item(new Item.Settings())), n, bill));
    }

    private static Denom findMoney(ItemStack stack) {
        for (Denom d : MONEY) if (stack.isOf(d.item())) return d;
        return null;
    }

    private static BlockPos lower(BlockState state, BlockPos pos) {
        return state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
            ? pos.down() : pos;
    }

    private static boolean paired(ServerWorld world, BlockPos pos) {
        BlockState bottom = world.getBlockState(pos);
        BlockState top = world.getBlockState(pos.up());
        return bottom.isOf(ATM) && top.isOf(ATM)
            && bottom.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
            && top.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
            && bottom.get(Properties.HORIZONTAL_FACING) == top.get(Properties.HORIZONTAL_FACING);
    }

    private static boolean closeEnough(ServerPlayerEntity p, BlockPos pos) {
        return p.getPos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= 36
            || p.getPos().squaredDistanceTo(Vec3d.ofCenter(pos.up())) <= 36;
    }

    private static boolean valid(ServerPlayerEntity p, Session s) {
        return p.isAlive() && !p.isSpectator() && p.getWorld() == s.world
            && closeEnough(p, s.pos) && paired(s.world, s.pos);
    }

    private static void say(ServerPlayerEntity p, String message) {
        p.sendMessage(Text.literal(message), true);
    }

    private static Ledger ledger(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
            .getOrCreate(Ledger.TYPE, "fyevulbank_accounts");
    }

    private static Ledger ledger(ServerPlayerEntity p) { return ledger(p.getServer()); }

    private static String account(ItemStack stack) {
        NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (data == null) return "";
        NbtCompound nbt = data.copyNbt();
        return nbt.containsUuid(CARD_ID) ? nbt.getUuid(CARD_ID).toString() : "";
    }

    private static void insertCard(ServerPlayerEntity p, ServerWorld world, BlockPos pos) {
        if (!p.isAlive() || !closeEnough(p, pos) || !paired(world, pos)) return;
        if (ACTIVE.containsKey(p.getUuid())) {
            say(p, "У тебя уже вставлена карта.");
            return;
        }
        for (Session other : ACTIVE.values()) {
            if (other.world == world && other.pos.equals(pos)) {
                say(p, "Терминал занят.");
                return;
            }
        }

        Ledger db = ledger(p);
        returnHeld(p, db);
        ItemStack hand = p.getMainHandStack();
        if (!hand.isOf(CARD)) return;
        ItemStack card = hand.copyWithCount(1);
        if (account(card).isEmpty()) {
            NbtComponent data = card.get(DataComponentTypes.CUSTOM_DATA);
            NbtCompound nbt = data == null ? new NbtCompound() : data.copyNbt();
            nbt.putUuid(CARD_ID, UUID.randomUUID());
            card.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
        }
        hand.decrement(1); // Карта физически уходит из руки, в том числе в креативе.
        Held held = new Held(card);
        db.held.put(p.getUuid(), held);
        db.markDirty();
        Session s = new Session(world, pos, held);
        ACTIVE.put(p.getUuid(), s);
        open(p, s, MAIN);
    }

    private static void useTerminal(ServerPlayerEntity p, ServerWorld world, BlockPos pos) {
        Session s = ACTIVE.get(p.getUuid());
        if (s == null && p.getMainHandStack().isOf(CARD)) {
            insertCard(p, world, pos);
            return;
        }
        if (s == null || s.world != world || !s.pos.equals(pos) || !valid(p, s)) {
            say(p, "Вставь карту: возьми её в руку и нажми ПКМ по терминалу.");
            return;
        }
        if (s.page != COLLECT) {
            open(p, s, s.page);
            return;
        }
        ItemStack hand = p.getMainHandStack();
        if (hand.isEmpty() || p.isSneaking()) {
            open(p, s, REVIEW);
            return;
        }
        Denom d = findMoney(hand);
        if (d == null || !d.bill()) {
            say(p, "Терминал принимает купюры. Shift + ПКМ — проверить взнос.");
            return;
        }
        if (s.held.cash.size() >= 256) {
            open(p, s, REVIEW);
            return;
        }
        s.held.cash.add(hand.copyWithCount(1));
        hand.decrement(1);
        ledger(p).markDirty();
        say(p, "К зачислению: " + format(s.held.total()) + " · Shift + ПКМ — проверить");
    }

    private static void returnHeld(ServerPlayerEntity p, Ledger db) {
        Held held = db.held.remove(p.getUuid());
        if (held == null) return;
        p.getInventory().offerOrDrop(held.card);
        refund(p, held);
        db.markDirty();
    }

    private static void refund(ServerPlayerEntity p, Held held) {
        for (ItemStack cash : held.cash) p.getInventory().offerOrDrop(cash);
        held.cash.clear();
    }

    /** Первый телефон с сим-картой в инвентаре (мод телефонов хранит номер в данных предмета). */
    private static ItemStack findPhone(ServerPlayerEntity p) {
        for (int i = 0; i < p.getInventory().size(); i++) {
            ItemStack stack = p.getInventory().getStack(i);
            NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
            if (data != null && data.copyNbt().getBoolean("fyevul_sim")
                && data.copyNbt().getInt("fyevul_number") != 0) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static void open(ServerPlayerEntity p, Session s, int page) {
        s.page = page;
        long balance = ledger(p).balance(account(s.held.card));
        ItemStack phone = findPhone(p);
        NbtCompound nbt = phone.isEmpty() ? new NbtCompound()
            : phone.get(DataComponentTypes.CUSTOM_DATA).copyNbt();
        String data = page + ":" + balance + ":" + s.held.total() + ":"
            + nbt.getInt("fyevul_number") + ":" + nbt.getLong("fyevul_money");
        p.openHandledScreen(new ExtendedScreenHandlerFactory<String>() {
            @Override public String getScreenOpeningData(ServerPlayerEntity ignored) {
                return data;
            }
            @Override public Text getDisplayName() {
                return Text.literal("ФьевулБанк");
            }
            @Override public ScreenHandler createMenu(int syncId, PlayerInventory inventory,
                                                     PlayerEntity player) {
                return new Menu(syncId, inventory, data);
            }
        });
    }

    public static final class Menu extends ScreenHandler {
        final int page;
        final long balance, pending, number, phoneMoney;

        Menu(int syncId, PlayerInventory inventory, String data) {
            super(MENU, syncId);
            String[] fields = data.split(":");
            page = Integer.parseInt(fields[0]);
            balance = Long.parseLong(fields[1]);
            pending = Long.parseLong(fields[2]);
            number = Long.parseLong(fields[3]);
            phoneMoney = Long.parseLong(fields[4]);
        }

        @Override public ItemStack quickMove(PlayerEntity player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override public boolean canUse(PlayerEntity player) {
            if (!(player instanceof ServerPlayerEntity p)) return true;
            Session s = ACTIVE.get(p.getUuid());
            return s != null && s.page == page && valid(p, s);
        }

        @Override public boolean onButtonClick(PlayerEntity player, int button) {
            if (!(player instanceof ServerPlayerEntity p) || p.currentScreenHandler != this
                || !canUse(p)) return false;
            Session s = ACTIVE.get(p.getUuid());
            Ledger db = ledger(p);
            String key = account(s.held.card);

            if (button == FINISH) {
                ACTIVE.remove(p.getUuid());
                p.closeHandledScreen();
                returnHeld(p, db);
                return true;
            }
            if (button == BACK && page != MAIN) {
                open(p, s, MAIN);
                return true;
            }
            if (page == MAIN && button == DEPOSIT) {
                s.page = COLLECT;
                p.closeHandledScreen();
                say(p, "ПКМ с купюрой — внести. ПКМ пустой рукой — проверить взнос.");
                return true;
            }
            if (page == MAIN && button == OPEN_WITHDRAW) {
                open(p, s, WITHDRAW);
                return true;
            }
            if (page == MAIN && button == OPEN_PHONE) {
                open(p, s, PHONE);
                return true;
            }
            if (page == PHONE && button >= TOPUP && button < TOPUP + TOPUPS.length) {
                long amount = TOPUPS[button - TOPUP] * 100L;
                long current = db.balance(key);
                ItemStack phone = findPhone(p);
                if (phone.isEmpty() || current < amount) return false;
                db.balances.put(key, current - amount);
                db.markDirty();
                NbtComponent.set(DataComponentTypes.CUSTOM_DATA, phone,
                    n -> n.putLong("fyevul_money", n.getLong("fyevul_money") + amount));
                open(p, s, PHONE);
                return true;
            }
            if (page == REVIEW && button == CANCEL) {
                refund(p, s.held);
                db.markDirty();
                open(p, s, MAIN);
                return true;
            }
            if (page == REVIEW && button == CONFIRM) {
                long amount = s.held.total();
                long current = db.balance(key);
                if (amount <= 0 || current > Long.MAX_VALUE - amount) return false;
                db.balances.put(key, current + amount);
                s.held.cash.clear();
                db.markDirty();
                open(p, s, MAIN);
                return true;
            }
            if (page == WITHDRAW && button >= TAKE && button < TAKE + MONEY.size()) {
                Denom d = denom(button - TAKE);
                long current = db.balance(key);
                if (current < d.value()) return false;
                db.balances.put(key, current - d.value());
                db.markDirty();
                p.getInventory().offerOrDrop(new ItemStack(d.item()));
                open(p, s, WITHDRAW);
                return true;
            }
            return false;
        }
    }

    private static final class Session {
        final ServerWorld world;
        final BlockPos pos;
        final Held held;
        int page = MAIN;
        Session(ServerWorld world, BlockPos pos, Held held) {
            this.world = world;
            this.pos = pos.toImmutable();
            this.held = held;
        }
    }

    private static final class Held {
        final ItemStack card;
        final List<ItemStack> cash = new ArrayList<>();
        Held(ItemStack card) { this.card = card; }

        long total() {
            long sum = 0;
            for (ItemStack stack : cash) {
                Denom d = findMoney(stack);
                if (d != null && d.bill()) sum += d.value() * stack.getCount();
            }
            return sum;
        }
    }

    private static final class Ledger extends PersistentState {
        static final Type<Ledger> TYPE = new Type<>(Ledger::new, Ledger::read, null);
        final Map<String, Long> balances = new HashMap<>();
        final Map<UUID, Held> held = new HashMap<>();

        long balance(String key) { return balances.getOrDefault(key, 0L); }

        static Ledger read(NbtCompound nbt, RegistryWrapper.WrapperLookup regs) {
            Ledger db = new Ledger();
            NbtCompound accounts = nbt.getCompound("balances");
            for (String key : accounts.getKeys()) {
                db.balances.put(key, Math.max(0L, accounts.getLong(key)));
            }
            NbtList saved = nbt.getList("held", 10);
            for (int i = 0; i < saved.size(); i++) {
                NbtCompound row = saved.getCompound(i);
                if (!row.containsUuid("player")) continue;
                ItemStack card = ItemStack.fromNbt(regs, row.getCompound("card"))
                    .orElse(ItemStack.EMPTY);
                if (!card.isOf(CARD)) continue;
                Held entry = new Held(card);
                NbtList cash = row.getList("cash", 10);
                for (int j = 0; j < cash.size(); j++) {
                    ItemStack.fromNbt(regs, cash.get(j)).ifPresent(entry.cash::add);
                }
                db.held.put(row.getUuid("player"), entry);
            }
            return db;
        }

        @Override public NbtCompound writeNbt(NbtCompound nbt,
                                               RegistryWrapper.WrapperLookup regs) {
            NbtCompound accounts = new NbtCompound();
            balances.forEach(accounts::putLong);
            nbt.put("balances", accounts);
            NbtList saved = new NbtList();
            held.forEach((player, value) -> {
                NbtCompound row = new NbtCompound();
                row.putUuid("player", player);
                row.put("card", value.card.encode(regs));
                NbtList cash = new NbtList();
                for (ItemStack stack : value.cash) cash.add(stack.encode(regs));
                row.put("cash", cash);
                saved.add(row);
            });
            nbt.put("held", saved);
            return nbt;
        }
    }

    public static final class Terminal extends Block {
        public static final MapCodec<Terminal> CODEC = createCodec(Terminal::new);

        Terminal(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState()
                .with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
                .with(Properties.HORIZONTAL_FACING, Direction.NORTH));
        }

        @Override public MapCodec<Terminal> getCodec() { return CODEC; }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> b) {
            b.add(Properties.DOUBLE_BLOCK_HALF, Properties.HORIZONTAL_FACING);
        }

        @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
            BlockPos above = ctx.getBlockPos().up();
            return ctx.getWorld().isInBuildLimit(above)
                && ctx.getWorld().getBlockState(above).isAir()
                ? getDefaultState().with(Properties.HORIZONTAL_FACING,
                    ctx.getHorizontalPlayerFacing().getOpposite())
                : null;
        }

        @Override public void onPlaced(World world, BlockPos pos, BlockState state,
                                       LivingEntity placer, ItemStack stack) {
            if (!world.isClient) {
                world.setBlockState(pos.up(),
                    state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER),
                    Block.NOTIFY_ALL);
            }
        }

        @Override protected BlockState getStateForNeighborUpdate(
            BlockState state, Direction direction, BlockState neighbor, WorldAccess world,
            BlockPos pos, BlockPos neighborPos
        ) {
            DoubleBlockHalf half = state.get(Properties.DOUBLE_BLOCK_HALF);
            Direction towardOther = half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
            if (direction == towardOther && (!neighbor.isOf(this)
                || neighbor.get(Properties.DOUBLE_BLOCK_HALF) == half
                || neighbor.get(Properties.HORIZONTAL_FACING)
                    != state.get(Properties.HORIZONTAL_FACING))) return Blocks.AIR.getDefaultState();
            return super.getStateForNeighborUpdate(state, direction, neighbor, world, pos, neighborPos);
        }

        @Override public BlockState onBreak(World world, BlockPos pos, BlockState state,
                                             PlayerEntity player) {
            // Обе половины без таблицы добычи. При ручной добыче выдаётся один терминал.
            if (!world.isClient && !player.isCreative()) {
                Block.dropStack(world, pos, new ItemStack(ATM_ITEM));
            }
            return super.onBreak(world, pos, state, player);
        }
    }
}
