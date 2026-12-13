package mine.fyevul;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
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

    @Override public void onInitialize() {
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulmine"))
            .icon(() -> new ItemStack(IRON))
            .entries((context, entries) -> {
                entries.add(COAL);
                entries.add(IRON);
            })
            .build());
        ServerTickEvents.END_WORLD_TICK.register(Quarry::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Quarry.clear());
    }
}
