package oil.fyevul;

import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** Канистра с белой краской и кисть для разметки. */
final class Paint {
    private Paint() {}

    static final int CAPACITY = 320, PER_DYE = 32;

    private static int read(ItemStack stack, String key) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt().getInt(key);
    }

    private static void write(ItemStack stack, String key, int value) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, nbt -> nbt.putInt(key, value));
    }

    static final class Can extends Item {
        Can(Settings settings) { super(settings); }

        /** Правый клик: залить один белый краситель из инвентаря. */
        @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
            ItemStack can = player.getStackInHand(hand);
            if (!world.isClient) {
                int paint = read(can, "paint");
                PlayerInventory inventory = player.getInventory();
                int slot = -1;
                for (int i = 0; i < inventory.size() && slot < 0; i++) {
                    if (inventory.getStack(i).isOf(Items.WHITE_DYE)) slot = i;
                }
                if (paint > CAPACITY - PER_DYE) {
                    player.sendMessage(Text.literal("Канистра полная"), true);
                } else if (slot < 0 && !player.isCreative()) {
                    player.sendMessage(Text.literal("§cНужен белый краситель в инвентаре"), true);
                } else {
                    if (!player.isCreative()) inventory.getStack(slot).decrement(1);
                    write(can, "paint", paint + PER_DYE);
                    player.sendMessage(Text.literal("Краска: " + (paint + PER_DYE) + " / " + CAPACITY), true);
                    world.playSound(null, player.getBlockPos(), SoundEvents.ITEM_BUCKET_FILL, SoundCategory.PLAYERS, 1, 1.4f);
                }
            }
            return TypedActionResult.success(can, world.isClient);
        }

        @Override public boolean isItemBarVisible(ItemStack stack) { return true; }
        @Override public int getItemBarStep(ItemStack stack) { return 13 * read(stack, "paint") / CAPACITY; }
        @Override public int getItemBarColor(ItemStack stack) { return 0xffffff; }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip,
                                            TooltipType type) {
            tooltip.add(Text.literal("§7Краска: " + read(stack, "paint") + " / " + CAPACITY));
            tooltip.add(Text.literal("§7Нажми, чтобы залить белый краситель"));
        }
    }

    static final class Brush extends Item {
        Brush(Settings settings) { super(settings); }

        /** 0 — стереть, 1…7 — виды разметки. */
        private static int mode(ItemStack brush) {
            int stored = read(brush, "mode");
            return stored == 0 ? Road.LINE : stored - 1;
        }

        private static void next(PlayerEntity player, ItemStack brush) {
            int mode = (mode(brush) + 1) % Road.TITLES.length;
            write(brush, "mode", mode + 1);
            player.sendMessage(Text.literal("Кисть: " + Road.TITLES[mode]), true);
        }

        @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
            ItemStack brush = player.getStackInHand(hand);
            if (!player.isSneaking()) return TypedActionResult.pass(brush);
            if (!world.isClient) next(player, brush);
            return TypedActionResult.success(brush, world.isClient);
        }

        @Override public ActionResult useOnBlock(ItemUsageContext context) {
            PlayerEntity player = context.getPlayer();
            World world = context.getWorld();
            if (player == null) return ActionResult.PASS;
            if (player.isSneaking()) {
                if (!world.isClient) next(player, context.getStack());
                return ActionResult.success(world.isClient);
            }
            BlockState state = world.getBlockState(context.getBlockPos());
            if (!state.isOf(Oil.ASPHALT) && !state.isOf(Oil.ASPHALT_SLAB)) return ActionResult.PASS;
            if (world.isClient) return ActionResult.SUCCESS;
            int mode = mode(context.getStack());
            BlockState painted = state.with(Road.MARK, mode)
                .with(Properties.HORIZONTAL_FACING, context.getHorizontalPlayerFacing());
            if (painted == state) return ActionResult.SUCCESS;
            if (mode != Road.NONE) {
                ItemStack can = ItemStack.EMPTY;
                PlayerInventory inventory = player.getInventory();
                for (int i = 0; i < inventory.size() && can.isEmpty(); i++) {
                    ItemStack stack = inventory.getStack(i);
                    if (stack.getItem() instanceof Can && read(stack, "paint") > 0) can = stack;
                }
                if (can.isEmpty()) {
                    player.sendMessage(Text.literal("§cНужна канистра с краской в инвентаре"), true);
                    return ActionResult.SUCCESS;
                }
                write(can, "paint", read(can, "paint") - 1);
            }
            world.setBlockState(context.getBlockPos(), painted);
            world.playSound(null, context.getBlockPos(), SoundEvents.ITEM_BRUSH_BRUSHING_GENERIC, SoundCategory.BLOCKS, 1, 1);
            return ActionResult.SUCCESS;
        }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip,
                                            TooltipType type) {
            tooltip.add(Text.literal("§7Разметка: " + Road.TITLES[mode(stack)]));
            tooltip.add(Text.literal("§7Присядь и нажми, чтобы сменить"));
        }
    }
}
