package phone.fyevul;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

final class PhoneItem extends Item {
    private final int model;

    PhoneItem(Settings settings, int model) {
        super(settings);
        this.model = model;
    }

    @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack phone = user.getStackInHand(hand);
        if (!world.isClient) {
            user.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (syncId, inventory, player) -> new PhoneMenu(syncId, phone, hand, model),
                phone.getName()));
        }
        return TypedActionResult.success(phone, world.isClient);
    }
}
