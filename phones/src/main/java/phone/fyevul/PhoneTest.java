package phone.fyevul;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public final class PhoneTest implements FabricGameTest {
    private PhoneMenu open(TestContext ctx, ServerPlayerEntity p) {
        p.interactionManager.interactItem(p, ctx.getWorld(), p.getMainHandStack(), Hand.MAIN_HAND);
        ctx.assertTrue(p.currentScreenHandler instanceof PhoneMenu, "phone did not open");
        return (PhoneMenu) p.currentScreenHandler;
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void simCard(TestContext ctx) {
        for (int i = 0; i < Phones.PHONES.size(); i++) {
            ServerPlayerEntity p = ctx.createMockCreativeServerPlayerInWorld();
            p.getInventory().clear();
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Phones.PHONES.get(i)));
            PhoneMenu menu = open(ctx, p);
            ctx.assertTrue(menu.model() == i && menu.sim() == PhoneMenu.EMPTY, "bad start state");
            menu.onButtonClick(p, PhoneMenu.INSERT_SIM);
            ctx.assertTrue(menu.sim() == PhoneMenu.NO_CARD, "no warning without sim");
            p.getInventory().insertStack(new ItemStack(Phones.SIM));
            menu.onButtonClick(p, PhoneMenu.INSERT_SIM);
            ctx.assertTrue(menu.sim() == PhoneMenu.INSERTED, "sim not inserted");
            ctx.assertTrue(p.getInventory().count(Phones.SIM) == 0, "sim not consumed");
            p.closeHandledScreen();
            ctx.assertTrue(open(ctx, p).sim() == PhoneMenu.INSERTED, "sim forgotten");
        }
        ctx.complete();
    }

    private void use(TestContext ctx, ServerPlayerEntity p, BlockPos pos) {
        p.interactionManager.interactBlock(p, ctx.getWorld(), p.getMainHandStack(), Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(pos), Direction.NORTH, pos, false));
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 700)
    public void charging(TestContext ctx) {
        BlockPos pos = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
        ctx.getWorld().setBlockState(pos, Phones.SOCKET.getDefaultState());
        ServerPlayerEntity p = ctx.createMockCreativeServerPlayerInWorld();
        p.getInventory().clear();
        p.setNoGravity(true);
        p.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5, 0, 0);
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Phones.CABLE));
        use(ctx, p, pos);
        ctx.assertTrue(!ctx.getWorld().getBlockState(pos).get(SocketBlock.CABLE), "cable went in without charger");
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Phones.CHARGER));
        use(ctx, p, pos);
        ctx.assertTrue(ctx.getWorld().getBlockState(pos).get(SocketBlock.CHARGER), "charger not inserted");
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Phones.CABLE));
        use(ctx, p, pos);
        ctx.assertTrue(ctx.getWorld().getBlockState(pos).get(SocketBlock.CABLE), "cable not inserted");
        ctx.assertTrue(p.getMainHandStack().isEmpty(), "cable not consumed");
        ItemStack phone = new ItemStack(Phones.PHONES.get(4));
        PhoneItem.setCharge(phone, 50);
        ctx.runAtTick(5, () -> {
            p.setStackInHand(Hand.MAIN_HAND, phone);
            p.interactionManager.interactItem(p, ctx.getWorld(), phone, Hand.MAIN_HAND);
            SocketEntity socket = (SocketEntity) ctx.getWorld().getBlockEntity(pos);
            ctx.assertTrue(socket.phone() != null, "phone not plugged in");
            ctx.assertTrue(!(p.currentScreenHandler instanceof PhoneMenu), "screen opened while plugging");
        });
        for (int t = 6; t <= 500; t++) ctx.runAtTick(t, () -> p.getInventory().updateItems());
        int[] charged = new int[1];
        ctx.runAtTick(210, () -> {
            charged[0] = PhoneItem.charge(phone);
            ctx.assertTrue(charged[0] >= 53, "did not charge: " + charged[0]);
            p.refreshPositionAndAngles(pos.getX() + 20.5, pos.getY(), pos.getZ(), 0, 0);
        });
        ctx.runAtTick(215, () -> {
            ctx.assertTrue(!ctx.getWorld().getBlockState(pos).get(SocketBlock.CABLE), "cable stayed when far");
            ctx.assertTrue(p.getInventory().count(Phones.CABLE) == 1, "cable not returned");
            charged[0] = PhoneItem.charge(phone);
        });
        ctx.runAtTick(501, () -> {
            ctx.assertTrue(PhoneItem.charge(phone) < charged[0], "did not drain");
            p.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5, 0, 0);
            p.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            use(ctx, p, pos);
            ctx.assertTrue(!ctx.getWorld().getBlockState(pos).get(SocketBlock.CHARGER), "charger not removed");
            ctx.assertTrue(p.getInventory().count(Phones.CHARGER) == 1, "charger not returned");
            ctx.complete();
        });
    }

    private void press(PhoneMenu menu, ServerPlayerEntity p, int... ids) {
        for (int id : ids) menu.onButtonClick(p, id);
    }

    private void pin(PhoneMenu menu, ServerPlayerEntity p, String digits) {
        for (char c : digits.toCharArray()) press(menu, p, PhoneMenu.DIGIT + c - '0');
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void apps(TestContext ctx) {
        ServerPlayerEntity p = ctx.createMockCreativeServerPlayerInWorld();
        p.getInventory().clear();
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Phones.PHONES.get(3)));
        p.getInventory().insertStack(new ItemStack(Phones.SIM));
        PhoneMenu menu = open(ctx, p);
        press(menu, p, PhoneMenu.OPEN_SETTINGS);
        ctx.assertTrue(menu.screen() == PhoneMenu.NO_SIM, "settings opened without sim");
        press(menu, p, PhoneMenu.INSERT_SIM);
        ctx.assertTrue(menu.screen() == PhoneMenu.HOME, "no home");
        press(menu, p, PhoneMenu.OPEN_APP);
        ctx.assertTrue(menu.screen() == PhoneMenu.HOME, "opened app that is not installed");
        press(menu, p, PhoneMenu.OPEN_STORE, PhoneMenu.INSTALL, PhoneMenu.INSTALL + 1);
        ctx.assertTrue(menu.apps() == 3, "apps not installed");
        press(menu, p, PhoneMenu.UNINSTALL, PhoneMenu.BACK, PhoneMenu.OPEN_APP + 1);
        ctx.assertTrue(menu.apps() == 2 && menu.screen() == PhoneMenu.APP + 1, "uninstall or open");
        press(menu, p, PhoneMenu.BACK, PhoneMenu.OPEN_SETTINGS, PhoneMenu.OPEN_SECURITY, PhoneMenu.SET_PIN);
        pin(menu, p, "1234");
        pin(menu, p, "1235");
        ctx.assertTrue(menu.message() == PhoneMenu.MISMATCH && !menu.hasPin(), "mismatch accepted");
        pin(menu, p, "1234");
        pin(menu, p, "1234");
        ctx.assertTrue(menu.hasPin() && menu.screen() == PhoneMenu.SECURITY, "pin not set");
        p.closeHandledScreen();
        menu = open(ctx, p);
        ctx.assertTrue(menu.screen() == PhoneMenu.LOCK, "not locked");
        press(menu, p, PhoneMenu.BACK, PhoneMenu.OPEN_SETTINGS, PhoneMenu.EJECT_SIM);
        ctx.assertTrue(menu.screen() == PhoneMenu.LOCK, "lock bypassed");
        pin(menu, p, "0000");
        ctx.assertTrue(menu.screen() == PhoneMenu.LOCK && menu.message() == PhoneMenu.WRONG_PIN, "wrong pin");
        pin(menu, p, "1234");
        ctx.assertTrue(menu.screen() == PhoneMenu.HOME && menu.apps() == 2, "unlock failed");
        press(menu, p, PhoneMenu.OPEN_SETTINGS, PhoneMenu.OPEN_SECURITY, PhoneMenu.REMOVE_PIN,
            PhoneMenu.BACK, PhoneMenu.EJECT_SIM);
        ctx.assertTrue(menu.screen() == PhoneMenu.NO_SIM && !menu.hasPin(), "eject or remove pin");
        ctx.assertTrue(p.getInventory().count(Phones.SIM) == 1, "sim not returned");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void towers(TestContext ctx) {
        net.minecraft.server.world.ServerWorld world = ctx.getWorld();
        ServerPlayerEntity p = ctx.createMockCreativeServerPlayerInWorld();
        BlockPos base = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
        for (int kind = 0; kind < 3; kind++) {
            net.minecraft.block.BlockState core = Towers.CORES[kind].getDefaultState();
            world.setBlockState(base, core);
            Towers.CORES[kind].onPlaced(world, base, core, p, ItemStack.EMPTY);
            for (var cell : Towers.layout(kind).entrySet()) {
                ctx.assertTrue(world.getBlockState(base.add(cell.getKey())).isOf(cell.getValue().getBlock()), "part missing");
            }
            int far = Towers.RANGE[kind];
            ctx.assertTrue(Towers.signal(world, base) == 4, "no full signal");
            ctx.assertTrue(Towers.signal(world, base.add(far * 9 / 10, 0, 0)) == 1, "no weak signal");
            ctx.assertTrue(Towers.signal(world, base.add(far + 10, 0, 0)) == 0, "signal too far");
            world.removeBlock(base.add(Towers.layout(kind).keySet().iterator().next()), false);
            ctx.assertTrue(world.getBlockState(base).isAir(), "tower not dismantled");
            for (BlockPos offset : Towers.layout(kind).keySet()) {
                ctx.assertTrue(world.getBlockState(base.add(offset)).isAir(), "part left behind");
            }
            ctx.assertTrue(Towers.signal(world, base) == 0, "signal after removal");
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void account(TestContext ctx) {
        ServerPlayerEntity p = ctx.createMockCreativeServerPlayerInWorld();
        p.getInventory().clear();
        ItemStack phone = new ItemStack(Phones.PHONES.get(0));
        p.setStackInHand(Hand.MAIN_HAND, phone);
        p.getInventory().insertStack(new ItemStack(Phones.SIM));
        PhoneMenu menu = open(ctx, p);
        press(menu, p, PhoneMenu.INSERT_SIM);
        int number = Account.data(phone).getInt(Account.NUMBER);
        ctx.assertTrue(number > 100000, "no number");
        press(menu, p, PhoneMenu.OPEN_STORE, PhoneMenu.INSTALL + 3, PhoneMenu.BACK, PhoneMenu.OPEN_APP + 3, PhoneMenu.TARIFF);
        ctx.assertTrue(menu.message() == PhoneMenu.NO_MONEY, "bought without money");
        net.minecraft.component.type.NbtComponent.set(net.minecraft.component.DataComponentTypes.CUSTOM_DATA,
            phone, n -> n.putLong(Account.MONEY, 3000));
        press(menu, p, PhoneMenu.TARIFF);
        ctx.assertTrue(menu.message() == PhoneMenu.BOUGHT && Account.data(phone).getLong(Account.MONEY) == 1000, "buy");
        ctx.assertTrue(Account.minutesLeft(phone, ctx.getWorld().getServer()) == 20, "tariff time");
        press(menu, p, PhoneMenu.BACK, PhoneMenu.OPEN_SETTINGS, PhoneMenu.EJECT_SIM);
        ctx.assertTrue(Account.data(phone).getInt(Account.NUMBER) == 0 && Account.data(phone).getLong(Account.MONEY) == 0, "phone kept account");
        press(menu, p, PhoneMenu.INSERT_SIM);
        ctx.assertTrue(Account.data(phone).getInt(Account.NUMBER) == number
            && Account.data(phone).getLong(Account.MONEY) == 1000, "sim lost account");
        ctx.complete();
    }

    private ServerPlayerEntity caller(TestContext ctx, BlockPos at, boolean tariff) {
        ServerPlayerEntity p = ctx.createMockCreativeServerPlayerInWorld();
        p.getInventory().clear();
        p.setNoGravity(true);
        p.refreshPositionAndAngles(at.getX(), at.getY(), at.getZ(), 0, 0);
        ItemStack phone = new ItemStack(Phones.PHONES.get(1));
        p.setStackInHand(Hand.MAIN_HAND, phone);
        p.getInventory().insertStack(new ItemStack(Phones.SIM));
        PhoneMenu menu = open(ctx, p);
        press(menu, p, PhoneMenu.INSERT_SIM, PhoneMenu.OPEN_STORE, PhoneMenu.INSTALL + 4,
            PhoneMenu.BACK, PhoneMenu.OPEN_APP + 4);
        if (tariff) {
            net.minecraft.component.type.NbtComponent.set(net.minecraft.component.DataComponentTypes.CUSTOM_DATA,
                phone, n -> n.putLong(Account.UNTIL, 1_000_000_000L));
        }
        return p;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "calls", tickLimit = 200)
    public void calls(TestContext ctx) {
        BlockPos base = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
        net.minecraft.server.world.ServerWorld world = ctx.getWorld();
        ServerPlayerEntity a = caller(ctx, base.add(2, 0, 0), true);
        ServerPlayerEntity b = caller(ctx, base.add(0, 0, 2), false);
        PhoneMenu menu = (PhoneMenu) a.currentScreenHandler;
        int number = Account.data(b.getMainHandStack()).getInt(Account.NUMBER);
        for (char c : String.valueOf(number).toCharArray()) press(menu, a, PhoneMenu.DIGIT + c - '0');
        press(menu, a, PhoneMenu.CALL);
        ctx.assertTrue(menu.message() == PhoneMenu.NO_NET, "call without towers");
        world.setBlockState(base, Towers.CORES[0].getDefaultState());
        Towers.CORES[0].onPlaced(world, base, Towers.CORES[0].getDefaultState(), a, ItemStack.EMPTY);
        press(menu, a, PhoneMenu.CALL);
        ctx.assertTrue(Calls.state(a.getUuid()) == Calls.OUTGOING, "no outgoing: " + menu.message());
        ctx.assertTrue(Calls.state(b.getUuid()) == Calls.INCOMING, "no incoming");
        press((PhoneMenu) b.currentScreenHandler, b, PhoneMenu.ACCEPT);
        ctx.assertTrue(Calls.state(a.getUuid()) == Calls.ACTIVE, "not accepted");
        ctx.runAtTick(45, () -> {
            ctx.assertTrue(Calls.state(a.getUuid()) == Calls.ACTIVE, "call dropped by itself");
            world.removeBlock(base, false);
        });
        ctx.runAtTick(90, () -> {
            ctx.assertTrue(Calls.state(a.getUuid()) == Calls.NONE && Calls.state(b.getUuid()) == Calls.NONE,
                "call survived without signal");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "rebuild")
    public void oldTowerRebuilds(TestContext ctx) {
        net.minecraft.server.world.ServerWorld world = ctx.getWorld();
        BlockPos base = ctx.getAbsolutePos(new BlockPos(3, 2, 3));
        world.setBlockState(base, Towers.CORES[1].getDefaultState());
        BlockPos oldBeam = base.add(1, 4, 0), oldPanel = base.add(0, 19, 0);
        world.setBlockState(oldBeam, Towers.BEAM.getDefaultState(), net.minecraft.block.Block.NOTIFY_LISTENERS);
        world.setBlockState(oldPanel, Towers.PANEL.getDefaultState(), net.minecraft.block.Block.NOTIFY_LISTENERS);
        ctx.runAtTick(5, () -> {
            ctx.assertTrue(world.getBlockState(oldBeam).isAir(), "old beam left");
            ctx.assertTrue(world.getBlockState(oldPanel).isOf(Towers.RED), "not rebuilt");
            world.removeBlock(base, false);
            ctx.assertTrue(world.getBlockState(oldPanel).isAir(), "not dismantled");
            ctx.complete();
        });
    }
}
