package oil.fyevul;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.gen.GenerationStep;

public final class Oil implements ModInitializer {
    static Identifier id(String path) { return Identifier.of("fyevuloil", path); }

    private static <T extends Block> T block(String name, T block) {
        return Registry.register(Registries.BLOCK, id(name), block);
    }

    private static <T extends Item> T item(String name, T item) {
        return Registry.register(Registries.ITEM, id(name), item);
    }

    private static <T extends Block> T placed(String name, T block) {
        item(name, new BlockItem(block(name, block), new Item.Settings()));
        return block;
    }

    private static <T extends BlockEntity> BlockEntityType<T> entity(String name,
            BlockEntityType.BlockEntityFactory<T> factory, Block... blocks) {
        return Registry.register(Registries.BLOCK_ENTITY_TYPE, id(name),
            BlockEntityType.Builder.create(factory, blocks).build(null));
    }

    private static AbstractBlock.Settings metal() {
        return AbstractBlock.Settings.create().strength(2.0f).nonOpaque();
    }

    static final Block OIL_SAND = placed("oil_sand", new Block(AbstractBlock.Settings.create().strength(1.5f)));
    /** Трубы по номеру жидкости: PIPES[Fluid.ordinal() - 1]. */
    static final Pipes.PipeBlock[] PIPES = new Pipes.PipeBlock[6];
    static {
        for (int i = 0; i < 6; i++) {
            Fluid fluid = Fluid.values()[i + 1];
            String name = fluid == Fluid.OIL ? "pipe" : "pipe_" + fluid.name().toLowerCase(java.util.Locale.ROOT);
            PIPES[i] = placed(name, new Pipes.PipeBlock(metal(), fluid));
        }
    }
    static final Block PART = block("part", new Big.Part(metal().dropsNothing()));
    static final Big.Core WELL = placed("well", new Big.Core(metal(), Big.WELL));
    static final Big.Core TANK = placed("tank", new Big.Core(metal(), Big.TANK));
    static final ChimneyBlock CHIMNEY = placed("chimney", new ChimneyBlock(metal()));
    static final Big.Core[] MACHINES = new Big.Core[5];
    static {
        String[] names = {"asphalt_unit", "diesel_unit", "kerosene_unit", "fuel_unit", "bitumen_unit"};
        for (int i = 0; i < 5; i++) MACHINES[i] = placed(names[i], new Big.Core(metal(), Big.MACHINE + i));
    }
    static final Big.Core RUBBER_UNIT = placed("rubber_unit", new Big.Core(metal(), Big.MACHINE + 5));
    static final Item RUBBER = item("rubber", new Item(new Item.Settings()));
    static final Fuel.Barrel DIESEL_BARREL = placed("barrel_diesel", new Fuel.Barrel(metal(), Fluid.DIESEL));
    static final Fuel.Barrel FUEL_BARREL = placed("barrel_fuel", new Fuel.Barrel(metal(), Fluid.FUEL));
    static final Fuel.BarrelPart DIESEL_BARREL_PART =
        block("barrel_part_diesel", new Fuel.BarrelPart(metal().dropsNothing().pistonBehavior(net.minecraft.block.piston.PistonBehavior.BLOCK), Fluid.DIESEL));
    static final Fuel.BarrelPart FUEL_BARREL_PART =
        block("barrel_part_fuel", new Fuel.BarrelPart(metal().dropsNothing().pistonBehavior(net.minecraft.block.piston.PistonBehavior.BLOCK), Fluid.FUEL));
    static final Fuel.Column COLUMN = placed("fuel_column", new Fuel.Column(metal()));
    static final Item CANISTER = item("canister", new Fuel.Canister(new Item.Settings().maxCount(1)));
    static final Item HOSE = item("hose", new Fuel.Hose(new Item.Settings().maxCount(1)));
    static final Item NOZZLE = item("nozzle", new Fuel.Nozzle(new Item.Settings().maxCount(1)));
    static final BlockEntityType<Fuel.BarrelEntity> BARREL_ENTITY =
        entity("barrel", Fuel.BarrelEntity::new, DIESEL_BARREL, FUEL_BARREL);
    static final BlockEntityType<Fuel.ColumnEntity> COLUMN_ENTITY = entity("column", Fuel.ColumnEntity::new, COLUMN);
    static final Road ASPHALT = placed("asphalt", new Road(AbstractBlock.Settings.create().strength(1.5f)));
    static final Road ASPHALT_SLAB = placed("asphalt_slab", new Road.Slab(AbstractBlock.Settings.create().strength(1.5f).nonOpaque()));
    static final Item PAINT_CAN = item("paint_can", new Paint.Can(new Item.Settings().maxCount(1)));
    static final Item BRUSH = item("paint_brush", new Paint.Brush(new Item.Settings().maxCount(1)));
    static final Item SCANNER = item("scanner", new ScannerItem(new Item.Settings().maxCount(1)));
    static final Item REFINERY = item("refinery", new Refinery.RefineryItem(new Item.Settings().maxCount(1)));

    static final BlockEntityType<Big.WellEntity> WELL_ENTITY = entity("well", Big.WellEntity::new, WELL);
    static final BlockEntityType<Big.TankEntity> TANK_ENTITY = entity("tank", Big.TankEntity::new, TANK);
    static final BlockEntityType<MachineEntity> MACHINE_ENTITY =
        entity("machine", MachineEntity::new,
            MACHINES[0], MACHINES[1], MACHINES[2], MACHINES[3], MACHINES[4], RUBBER_UNIT);
    static final BlockEntityType<ChimneyBlock.ChimneyEntity> CHIMNEY_ENTITY =
        entity("chimney", ChimneyBlock.ChimneyEntity::new, CHIMNEY);
    static final ScreenHandlerType<MachineMenu> MENU = Registry.register(Registries.SCREEN_HANDLER,
        id("machine"), new ScreenHandlerType<>(MachineMenu::new, FeatureFlags.VANILLA_FEATURES));

    @Override public void onInitialize() {
        Registry.register(Registries.FEATURE, id("oil"), new Deposits.OilFeature());
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Feature.UNDERGROUND_ORES,
            RegistryKey.of(RegistryKeys.PLACED_FEATURE, id("oil")));
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevuloil"))
            .icon(() -> new ItemStack(WELL))
            .entries((context, entries) -> {
                entries.add(SCANNER);
                entries.add(WELL);
                for (Block pipe : PIPES) entries.add(pipe);
                for (Block machine : MACHINES) entries.add(machine);
                entries.add(RUBBER_UNIT);
                entries.add(RUBBER);
                entries.add(DIESEL_BARREL);
                entries.add(FUEL_BARREL);
                entries.add(CANISTER);
                entries.add(COLUMN);
                entries.add(HOSE);
                entries.add(TANK);
                entries.add(CHIMNEY);
                entries.add(REFINERY);
                entries.add(ASPHALT);
                entries.add(ASPHALT_SLAB);
                entries.add(PAINT_CAN);
                entries.add(BRUSH);
                entries.add(OIL_SAND);
            })
            .build());
        Hoses.register();
        ServerTickEvents.END_WORLD_TICK.register(Refinery::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Refinery.clear());
    }
}
