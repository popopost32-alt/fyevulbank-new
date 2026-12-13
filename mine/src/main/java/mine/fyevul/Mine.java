package mine.fyevul;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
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

    static final Item COAL = item("coal_quarry", new Quarry.QuarryItem(false, new Item.Settings().maxCount(1)));
    static final Item IRON = item("iron_quarry", new Quarry.QuarryItem(true, new Item.Settings().maxCount(1)));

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

    @Override public void onInitialize() {
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulmine"))
            .icon(() -> new ItemStack(IRON))
            .entries((context, entries) -> {
                entries.add(COAL);
                entries.add(IRON);
                entries.add(COAL_ORE);
                entries.add(IRON_ORE);
                entries.add(DEEP_IRON_ORE);
            })
            .build());
        ServerTickEvents.END_WORLD_TICK.register(Quarry::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Quarry.clear());
    }
}
