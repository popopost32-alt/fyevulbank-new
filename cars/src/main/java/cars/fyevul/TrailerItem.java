package cars.fyevul;

import java.util.List;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Прицеп: деталь для сборки грузовика, а если нажать по земле — ставится отдельным прицепом. */
final class TrailerItem extends Parts.Part {
    TrailerItem(Settings settings) { super(settings); }

    @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        tooltip.add(Text.literal("§8ПКМ по земле — поставить отдельно"));
        NbtCompound data = Parts.data(stack);
        if (data.getInt("liters") > 0) tooltip.add(Text.literal("§7В цистерне: " + data.getInt("liters") + " л"));
    }

    @Override public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        if (world.isClient) return ActionResult.SUCCESS;
        ItemStack stack = context.getStack();
        NbtCompound data = Parts.data(stack);
        String kind = data.getString("type");
        if (kind.isEmpty()) kind = Models.TRAILERS.get(0).id();
        TrailerEntity trailer = Cars.TRAILER_TYPE.create(world);
        if (trailer == null) return ActionResult.FAIL;
        BlockPos at = context.getBlockPos().offset(context.getSide());
        float yaw = player == null ? 0 : player.getYaw();
        double rad = Math.toRadians(yaw);
        // центр прицепа ставим на 5 блоков вперёд от точки, куда нажали: тогда он «ложится» по взгляду игрока
        trailer.refreshPositionAndAngles(at.getX() + 0.5 - Math.sin(rad) * 5.2, at.getY(), at.getZ() + 0.5 + Math.cos(rad) * 5.2, yaw, 0);
        trailer.setup(kind, data.contains("mat") ? data.getString("mat") : "steel", yaw);
        if (!world.isSpaceEmpty(trailer) || !Hulls.fits(trailer)) {
            if (player != null) player.sendMessage(Text.literal("§eЗдесь мало места для прицепа"), true);
            trailer.discard();
            return ActionResult.FAIL;
        }
        trailer.setFluid(data.getString("fluid"), data.getInt("liters"));
        world.spawnEntity(trailer);
        stack.decrementUnlessCreative(1, player);
        return ActionResult.SUCCESS;
    }
}
