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
}
