package pass.fyevul;

import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.Hand;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import java.util.List;
import java.util.UUID;
import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class Pass implements ModInitializer {
    static Identifier id(String path) { return Identifier.of("fyevulpass", path); }

    /** Клиент подставляет сюда открытие окон (на сервере остаётся пустым). */
    public static Consumer<BlockPos> openMayor;
    public static Consumer<ItemStack> openPassport;

    static final Block MAYOR = Registry.register(Registries.BLOCK, id("mayor"), new Mayor(
        AbstractBlock.Settings.copy(Blocks.OAK_PLANKS).strength(5.0f, 1200).nonOpaque().sounds(BlockSoundGroup.WOOD)));
    static final Item MAYOR_ITEM = Registry.register(Registries.ITEM, id("mayor"), new BlockItem(MAYOR, new Item.Settings()));
    static final Item PASSPORT = Registry.register(Registries.ITEM, id("passport"),
        new PassportItem(new Item.Settings().maxCount(1)));

    /** Заявка из окна мэрии: имя, возраст, пол. */
    record Apply(BlockPos pos, String name, int age, boolean female) implements CustomPayload {
        static final Id<Apply> ID = new Id<>(id("apply"));
        static final PacketCodec<RegistryByteBuf, Apply> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, Apply::pos, PacketCodecs.STRING, Apply::name,
            PacketCodecs.VAR_INT, Apply::age, PacketCodecs.BOOL, Apply::female, Apply::new);
        @Override public Id<Apply> getId() { return ID; }
    }

    /** Ответ мэрии клиенту. */
    record Result(boolean ok, String message) implements CustomPayload {
        static final Id<Result> ID = new Id<>(id("result"));
        static final PacketCodec<RegistryByteBuf, Result> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOL, Result::ok, PacketCodecs.STRING, Result::message, Result::new);
        @Override public Id<Result> getId() { return ID; }
    }

    /** Книжка-паспорт: правый клик открывает страницы. */
    static final class PassportItem extends Item {
        PassportItem(Settings settings) { super(settings); }

        @Override public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
            ItemStack stack = player.getStackInHand(hand);
            if (world.isClient && openPassport != null) openPassport.accept(stack);
            return TypedActionResult.success(stack, world.isClient);
        }

        @Override public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip,
                TooltipType type) {
            NbtCompound data = Docs.data(stack);
            if (!data.contains("name")) {
                tooltip.add(Text.literal("§7Пустой бланк"));
                return;
            }
            tooltip.add(Text.literal("§7" + data.getString("name")));
            tooltip.add(Text.literal("§8№ " + data.getString("number")));
        }
    }

    static ItemStack passportStack(NbtCompound data) {
        ItemStack stack = new ItemStack(PASSPORT);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data.copy()));
        stack.set(DataComponentTypes.ITEM_NAME, Text.literal("Паспорт гражданина Фьевулстана"));
        return stack;
    }

    private static boolean holdsPassport(ServerPlayerEntity player, String owner) {
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isOf(PASSPORT) && Docs.data(stack).getString("owner").equals(owner)) return true;
        }
        return false;
    }

    private static void reply(ServerPlayerEntity player, boolean ok, String message) {
        ServerPlayNetworking.send(player, new Result(ok, message));
    }

    static void apply(ServerPlayerEntity player, Apply request) {
        BlockPos pos = request.pos();
        if (player.squaredDistanceTo(Vec3d.ofCenter(pos)) > 64 || !player.getServerWorld().getBlockState(pos).isOf(MAYOR)) {
            reply(player, false, "Подойдите к столу в мэрии");
            return;
        }
        PassState state = PassState.get(player.getServer());
        UUID uuid = player.getUuid();
        NbtCompound existing = state.docs.get(uuid);
        if (existing != null) {
            if (holdsPassport(player, uuid.toString())) {
                reply(player, false, "Ваш паспорт уже у вас");
                return;
            }
            give(player, passportStack(existing));
            reply(player, true, "Паспорт утерян? Выдан дубликат: " + existing.getString("number"));
            return;
        }
        String name = Docs.cleanName(request.name());
        String error = Docs.validate(name, request.age());
        if (error != null) {
            reply(player, false, error);
            return;
        }
        state.serial++;
        long day = player.getServerWorld().getTimeOfDay() / 24000;
        NbtCompound data = Docs.create(uuid, name, request.age(), request.female(), state.serial, day);
        state.docs.put(uuid, data);
        state.markDirty();
        give(player, passportStack(data));
        reply(player, true, "Добро пожаловать, " + name + "! Паспорт " + data.getString("number") + " выдан");
    }

    private static void give(ServerPlayerEntity player, ItemStack stack) {
        if (!player.getInventory().insertStack(stack)) player.dropItem(stack, false);
    }

    @Override public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Apply.ID, Apply.CODEC);
        PayloadTypeRegistry.playS2C().register(Result.ID, Result.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Apply.ID, (payload, context) -> apply(context.player(), payload));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(literal("passport").requires(source -> source.hasPermissionLevel(2))
                .then(literal("reset").then(argument("player", EntityArgumentType.player()).executes(context -> {
                    ServerPlayerEntity target = EntityArgumentType.getPlayer(context, "player");
                    PassState state = PassState.get(context.getSource().getServer());
                    boolean had = state.docs.remove(target.getUuid()) != null;
                    state.markDirty();
                    context.getSource().sendFeedback(() -> Text.literal(had
                        ? "Запись о гражданине " + target.getName().getString() + " стёрта, можно оформить заново"
                        : "У игрока нет паспорта"), true);
                    return had ? 1 : 0;
                })))));
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
            .displayName(Text.translatable("itemGroup.fyevulpass"))
            .icon(() -> new ItemStack(PASSPORT))
            .entries((context, entries) -> entries.add(MAYOR_ITEM))
            .build());
    }
}
