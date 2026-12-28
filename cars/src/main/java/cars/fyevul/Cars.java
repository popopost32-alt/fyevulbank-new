package cars.fyevul;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.AbstractBlock;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.item.BlockItem;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class Cars implements ModInitializer {
    static Identifier id(String path) { return Identifier.of("fyevulcars", path); }

    private static Item item(String name, Item item) { return Registry.register(Registries.ITEM, id(name), item); }

    static final Item WHEEL = item("wheel", new Parts.Part(new Item.Settings().maxCount(16)));
    static final Item BODY = item("car_body", new Parts.Part(new Item.Settings().maxCount(1)));
    static final Item TRAILER = item("trailer", new TrailerItem(new Item.Settings().maxCount(1)));
    static final Item ENGINE = item("engine", new Parts.Part(new Item.Settings().maxCount(1)));
    static final Item CAR = item("car", new CarItem(new Item.Settings().maxCount(1)));
    /** Ключи зажигания: по одному на модель. */
    static final Map<String, Item> KEYS = new LinkedHashMap<>();
    static {
        for (Models.Model model : Models.MODELS) {
            KEYS.put(model.id(), item("key_" + model.id(), new Parts.Part(new Item.Settings().maxCount(1))));
        }
    }

    static boolean isKey(ItemStack stack) { return !stack.isEmpty() && KEYS.containsValue(stack.getItem()); }

    /** Канистра или пистолет колонки из ФьевулНефти. */
    static boolean isFuelHolder(ItemStack stack) {
        return !stack.isEmpty() && (stack.isOf(Parts.item("fyevuloil", "canister"))
            || stack.isOf(Parts.item("fyevuloil", "nozzle")));
    }

    static final EntityType<CarEntity> CAR_TYPE = Registry.register(Registries.ENTITY_TYPE, id("car"),
        EntityType.Builder.<CarEntity>create(CarEntity::new, SpawnGroup.MISC).dimensions(1.4f, 2.0f)
            .maxTrackingRange(10).trackingTickInterval(1).build("car"));
    static final EntityType<CarEntity> TRUCK_TYPE = Registry.register(Registries.ENTITY_TYPE, id("truck"),
        EntityType.Builder.<CarEntity>create(CarEntity::new, SpawnGroup.MISC).dimensions(1.4f, 2.0f)
            .maxTrackingRange(10).trackingTickInterval(1).build("truck"));

    static final EntityType<TrailerEntity> TRAILER_TYPE = Registry.register(Registries.ENTITY_TYPE, id("trailer"),
        EntityType.Builder.<TrailerEntity>create(TrailerEntity::new, SpawnGroup.MISC).dimensions(1.4f, 2.0f)
            .maxTrackingRange(10).trackingTickInterval(2).build("trailer"));

    /** Команда с клавиши водителя. */
    record Command(int cmd) implements CustomPayload {
        static final Id<Command> ID = new Id<>(id("command"));
        static final PacketCodec<RegistryByteBuf, Command> CODEC =
            PacketCodec.tuple(PacketCodecs.VAR_INT, Command::cmd, Command::new);
        @Override public Id<Command> getId() { return ID; }
    }

    private static Station.Core core(Station.Kind kind) {
        return Registry.register(Registries.BLOCK, id(kind.id), new Station.Core(kind,
            AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(-1, 3600000).dropsNothing()
                .luminance(state -> state.get(Station.LIT) ? 12 : 0)));
    }

    static final Block CONVEYOR = Registry.register(Registries.BLOCK, id("conveyor"), new Conveyor(
        AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(1.0f).nonOpaque().sounds(BlockSoundGroup.METAL)));
    static final Item CONVEYOR_ITEM = item("conveyor", new BlockItem(CONVEYOR, new Item.Settings()));

    static final Station.Core WHEEL_SHOP = core(Station.Kind.WHEEL);
    static final Station.Core BODY_SHOP = core(Station.Kind.BODY);
    static final Station.Core TRAILER_SHOP = core(Station.Kind.TRAILER);
    static final Station.Core ENGINE_SHOP = core(Station.Kind.ENGINE);
    static final Station.Core ASSEMBLY_HALL = core(Station.Kind.ASSEMBLY);
    static final BlockEntityType<Station.Entity> STATION_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
        id("station"), BlockEntityType.Builder.create(Station.Entity::new, WHEEL_SHOP, BODY_SHOP, TRAILER_SHOP,
            ENGINE_SHOP, ASSEMBLY_HALL).build(null));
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
    static final Item ENGINE_SHOP_ITEM = build(ENGINE_SHOP);
    static final Item ASSEMBLY_ITEM = build(ASSEMBLY_HALL);

    @Override public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Command.ID, Command.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Command.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            if (player.getVehicle() instanceof CarEntity car) car.command(player, payload.cmd());
        });
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulcars"))
            .icon(() -> new ItemStack(CAR))
            .entries((context, entries) -> {
                entries.add(CONVEYOR_ITEM);
                entries.add(WHEEL_SHOP_ITEM);
                entries.add(BODY_SHOP_ITEM);
                entries.add(TRAILER_SHOP_ITEM);
                entries.add(ENGINE_SHOP_ITEM);
                entries.add(ASSEMBLY_ITEM);
                for (int size = 0; size < 2; size++) entries.add(Parts.wheel(size, "steel"));
                for (Models.Model model : Models.MODELS) entries.add(Parts.body(model, "steel"));
                for (Models.Trailer trailer : Models.TRAILERS) entries.add(Parts.trailer(trailer, "steel"));
                for (int kind = 0; kind < 2; kind++) entries.add(Parts.engine(kind));
                for (Models.Model model : Models.MODELS) {
                    UUID id = UUID.nameUUIDFromBytes(("sample-" + model.id()).getBytes());
                    entries.add(Parts.car(model, model.truck() ? Models.TRAILERS.get(0) : null, "steel", id, model.tank()));
                    entries.add(Parts.key(model, id));
                }
            })
            .build());
    }
}
