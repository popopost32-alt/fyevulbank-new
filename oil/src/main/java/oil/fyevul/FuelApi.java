package oil.fyevul;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Открытый вход для других модов (ФьевулАвто): забрать топливо из канистры или пистолета колонки. */
public final class FuelApi {
    private FuelApi() {}

    /** Забирает до max литров жидкости fluid (имя: FUEL, DIESEL…). Возвращает сколько забрали. */
    public static int take(World world, ItemStack stack, String fluid, int max) {
        if (stack.isEmpty() || max <= 0) return 0;
        if (stack.getItem() instanceof Fuel.Canister) {
            int liters = Fuel.Canister.liters(stack);
            if (liters <= 0 || !Fuel.Canister.fluid(stack).name().equals(fluid)) return 0;
            int moved = Math.min(max, liters);
            Fuel.Canister.set(stack, Fuel.Canister.fluid(stack), liters - moved);
            return moved;
        }
        if (stack.getItem() instanceof Fuel.Nozzle) {
            Fuel.ColumnEntity column = Fuel.Nozzle.column(world, stack);
            if (column == null || column.amount <= 0 || !column.fluid.name().equals(fluid)) return 0;
            int moved = Math.min(max, column.amount);
            column.amount -= moved;
            column.sync();
            return moved;
        }
        return 0;
    }

    /** Сколько литров и какой жидкости в предмете: "FUEL:40", пусто если ничего. */
    public static String content(ItemStack stack) {
        if (stack.getItem() instanceof Fuel.Canister && Fuel.Canister.liters(stack) > 0) {
            return Fuel.Canister.fluid(stack).name() + ":" + Fuel.Canister.liters(stack);
        }
        return "";
    }

    /**
     * Нажатие шлангом по сущности-цистерне (ФьевулАвто). Возвращает true, если шланг обработал нажатие.
     * Сущность должна иметь методы fuelFluid, fuelAmount, fuelCapacity, fuelAdd, fuelRemove, fuelPoint.
     */
    public static boolean hose(net.minecraft.entity.player.PlayerEntity player, ItemStack stack,
            net.minecraft.entity.Entity entity) {
        if (!(stack.getItem() instanceof Fuel.Hose)) return false;
        Hoses.EntityEnd end = Hoses.EntityEnd.of(entity);
        if (end == null) return false;
        if (!player.getWorld().isClient) Hoses.click(player, stack, end);
        return true;
    }
}
