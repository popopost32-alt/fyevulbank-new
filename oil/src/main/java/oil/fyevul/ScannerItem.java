package oil.fyevul;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** Правый клик: есть ли нефть под ногами и где ближайшая. */
final class ScannerItem extends Item {
    private static final String[] SIDES = {"восток", "юго-восток", "юг", "юго-запад", "запад",
        "северо-запад", "север", "северо-восток"};

    ScannerItem(Settings settings) { super(settings); }

    @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (world instanceof ServerWorld server) {
            Deposits.Deposit d = Deposits.nearest(server, player.getBlockPos());
            String text;
            if (d == null) {
                text = "§7Сканер: нефти поблизости нет";
            } else if (d.distance(player.getBlockPos()) <= Deposits.RADIUS) {
                text = "§aНефть под тобой! Глубина " + d.depth() + ", запас " + Deposits.get(server).left(d) + " л";
            } else {
                double angle = Math.atan2(d.z() - player.getZ(), d.x() - player.getX());
                text = "§eНефть: " + (int) d.distance(player.getBlockPos()) + " блоков на "
                    + SIDES[Math.floorMod(Math.round(angle / (Math.PI / 4)), 8)]
                    + " §7(X " + d.x() + ", Z " + d.z() + ")";
            }
            player.sendMessage(Text.literal(text), true);
            player.getItemCooldownManager().set(this, 20);
        }
        return TypedActionResult.success(stack, world.isClient);
    }
}
