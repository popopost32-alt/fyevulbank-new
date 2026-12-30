package cars.fyevul;

import java.lang.reflect.Method;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Связь с ФьевулНефтью без прямой зависимости: через открытый oil.fyevul.FuelApi. */
final class Fuels {
    private Fuels() {}

    private static Method take;
    private static boolean tried;

    /** Забирает до max литров жидкости (FUEL, DIESEL) из канистры или пистолета колонки. */
    static int take(World world, ItemStack stack, String fluid, int max) {
        if (!tried) {
            tried = true;
            try {
                take = Class.forName("oil.fyevul.FuelApi")
                    .getMethod("take", World.class, ItemStack.class, String.class, int.class);
            } catch (ReflectiveOperationException e) {
                take = null;
            }
        }
        if (take == null || stack.isEmpty()) return 0;
        try {
            return (Integer) take.invoke(null, world, stack, fluid, max);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    private static Method hose;
    private static boolean triedHose;

    /** Шланг из ФьевулНефти в руке игрока нажали по цистерне: true, если шланг это обработал. */
    static boolean hose(net.minecraft.entity.player.PlayerEntity player, net.minecraft.util.Hand hand,
            net.minecraft.entity.Entity entity) {
        ItemStack stack = player.getStackInHand(hand);
        if (stack.isEmpty() || !net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).toString()
            .equals("fyevuloil:hose")) return false;
        if (!triedHose) {
            triedHose = true;
            try {
                hose = Class.forName("oil.fyevul.FuelApi").getMethod("hose",
                    net.minecraft.entity.player.PlayerEntity.class, ItemStack.class, net.minecraft.entity.Entity.class);
            } catch (ReflectiveOperationException e) {
                hose = null;
            }
        }
        if (hose == null) return false;
        try {
            return (Boolean) hose.invoke(null, player, stack, entity);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
