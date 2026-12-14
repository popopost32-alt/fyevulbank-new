package mine.fyevul;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class Mine implements ModInitializer {
    static Identifier id(String path) { return Identifier.of("fyevulmine", path); }

    private static Item item(String name, Item item) {
        return Registry.register(Registries.ITEM, id(name), item);
    }

    static final Item COAL = item("coal_quarry", new Quarry.QuarryItem(Quarry.Type.COAL, new Item.Settings().maxCount(1)));
    static final Item IRON = item("iron_quarry", new Quarry.QuarryItem(Quarry.Type.IRON, new Item.Settings().maxCount(1)));

    private static Furnace.Core panel(Furnace.Kind kind) {
        return Registry.register(Registries.BLOCK, id(kind.id), new Furnace.Core(kind,
            AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(-1, 3600000).dropsNothing()
                .luminance(state -> state.get(Furnace.LIT) ? 13 : 0)));
    }

    private static Ores.Ore ore(String name, String spentName, Block like) {
        Ores.Ore ore = Registry.register(Registries.BLOCK, id(name), new Ores.Ore(AbstractBlock.Settings.copy(like)));
        item(name, new BlockItem(ore, new Item.Settings()));
        ore.spent = Registry.register(Registries.BLOCK, id(spentName), new Ores.Spent(ore,
            AbstractBlock.Settings.copy(Blocks.COBBLESTONE).strength(-1, 3600000).dropsNothing()));
        return ore;
    }

    static final Ores.Ore COAL_ORE = ore("coal_ore", "spent_coal", Blocks.COAL_ORE);
    static final Ores.Ore IRON_ORE = ore("iron_ore", "spent_iron", Blocks.IRON_ORE);
    static final Ores.Ore DEEP_IRON_ORE = ore("deepslate_iron_ore", "spent_deep_iron", Blocks.DEEPSLATE_IRON_ORE);

    static final Item STEEL = item("steel_ingot", new Item(new Item.Settings()));
    static final Item ALUMINIUM = item("aluminium_ingot", new Item(new Item.Settings()));
    static final Item RAW_BAUXITE = item("raw_bauxite", new Item(new Item.Settings()));
    static final Ores.Ore BAUXITE_ORE = ore("bauxite_ore", "spent_bauxite", Blocks.IRON_ORE);
    static final Item BAUXITE_QUARRY = item("bauxite_quarry",
        new Quarry.QuarryItem(Quarry.Type.BAUXITE, new Item.Settings().maxCount(1)));
    static final Furnace.Core FURNACE = panel(Furnace.Kind.BLAST);
    static final Furnace.Core ALU_FURNACE = panel(Furnace.Kind.ALU);
    static final Furnace.Core SHEET_MILL = panel(Furnace.Kind.SHEET);
    static final Furnace.Core ROD_MILL = panel(Furnace.Kind.ROD);
    static final BlockEntityType<Furnace.Entity> FURNACE_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
        id("furnace"), BlockEntityType.Builder.create(Furnace.Entity::new, FURNACE, ALU_FURNACE, SHEET_MILL, ROD_MILL).build(null));
    static final Map<Furnace.Kind, ScreenHandlerType<Furnace.Menu>> MENUS = new EnumMap<>(Furnace.Kind.class);
    static {
        for (Furnace.Kind kind : Furnace.Kind.values()) {
            MENUS.put(kind, Registry.register(Registries.SCREEN_HANDLER, id(kind.id), new ScreenHandlerType<>(
                (syncId, inventory) -> new Furnace.Menu(syncId, inventory, kind), FeatureFlags.VANILLA_FEATURES)));
        }
    }
    static final Item STEEL_SHEET = item("steel_sheet", new Item(new Item.Settings()));
    static final Item ALUMINIUM_SHEET = item("aluminium_sheet", new Item(new Item.Settings()));
    static final Item STEEL_ROD = item("steel_rod", new Item(new Item.Settings()));
    static final Item ALUMINIUM_ROD = item("aluminium_rod", new Item(new Item.Settings()));
    static final Item SHEET_MILL_ITEM = item("sheet_mill", new Furnace.FurnaceItem(SHEET_MILL,
        new Item.Settings().maxCount(1)));
    static final Item ROD_MILL_ITEM = item("rod_mill", new Furnace.FurnaceItem(ROD_MILL,
        new Item.Settings().maxCount(1)));
    static final Item STEEL_FURNACE = item("steel_furnace", new Furnace.FurnaceItem(FURNACE,
        new Item.Settings().maxCount(1)));
    static final Item ALU_FURNACE_ITEM = item("aluminium_furnace", new Furnace.FurnaceItem(ALU_FURNACE,
        new Item.Settings().maxCount(1)));

    @Override public void onInitialize() {
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulmine"))
            .icon(() -> new ItemStack(IRON))
            .entries((context, entries) -> {
                entries.add(COAL);
                entries.add(IRON);
                entries.add(BAUXITE_QUARRY);
                entries.add(COAL_ORE);
                entries.add(IRON_ORE);
                entries.add(DEEP_IRON_ORE);
                entries.add(STEEL_FURNACE);
                entries.add(ALU_FURNACE_ITEM);
                entries.add(SHEET_MILL_ITEM);
                entries.add(ROD_MILL_ITEM);
                entries.add(STEEL);
                entries.add(BAUXITE_ORE);
                entries.add(RAW_BAUXITE);
                entries.add(ALUMINIUM);
                entries.add(STEEL_SHEET);
                entries.add(ALUMINIUM_SHEET);
                entries.add(STEEL_ROD);
                entries.add(ALUMINIUM_ROD);
            })
            .build());
        ServerTickEvents.END_WORLD_TICK.register(Quarry::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Quarry.clear());
    }
}
