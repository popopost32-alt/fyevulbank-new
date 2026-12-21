package rail.fyevul;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.item.BlockItem;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.math.BlockPos;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

public final class Rail implements ModInitializer {
    static Identifier id(String path) { return Identifier.of("fyevulrail", path); }

    static final EntityType<TrackEntity> TRACK_TYPE = Registry.register(Registries.ENTITY_TYPE, id("track"),
        EntityType.Builder.<TrackEntity>create(TrackEntity::new, SpawnGroup.MISC).dimensions(0.5f, 0.5f)
            .maxTrackingRange(12).trackingTickInterval(20).makeFireImmune().build("track"));

    /** Невидимое твёрдое основание под путём: по нему ходят и ездят, на нём не строят. */
    static final Block BED = Registry.register(Registries.BLOCK, id("bed"), new BedBlock(
        AbstractBlock.Settings.create().strength(-1.0f, 3600000.0f).dropsNothing().nonOpaque()
            .sounds(BlockSoundGroup.GRAVEL).allowsSpawning((state, world, pos, type) -> false)));

    static final Item LAYER = Registry.register(Registries.ITEM, id("layer"), new LayerItem(new Item.Settings().maxCount(1)));
    static final Item WRENCH = Registry.register(Registries.ITEM, id("wrench"), new WrenchItem(new Item.Settings().maxCount(1)));

    // ---- поезда: детали и готовые составы ----
    static final Item BOGIE = Registry.register(Registries.ITEM, id("bogie"), new TrainParts.Part(new Item.Settings().maxCount(16)));
    static final Item TRAIN_BODY = Registry.register(Registries.ITEM, id("train_body"), new TrainParts.Part(new Item.Settings().maxCount(1)));
    static final Item POWER_UNIT = Registry.register(Registries.ITEM, id("power_unit"), new TrainParts.Part(new Item.Settings().maxCount(1)));
    static final Item TRAIN = Registry.register(Registries.ITEM, id("train"), new Rolling.TrainItem(new Item.Settings().maxCount(1)));
    static final Item PAINT = Registry.register(Registries.ITEM, id("paint"), new Rolling.PaintKit(new Item.Settings().maxCount(1)));
    static final EntityType<TrainEntity> TRAIN_TYPE = Registry.register(Registries.ENTITY_TYPE, id("train"),
        EntityType.Builder.<TrainEntity>create(TrainEntity::new, SpawnGroup.MISC).dimensions(2.8f, 3.6f)
            .maxTrackingRange(10).trackingTickInterval(10).makeFireImmune().build("train"));

    static final EntityType<SeatEntity> SEAT_TYPE = Registry.register(Registries.ENTITY_TYPE, id("seat"),
        EntityType.Builder.<SeatEntity>create(SeatEntity::new, SpawnGroup.MISC).dimensions(0.2f, 0.2f)
            .maxTrackingRange(10).trackingTickInterval(2).disableSaving().makeFireImmune().build("seat"));

    // ---- цеха поездов ----
    private static TrainStation.Core core(TrainStation.Kind kind) {
        return Registry.register(Registries.BLOCK, id(kind.id), new TrainStation.Core(kind,
            AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(-1, 3600000).dropsNothing()
                .luminance(state -> state.get(TrainStation.LIT) ? 12 : 0)));
    }

