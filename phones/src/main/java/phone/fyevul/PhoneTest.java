package phone.fyevul;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;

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
}
