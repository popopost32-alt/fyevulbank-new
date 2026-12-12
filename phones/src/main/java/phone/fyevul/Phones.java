package phone.fyevul;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class Phones implements ModInitializer {
    /** Порядок важен: по номеру модели выбираются обои. */
    static final String[] MODELS = {"yablofon", "samfon", "huafon", "tehfon", "fyevulphon"};
    static final List<Item> PHONES = new ArrayList<>();
    static final Item SIM = register("sim_card", new Item(new Item.Settings().maxCount(16)));
    static final ScreenHandlerType<PhoneMenu> MENU = Registry.register(Registries.SCREEN_HANDLER,
        id("phone"), new ScreenHandlerType<>(PhoneMenu::new, FeatureFlags.VANILLA_FEATURES));

    static Identifier id(String path) { return Identifier.of("fyevulphone", path); }

    private static Item register(String path, Item item) {
        return Registry.register(Registries.ITEM, id(path), item);
    }

    @Override public void onInitialize() {
        for (int i = 0; i < MODELS.length; i++) {
            PHONES.add(register(MODELS[i], new PhoneItem(new Item.Settings().maxCount(1), i)));
        }
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulphone"))
            .icon(() -> new ItemStack(PHONES.get(PHONES.size() - 1)))
            .entries((context, entries) -> {
                PHONES.forEach(entries::add);
                entries.add(SIM);
            })
            .build());
    }
}