    static final TrainStation.Core BOGIE_SHOP = core(TrainStation.Kind.BOGIE);
    static final TrainStation.Core BODY_SHOP = core(TrainStation.Kind.BODY);
    static final TrainStation.Core POWER_SHOP = core(TrainStation.Kind.POWER);
    static final TrainStation.Core ASSEMBLY_HALL = core(TrainStation.Kind.ASSEMBLY);
    static final BlockEntityType<TrainStation.Entity> STATION_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
        id("station"), BlockEntityType.Builder.create(TrainStation.Entity::new, BOGIE_SHOP, BODY_SHOP, POWER_SHOP,
            ASSEMBLY_HALL).build(null));
    static final Map<TrainStation.Kind, ScreenHandlerType<TrainStation.Menu>> MENUS = new EnumMap<>(TrainStation.Kind.class);
    static {
        for (TrainStation.Kind kind : TrainStation.Kind.values()) {
            MENUS.put(kind, Registry.register(Registries.SCREEN_HANDLER, id(kind.id), new ScreenHandlerType<>(
                (syncId, inventory) -> new TrainStation.Menu(syncId, inventory, kind), FeatureFlags.VANILLA_FEATURES)));
        }
    }

    private static Item build(TrainStation.Core core) {
        return Registry.register(Registries.ITEM, id(core.kind.id), new TrainStation.BuildItem(core, new Item.Settings().maxCount(1)));
    }

    static final Item BOGIE_SHOP_ITEM = build(BOGIE_SHOP);
    static final Item BODY_SHOP_ITEM = build(BODY_SHOP);
    static final Item POWER_SHOP_ITEM = build(POWER_SHOP);
    static final Item ASSEMBLY_ITEM = build(ASSEMBLY_HALL);

    static void say(PlayerEntity player, String text) { player.sendMessage(Text.literal(text), true); }

    static String heading(double yaw) {
        double deg = Math.toDegrees(TrackGeo.wrap(yaw));
        if (deg < 0) deg += 360;
        String[] names = {"юг", "юго-запад", "запад", "северо-запад", "север", "северо-восток", "восток", "юго-восток"};
        return names[(int) Math.round(deg / 45.0) % 8];
    }

    /** Путеукладчик: первый клик — начало, второй — конец участка. */
    static final class LayerItem extends Item {
        LayerItem(Settings settings) { super(settings); }

        private static NbtCompound data(ItemStack stack) {
            return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
        }

        private static void put(ItemStack stack, NbtCompound nbt) {
            if (nbt.isEmpty()) stack.remove(DataComponentTypes.CUSTOM_DATA);
            else stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
        }

        private static void store(ItemStack stack, Tracks.Point p) {
            NbtCompound n = new NbtCompound();
            n.putDouble("x", p.x());
            n.putDouble("y", p.y());
            n.putDouble("z", p.z());
            n.putDouble("yaw", p.yaw());
            n.putBoolean("node", p.node());
            if (p.splitSeg() != null) {
                n.putUuid("seg", p.splitSeg().getUuid());
                n.putDouble("s", p.splitAt());
            }
            put(stack, n);
        }

        @Override public ActionResult useOnBlock(ItemUsageContext ctx) {
            World world = ctx.getWorld();
            PlayerEntity player = ctx.getPlayer();
            if (world.isClient || player == null || !(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
            ItemStack stack = ctx.getStack();
            NbtCompound d = data(stack);
            if (player.isSneaking()) {
                if (d.contains("x")) put(stack, new NbtCompound());
                say(player, "Укладка отменена");
                return ActionResult.SUCCESS;
            }
            if (ctx.getSide() != Direction.UP) {
                say(player, "§eКликай по верхней грани блока");
                return ActionResult.FAIL;
            }
            double x = ctx.getBlockPos().getX() + 0.5, z = ctx.getBlockPos().getZ() + 0.5, y = ctx.getHitPos().y;
            if (world.getBlockState(ctx.getBlockPos()).isOf(BED)) y -= Tracks.SURFACE; // клик по основанию пути
            if (!d.contains("x")) {
                Tracks.Point p = Tracks.snapStart(sw, x, y, z, player.getYaw());
                store(stack, p);
                say(player, "Начало" + (p.node() ? " на пути" : "") + ", курс: " + heading(p.yaw())
                    + ". Теперь кликни конец участка (присядь и клик — отмена)");
                return ActionResult.SUCCESS;
            }
            Tracks.Point p = pending(sw, d);
            Tracks.Result r = Tracks.build(sw, p, x, y, z);
            if (!r.ok()) {
                say(player, "§c" + r.message());
                return ActionResult.FAIL;
            }
            if (r.next() != null) store(stack, r.next());
            else put(stack, new NbtCompound());
            say(player, "§a" + r.message() + (r.next() != null ? ". Можно продолжать" : ""));
            return ActionResult.SUCCESS;
        }

        private static Tracks.Point pending(ServerWorld sw, NbtCompound d) {
            TrackEntity seg = null;
            if (d.containsUuid("seg") && sw.getEntity(d.getUuid("seg")) instanceof TrackEntity t) seg = t;
            return new Tracks.Point(d.getDouble("x"), d.getDouble("y"), d.getDouble("z"), d.getDouble("yaw"),
                d.getBoolean("node"), seg, d.getDouble("s"));
        }

        @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient && player.isSneaking() && data(stack).contains("x")) {
                put(stack, new NbtCompound());
                say(player, "Укладка отменена");
            }
            return TypedActionResult.pass(stack);
        }

        @Override public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
            if (!selected || !(world instanceof ServerWorld sw) || world.getTime() % 8 != 0) return;
            NbtCompound d = data(stack);
            if (!d.contains("x")) return;
            double x = d.getDouble("x"), y = d.getDouble("y") + 0.3, z = d.getDouble("z"), yaw = d.getDouble("yaw");
            sw.spawnParticles(ParticleTypes.END_ROD, x, y, z, 2, 0.1, 0.2, 0.1, 0.0);
            for (int i = 1; i <= 3; i++) {
                sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, x + TrackGeo.dx(yaw) * i * 0.7, y,
                    z + TrackGeo.dz(yaw) * i * 0.7, 1, 0.02, 0.02, 0.02, 0.0);
            }
        }

        @Override public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.literal("§7Клик по верху блока: начало, потом конец участка"));
            tooltip.add(Text.literal("§7Клик по концу или середине пути — развилка со стрелкой"));
            tooltip.add(Text.literal("§7Присесть + клик — отмена"));
        }
    }

    /** Путейский ключ: переключает стрелки, с приседанием убирает участок. */
    static final class WrenchItem extends Item {
        WrenchItem(Settings settings) { super(settings); }

        @Override public ActionResult useOnBlock(ItemUsageContext ctx) {
            World world = ctx.getWorld();
            PlayerEntity player = ctx.getPlayer();
            if (world.isClient || player == null) return ActionResult.SUCCESS;
            double x = ctx.getHitPos().x, y = ctx.getHitPos().y, z = ctx.getHitPos().z;
            if (player.isSneaking()) {
                say(player, Tracks.removeNear(world, x, y, z) ? "§aУчасток пути убран" : "§eРядом нет пути");
                return ActionResult.SUCCESS;
            }
            String text = Tracks.toggleNear(world, x, y, z);
            say(player, text != null ? "§a" + text : "§eРядом нет стрелки");
            return ActionResult.SUCCESS;
        }

        @Override public void appendTooltip(ItemStack stack, Item.TooltipContext context, List<Text> tooltip, TooltipType type) {
            tooltip.add(Text.literal("§7Клик у развилки — переключить стрелку"));
            tooltip.add(Text.literal("§7Присесть + клик по пути — убрать участок"));
        }
    }

    @Override public void onInitialize() {
        Rolling.register();
        // участок убрали командой или иначе — основание уходит вместе с ним (выгрузка чанка не в счёт)
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof TrackEntity t && t.getRemovalReason() != null && t.getRemovalReason().shouldDestroy()) {
                Tracks.unsync(world, t, Tracks.cells(t));
            }
        });
        // на путь и на его основание блоки не ставятся
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player.getStackInHand(hand).getItem() instanceof BlockItem)) return ActionResult.PASS;
            BlockPos clicked = hit.getBlockPos();
            BlockState cs = world.getBlockState(clicked);
            BlockPos target = cs.isReplaceable() ? clicked : clicked.offset(hit.getSide());
            if (world.getBlockState(target).isOf(BED) || world.getBlockState(target.down()).isOf(BED)) {
                if (!world.isClient) say(player, "§eНа пути блоки ставить нельзя");
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });
        // основание не ломается руками, даже в творческом режиме: путь убирают ключом
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> {
            if (!state.isOf(BED)) return true;
            if (!world.isClient) say(player, "§eПуть убирают путейским ключом (присесть + клик)");
            return false;
        });
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulrail"))
            .icon(() -> new ItemStack(LAYER))
            .entries((context, entries) -> {
                entries.add(LAYER);
                entries.add(WRENCH);
                entries.add(PAINT);
                entries.add(BOGIE_SHOP_ITEM);
                entries.add(BODY_SHOP_ITEM);
                entries.add(POWER_SHOP_ITEM);
                entries.add(ASSEMBLY_ITEM);
                for (int kind = 0; kind < 2; kind++) entries.add(TrainParts.bogie(kind, "steel"));
                for (TrainModels.Power power : TrainModels.Power.values()) {
                    if (power != TrainModels.Power.NONE) entries.add(TrainParts.power(power));
                }
                for (TrainModels.Model model : TrainModels.MODELS) entries.add(TrainParts.body(model, "steel"));
                for (TrainModels.Model model : TrainModels.MODELS) {
                    entries.add(TrainParts.train(model, "steel", UUID.nameUUIDFromBytes(("sample-" + model.id()).getBytes())));
                }
            })
            .build());
    }
}
