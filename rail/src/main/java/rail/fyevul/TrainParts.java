package rail.fyevul;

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

/** Детали и готовые поезда: предметы с данными; материалы берутся из других модов. */
final class TrainParts {
    private TrainParts() {}

    static Item item(String namespace, String path) { return Registries.ITEM.get(Identifier.of(namespace, path)); }

    static Item steelSheet() { return item("fyevulmine", "steel_sheet"); }

    static Item aluminiumSheet() { return item("fyevulmine", "aluminium_sheet"); }

    static boolean isSheet(ItemStack stack) {
        return !stack.isEmpty() && (stack.isOf(steelSheet()) || stack.isOf(aluminiumSheet()));
    }

    static boolean isRod(ItemStack stack) {
        return !stack.isEmpty() && (stack.isOf(item("fyevulmine", "steel_rod")) || stack.isOf(item("fyevulmine", "aluminium_rod")));
    }

    static boolean isCarpet(ItemStack stack) { return !stack.isEmpty() && stack.isIn(ItemTags.WOOL_CARPETS); }

    static boolean isCoal(ItemStack stack) { return stack.isOf(Items.COAL) || stack.isOf(Items.CHARCOAL); }

    static boolean isCopper(ItemStack stack) { return stack.isOf(Items.COPPER_INGOT); }

    static boolean isCanister(ItemStack stack) { return !stack.isEmpty() && stack.isOf(item("fyevuloil", "canister")); }

    static boolean matches(TrainModels.Second second, ItemStack stack) {
        return switch (second) {
            case ROD -> isRod(stack);
            case CARPET -> isCarpet(stack);
            default -> false;
        };
    }

    static boolean matches(TrainModels.Third third, ItemStack stack) {
        return switch (third) {
            case COAL -> isCoal(stack);
            case COPPER -> isCopper(stack);
            default -> false;
        };
    }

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

    static ItemStack bogie(int kind, String material) {
        NbtCompound data = new NbtCompound();
        data.putInt("kind", kind);
        data.putString("mat", material);
        return tagged(Rail.BOGIE, 1, data, "Тележка " + TrainModels.BOGIES[kind],
            "Рама: " + materialName(material) + "|Для " + (kind == 0 ? "вагонов" : "локомотивов"));
    }

    static ItemStack body(TrainModels.Model model, String material) {
        NbtCompound data = new NbtCompound();
        data.putString("model", model.id());
        data.putString("mat", material);
        return tagged(Rail.TRAIN_BODY, 1, data, (model.loco() ? "Кузов: " : "Вагон: ") + model.title(),
            "Материал: " + materialName(material) + "|" + model.year() + " год");
    }

    static ItemStack power(TrainModels.Power power) {
        NbtCompound data = new NbtCompound();
        data.putString("power", power.name());
        return tagged(Rail.POWER_UNIT, 1, data, power.title + " силовой агрегат", "Для локомотивов типа «" + power.title + "»");
    }

    /** Готовый поезд (локомотив или вагон) как предмет; ставится на рельсы. */
    static ItemStack train(TrainModels.Model model, String material, UUID id) {
        return train(model, material, id, 0, -1, -1);
    }

    /** То же с окраской: номер заводской и свои цвета кузова и полосы (-1 — заводские). */
    static ItemStack train(TrainModels.Model model, String material, UUID id, int livery, int main, int stripe) {
        NbtCompound data = new NbtCompound();
        data.putString("model", model.id());
        data.putString("mat", material);
        data.putUuid("train", id);
        data.putInt("livery", livery);
        if (main >= 0) data.putInt("c1", main);
        if (stripe >= 0) data.putInt("c2", stripe);
        String paint = main >= 0 || stripe >= 0 ? "своя" : model.livery(livery).name();
        return tagged(Rail.TRAIN, 1, data, model.title(),
            model.kindName() + "|" + model.country() + ", " + model.year() + " год|Окраска: " + paint + "|Кузов: " + materialName(material));
    }

    /** Предмет детали: подсказка берётся из данных. */
    static class Part extends Item {
        Part(Settings settings) { super(settings); }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
            String info = data(stack).getString("info");
            if (info.isEmpty()) return;
            for (String line : info.split("\\|")) tooltip.add(Text.literal("§7" + line));
        }
    }
}
