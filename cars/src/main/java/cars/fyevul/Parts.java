package cars.fyevul;

import java.util.List;
import java.util.UUID;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Детали и готовые машины: предметы с данными, материалы из других модов. */
final class Parts {
    private Parts() {}

    static Item item(String namespace, String path) { return Registries.ITEM.get(Identifier.of(namespace, path)); }

    static Item steelSheet() { return item("fyevulmine", "steel_sheet"); }
    static Item aluminiumSheet() { return item("fyevulmine", "aluminium_sheet"); }

    static boolean isSheet(ItemStack stack) {
        return !stack.isEmpty() && (stack.isOf(steelSheet()) || stack.isOf(aluminiumSheet()));
    }

    static boolean isRod(ItemStack stack) {
        return !stack.isEmpty() && (stack.isOf(item("fyevulmine", "steel_rod")) || stack.isOf(item("fyevulmine", "aluminium_rod")));
    }

    static boolean isRubber(ItemStack stack) { return !stack.isEmpty() && stack.isOf(item("fyevuloil", "rubber")); }

    static boolean isCarpet(ItemStack stack) { return !stack.isEmpty() && stack.isIn(ItemTags.WOOL_CARPETS); }

    static boolean isCoal(ItemStack stack) { return stack.isOf(Items.COAL) || stack.isOf(Items.CHARCOAL); }

    static boolean matches(Models.Second second, ItemStack stack) {
        return switch (second) {
            case RUBBER -> isRubber(stack);
            case ROD -> isRod(stack);
            case CARPET -> isCarpet(stack);
            default -> false;
        };
    }

    /** "steel" или "alu" по листу. */
    static String material(ItemStack sheet) { return sheet.isOf(aluminiumSheet()) ? "alu" : "steel"; }

    static String materialName(String material) { return material.equals("alu") ? "алюминий" : "сталь"; }

    static NbtCompound data(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    private static ItemStack tagged(Item item, int count, NbtCompound data, String name, String info) {
        data.putString("info", info);
        ItemStack stack = new ItemStack(item, count);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
        stack.set(DataComponentTypes.ITEM_NAME, Text.literal(name));
        return stack;
    }

    static ItemStack wheel(int size, String material) {
        NbtCompound data = new NbtCompound();
        data.putInt("size", size);
        data.putString("mat", material);
        return tagged(Cars.WHEEL, 1, data, "Колесо " + Models.SIZES[size],
            "Диск: " + materialName(material) + "|Подходит для " + (size == 0 ? "легковых" : "грузовых") + " машин");
    }

    static ItemStack body(Models.Model model, String material) {
        NbtCompound data = new NbtCompound();
        data.putString("model", model.id());
        data.putString("mat", material);
        return tagged(Cars.BODY, 1, data, (model.truck() ? "Кабина: " : "Кузов: ") + model.title(),
            "Материал: " + materialName(material) + "|" + model.year() + " год");
    }

    /** Запоминает содержимое цистерны в предмете. */
    static void putFluid(ItemStack stack, String fluid, int liters) {
        if (liters <= 0) return;
        NbtCompound data = data(stack);
        data.putString("fluid", fluid);
        data.putInt("liters", liters);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
    }

    static ItemStack trailer(Models.Trailer trailer, String material) {
        NbtCompound data = new NbtCompound();
        data.putString("type", trailer.id());
        data.putString("mat", material);
        return tagged(Cars.TRAILER, 1, data, "Прицеп: " + trailer.title(), "Материал: " + materialName(material));
    }

    static ItemStack engine(int kind) {
        NbtCompound data = new NbtCompound();
        data.putInt("kind", kind);
        return tagged(Cars.ENGINE, 1, data, "Двигатель " + Models.ENGINES[kind],
            kind == 0 ? "Для легковых машин" : "Для грузовиков");
    }

    /** Машина как предмет: у неё свой номер (он же у ключа) и остаток топлива. */
    static ItemStack car(Models.Model model, Models.Trailer trailer, String material, UUID id, int fuel) {
        NbtCompound data = new NbtCompound();
        data.putString("model", model.id());
        data.putString("trailer", trailer == null ? "" : trailer.id());
        data.putString("mat", material);
        data.putUuid("car", id);
        data.putInt("fuel", fuel);
        return tagged(Cars.CAR, 1, data, model.title() + (trailer == null ? "" : " + " + trailer.title()),
            model.year() + " год|Кузов: " + materialName(material));
    }

    static ItemStack key(Models.Model model, UUID id) {
        NbtCompound data = new NbtCompound();
        data.putUuid("car", id);
        return tagged(Cars.KEYS.get(model.id()), 1, data, "Ключ: " + model.title(),
            "Ключ зажигания|Номер " + id.toString().substring(0, 8));
    }

    /** Предмет детали: подсказка берётся из данных. */
    static class Part extends Item {
        Part(Settings settings) { super(settings); }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip,
                TooltipType type) {
            String info = data(stack).getString("info");
            if (info.isEmpty()) return;
            for (String line : info.split("\\|")) tooltip.add(Text.literal("§7" + line));
        }
    }
}
