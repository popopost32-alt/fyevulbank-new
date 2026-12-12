package bank.fyevul;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.property.Properties;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public final class CardTest implements FabricGameTest {
    private BlockPos terminal(TestContext ctx) {
        BlockPos pos = ctx.getAbsolutePos(new BlockPos(2, 2, 2));
        ctx.getWorld().setBlockState(pos, Bank.ATM.getDefaultState());
        ctx.getWorld().setBlockState(pos.up(),
            Bank.ATM.getDefaultState().with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        return pos;
    }

    private ServerPlayerEntity player(TestContext ctx, BlockPos pos) {
        ServerPlayerEntity p = ctx.createMockCreativeServerPlayerInWorld();
        p.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.0, 0, 0);
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Bank.CARD));
        return p;
    }

    private void use(TestContext ctx, ServerPlayerEntity p, BlockPos pos) {
        p.interactionManager.interactBlock(p, ctx.getWorld(), p.getMainHandStack(), Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(pos), Direction.NORTH, pos, false));
    }

    private void leftClick(TestContext ctx, ServerPlayerEntity p, BlockPos pos) {
        p.interactionManager.processBlockBreakingAction(pos,
            PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, Direction.NORTH,
            ctx.getWorld().getTopY(), 0);
    }

    private void inserted(TestContext ctx, ServerPlayerEntity p, String how) {
        ctx.assertTrue(p.currentScreenHandler instanceof Bank.Menu, how + ": screen did not open");
        ctx.assertTrue(p.getMainHandStack().isEmpty(), how + ": card stayed in hand");
        p.currentScreenHandler.onButtonClick(p, Bank.FINISH);
        ctx.assertTrue(p.getInventory().count(Bank.CARD) == 1, how + ": card was not returned");
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void leftClickInserts(TestContext ctx) {
        BlockPos pos = terminal(ctx);
        ServerPlayerEntity p = player(ctx, pos);
        leftClick(ctx, p, pos);
        inserted(ctx, p, "left click");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void rightClickInserts(TestContext ctx) {
        BlockPos pos = terminal(ctx);
        ServerPlayerEntity p = player(ctx, pos);
        use(ctx, p, pos.up());
        inserted(ctx, p, "right click");
        ctx.complete();
    }

    private Bank.Menu menu(ServerPlayerEntity p) { return (Bank.Menu) p.currentScreenHandler; }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void depositAndWithdraw(TestContext ctx) {
        BlockPos pos = terminal(ctx);
        ServerPlayerEntity p = player(ctx, pos);
        int bill = Bank.COINS.length; // купюра 1 фьел
        use(ctx, p, pos);
        menu(p).onButtonClick(p, Bank.DEPOSIT);
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Bank.denom(bill).item()));
        use(ctx, p, pos);
        ctx.assertTrue(p.getMainHandStack().isEmpty(), "bill was not accepted");
        use(ctx, p, pos);
        menu(p).onButtonClick(p, Bank.CONFIRM);
        ctx.assertTrue(menu(p).balance == 100, "deposit not credited");
        menu(p).onButtonClick(p, Bank.OPEN_WITHDRAW);
        menu(p).onButtonClick(p, Bank.TAKE + bill);
        ctx.assertTrue(menu(p).balance == 0, "withdrawal not debited");
        ctx.assertTrue(p.getInventory().count(Bank.denom(bill).item()) == 1, "bill not given");
        menu(p).onButtonClick(p, Bank.FINISH);
        ctx.assertTrue(p.getInventory().count(Bank.CARD) == 1, "card not returned");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void creativeTab(TestContext ctx) {
        net.minecraft.item.ItemGroup group = net.minecraft.registry.Registries.ITEM_GROUP
            .get(net.minecraft.util.Identifier.of("fyevulbank", "main"));
        ctx.assertTrue(group != null, "tab is missing");
        group.updateEntries(new net.minecraft.item.ItemGroup.DisplayContext(
            ctx.getWorld().getEnabledFeatures(), false, ctx.getWorld().getRegistryManager()));
        ctx.assertTrue(group.getDisplayStacks().size() == 20, "wrong number of items in tab");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void phoneTopUp(TestContext ctx) {
        BlockPos pos = terminal(ctx);
        ServerPlayerEntity p = player(ctx, pos);
        p.getInventory().clear();
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Bank.CARD));
        ItemStack phone = new ItemStack(net.minecraft.item.Items.STICK);
        net.minecraft.component.type.NbtComponent.set(net.minecraft.component.DataComponentTypes.CUSTOM_DATA,
            phone, n -> { n.putBoolean("fyevul_sim", true); n.putInt("fyevul_number", 100001); });
        p.getInventory().setStack(9, phone);
        int bill = Bank.COINS.length + 3; // купюра 10 фьел
        use(ctx, p, pos);
        menu(p).onButtonClick(p, Bank.DEPOSIT);
        p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Bank.denom(bill).item()));
        use(ctx, p, pos);
        use(ctx, p, pos);
        menu(p).onButtonClick(p, Bank.CONFIRM);
        menu(p).onButtonClick(p, Bank.OPEN_PHONE);
        ctx.assertTrue(menu(p).number == 100001, "phone not found");
        menu(p).onButtonClick(p, Bank.TOPUP);
        ctx.assertTrue(menu(p).balance == 0 && menu(p).phoneMoney == 1000, "top up failed");
        ctx.assertTrue(!menu(p).onButtonClick(p, Bank.TOPUP), "top up without money");
        ctx.complete();
    }
}
