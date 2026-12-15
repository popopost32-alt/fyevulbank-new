package cars.fyevul;

import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class Cars implements ModInitializer {
    static Identifier id(String path) { return Identifier.of("fyevulcars", path); }

    private static Item item(String name, Item item) { return Registry.register(Registries.ITEM, id(name), item); }

    static final Item WHEEL = item("wheel", new Parts.Part(new Item.Settings().maxCount(16)));
    static final Item BODY = item("car_body", new Parts.Part(new Item.Settings().maxCount(1)));
    static final Item TRAILER = item("trailer", new Parts.Part(new Item.Settings().maxCount(1)));
    static final Item CAR = item("car", new Parts.Part(new Item.Settings().maxCount(1)));

    private static Station.Core core(Station.Kind kind) {
        return Registry.register(Registries.BLOCK, id(kind.id), new Station.Core(kind,
            AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(-1, 3600000).dropsNothing()
                .luminance(state -> state.get(Station.LIT) ? 12 : 0)));
    }

    static final Station.Core WHEEL_SHOP = core(Station.Kind.WHEEL);
    static final Station.Core BODY_SHOP = core(Station.Kind.BODY);
    static final Station.Core TRAILER_SHOP = core(Station.Kind.TRAILER);
    static final Station.Core ASSEMBLY_HALL = core(Station.Kind.ASSEMBLY);
    static final BlockEntityType<Station.Entity> STATION_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
        id("station"), BlockEntityType.Builder.create(Station.Entity::new, WHEEL_SHOP, BODY_SHOP, TRAILER_SHOP,
            ASSEMBLY_HALL).build(null));
    static final Map<Station.Kind, ScreenHandlerType<Station.Menu>> MENUS = new EnumMap<>(Station.Kind.class);
    static {
        for (Station.Kind kind : Station.Kind.values()) {
            MENUS.put(kind, Registry.register(Registries.SCREEN_HANDLER, id(kind.id), new ScreenHandlerType<>(
                (syncId, inventory) -> new Station.Menu(syncId, inventory, kind), FeatureFlags.VANILLA_FEATURES)));
        }
    }

    private static Item build(Station.Core core) {
        return item(core.kind.id, new Station.BuildItem(core, new Item.Settings().maxCount(1)));
    }

    static final Item WHEEL_SHOP_ITEM = build(WHEEL_SHOP);
    static final Item BODY_SHOP_ITEM = build(BODY_SHOP);
    static final Item TRAILER_SHOP_ITEM = build(TRAILER_SHOP);
    static final Item ASSEMBLY_ITEM = build(ASSEMBLY_HALL);

    @Override public void onInitialize() {
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulcars"))
            .icon(() -> new ItemStack(CAR))
            .entries((context, entries) -> {
                entries.add(WHEEL_SHOP_ITEM);
                entries.add(BODY_SHOP_ITEM);
                entries.add(TRAILER_SHOP_ITEM);
                entries.add(ASSEMBLY_ITEM);
                for (int size = 0; size < 2; size++) entries.add(Parts.wheel(size, "steel"));
                for (Models.Model model : Models.MODELS) entries.add(Parts.body(model, "steel"));
                for (Models.Trailer trailer : Models.TRAILERS) entries.add(Parts.trailer(trailer, "steel"));
                for (Models.Model model : Models.MODELS) {
                    entries.add(Parts.car(model, model.truck() ? Models.TRAILERS.get(0) : null, "steel"));
                }
            })
            .build());
    }
}
