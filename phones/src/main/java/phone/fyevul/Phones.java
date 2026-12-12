package phone.fyevul;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.GlobalPos;

public final class Phones implements ModInitializer {
    /** Порядок важен: по номеру модели выбираются обои. */
    static final String[] MODELS = {"yablofon", "samfon", "huafon", "tehfon", "fyevulphon"};
    static final List<Item> PHONES = new ArrayList<>();
    static final Item SIM = register("sim_card", new Item(new Item.Settings().maxCount(16)));
    static final ScreenHandlerType<PhoneMenu> MENU = Registry.register(Registries.SCREEN_HANDLER,
        id("phone"), new ScreenHandlerType<>(PhoneMenu::new, FeatureFlags.VANILLA_FEATURES));

    static final Item CHARGER = register("charger", new Item(new Item.Settings().maxCount(16)));
    static final Item CABLE = register("cable", new Item(new Item.Settings().maxCount(16)));
    static final SocketBlock SOCKET = Registry.register(Registries.BLOCK, id("socket"),
        new SocketBlock(AbstractBlock.Settings.create().strength(1.0f).nonOpaque().noCollision()));
    static final Item SOCKET_ITEM = register("socket", new BlockItem(SOCKET, new Item.Settings()));
    static final BlockEntityType<SocketEntity> SOCKET_ENTITY = Registry.register(
        Registries.BLOCK_ENTITY_TYPE, id("socket"),
        BlockEntityType.Builder.create(SocketEntity::new, SOCKET).build(null));

    /** Телефон -> тик, когда розетка последний раз подавала ток. Только на сервере. */
    static final Map<UUID, Long> CHARGING = new HashMap<>();
    /** Игрок -> розетка, конец кабеля от которой он держит. Только на сервере. */
    static final Map<UUID, GlobalPos> PENDING = new HashMap<>();

    static Identifier id(String path) { return Identifier.of("fyevulphone", path); }

    private static Item register(String path, Item item) {
        return Registry.register(Registries.ITEM, id(path), item);
    }

    @Override public void onInitialize() {
        for (int i = 0; i < MODELS.length; i++) {
            PHONES.add(register(MODELS[i], new PhoneItem(new Item.Settings().maxCount(1), i)));
        }
        Towers.register();
        Calls.register();
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulphone"))
            .icon(() -> new ItemStack(PHONES.get(PHONES.size() - 1)))
            .entries((context, entries) -> {
                PHONES.forEach(entries::add);
                entries.add(SIM);
                entries.add(SOCKET_ITEM);
                entries.add(CHARGER);
                entries.add(CABLE);
                for (Item tower : Towers.ITEMS) entries.add(tower);
            })
            .build());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            CHARGING.clear();
            PENDING.clear();
        });
    }
}
