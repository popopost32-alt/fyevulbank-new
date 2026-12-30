package cars.fyevul;

import java.util.List;
import java.util.UUID;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Машина в виде предмета: ставится на землю, держит номер ключа и остаток топлива. */
final class CarItem extends Parts.Part {
    CarItem(Settings settings) { super(settings); }

    @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        NbtCompound data = Parts.data(stack);
        Models.Model model = Models.model(data.getString("model"));
        tooltip.add(Text.literal("§7Бак: " + data.getInt("fuel") + " / " + model.tank() + " л ("
            + (model.fluid().equals("DIESEL") ? "дизель" : "бензин") + ")"));
        tooltip.add(Text.literal("§8ПКМ по земле — поставить"));
    }

    @Override public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        if (world.isClient) return ActionResult.SUCCESS;
        ItemStack stack = context.getStack();
        NbtCompound data = Parts.data(stack);
        Models.Model model = Models.model(data.getString("model"));
        EntityType<CarEntity> type = model.truck() ? Cars.TRUCK_TYPE : Cars.CAR_TYPE;
        CarEntity car = type.create(world);
        if (car == null) return ActionResult.FAIL;
        BlockPos at = context.getBlockPos().offset(context.getSide());
        float yaw = player == null ? 0 : player.getYaw();
        car.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        UUID id = data.containsUuid("car") ? data.getUuid("car") : UUID.randomUUID();
        car.setup(model, data.getString("trailer"), data.contains("mat") ? data.getString("mat") : "steel", id,
            data.getInt("fuel"), yaw);
        car.setTank(data.getString("fluid"), data.getInt("liters"));
        if (!world.isSpaceEmpty(car) || !Hulls.fits(car)) {
            if (player != null) player.sendMessage(Text.literal("§eЗдесь мало места для машины"), true);
            car.discard();
            return ActionResult.FAIL;
        }
        world.spawnEntity(car);
        stack.decrementUnlessCreative(1, player);
        return ActionResult.SUCCESS;
    }
}
