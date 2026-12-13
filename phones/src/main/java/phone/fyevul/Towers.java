package phone.fyevul;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

/** Вышки связи: один блок-основание сам достраивает всю конструкцию. */
final class Towers {
    private Towers() {}

    static final String[] NAMES = {"antenna", "city_tower", "road_tower"};
    static final int[] RANGE = {500, 1000, 2000};

    private static AbstractBlock.Settings settings() {
        return AbstractBlock.Settings.create().strength(2f).nonOpaque();
    }

    private static <T extends Block> T block(String name, T block) {
        return Registry.register(Registries.BLOCK, Phones.id(name), block);
    }

    static final Part RED = block("post_red", new Part(settings(), Block.createCuboidShape(3, 0, 3, 13, 16, 13)));
    static final Part WHITE = block("post_white", new Part(settings(), Block.createCuboidShape(5, 0, 5, 11, 16, 11)));
    static final Beam BEAM = block("beam", new Beam(settings()));
    static final Part PANEL = block("panel", new Part(settings(), Block.createCuboidShape(3, 0, 3, 13, 16, 13)));
    static final Core[] CORES = new Core[3];
    static final Item[] ITEMS = new Item[3];

    static void register() {
        for (int kind = 0; kind < 3; kind++) {
            CORES[kind] = block(NAMES[kind], new Core(settings(), kind));
            ITEMS[kind] = Registry.register(Registries.ITEM, Phones.id(NAMES[kind]),
                new BlockItem(CORES[kind], new Item.Settings()));
        }
        entity = Registry.register(Registries.BLOCK_ENTITY_TYPE, Phones.id("tower"),
            BlockEntityType.Builder.create(TowerEntity::new, CORES).build(null));
        // старым вышкам блок-сущность создаётся при загрузке чанка, до отправки игрокам
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            String dimension = world.getRegistryKey().getValue().toString();
            for (Entry tower : TowerList.get(world.getServer()).towers) {
                if (tower.dimension().equals(dimension) && chunk.getPos().equals(new ChunkPos(tower.pos()))) {
                    chunk.getBlockEntity(tower.pos(), WorldChunk.CreationType.IMMEDIATE);
                }
            }
        });
    }

    /** Невидимые клетки, за которые держится вышка. Саму форму рисует TowerRenderer. */
    static Map<BlockPos, BlockState> layout(int kind) {
        Map<BlockPos, BlockState> cells = new LinkedHashMap<>();
        int height = kind == 0 ? 5 : kind == 1 ? 20 : 30;
        for (int y = 1; y < height; y++) put(cells, 0, y, 0);
        if (kind == 2) { // опоры трассовой вышки, чтобы сквозь них нельзя было пройти
            for (int y = 0; y < 25; y++) {
                int r = y < 12 ? 2 : 1;
                for (int x : new int[] {-r, r}) for (int z : new int[] {-r, r}) put(cells, x, y, z);
            }
        }
        return cells;
    }

    private static void put(Map<BlockPos, BlockState> cells, int x, int y, int z) {
        cells.put(new BlockPos(x, y, z), RED.getDefaultState());
    }

    static BlockEntityType<TowerEntity> entity;

    /** Перестраивает вышку, поставленную прежней версией мода: убирает старые балки. */
    private static void rebuild(World world, BlockPos base, int kind) {
        Map<BlockPos, BlockState> cells = layout(kind);
        int r = kind == 0 ? 0 : kind == 1 ? 1 : 2, height = kind == 0 ? 5 : kind == 1 ? 20 : 30;
        dismantling = true;
        for (BlockPos at : BlockPos.iterate(base.add(-r, 0, -r), base.add(r, height - 1, r))) {
            BlockPos offset = at.subtract(base);
            boolean old = world.getBlockState(at).getBlock() instanceof Part;
            BlockState wanted = cells.get(offset);
            if (wanted == null) {
                if (old) world.removeBlock(at, false);
            } else if (old || world.getBlockState(at).isReplaceable()) {
                world.setBlockState(at, wanted, Block.NOTIFY_LISTENERS);
            }
        }
        dismantling = false;
    }

    static final class TowerEntity extends BlockEntity {
        private boolean built;

        TowerEntity(BlockPos pos, BlockState state) {
            super(entity, pos, state);
        }

        private void tick() {
            if (built || !(getCachedState().getBlock() instanceof Core core)) return;
            built = true;
            rebuild(world, pos, core.kind);
            markDirty();
        }

        @Override protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.writeNbt(nbt, registries);
            nbt.putBoolean("built2", built);
        }

        @Override protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            super.readNbt(nbt, registries);
            built = nbt.getBoolean("built2");
        }
    }

    private static boolean dismantling; // чтобы снос не вызывал сам себя

    private static void dismantle(World world, BlockPos base, int kind, boolean drop) {
        if (world.isClient || dismantling) return;
        dismantling = true;
        for (Map.Entry<BlockPos, BlockState> cell : layout(kind).entrySet()) {
            BlockPos at = base.add(cell.getKey());
            if (world.getBlockState(at).isOf(cell.getValue().getBlock())) world.removeBlock(at, false);
        }
        world.removeBlock(base, false);
        dismantling = false;
        TowerList.get(world.getServer()).remove(world, base);
        if (drop) Block.dropStack(world, base, new ItemStack(ITEMS[kind]));
    }

    /** Ломают любую деталь — разбирается вся вышка. */
    private static void dismantleFrom(World world, BlockPos part, boolean drop) {
        if (world.isClient || dismantling) return;
        for (int dy = 0; dy < 30; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos base = part.add(-dx, -dy, -dz);
                    if (world.getBlockState(base).getBlock() instanceof Core core
                        && layout(core.kind).containsKey(new BlockPos(dx, dy, dz))) {
                        dismantle(world, base, core.kind, drop);
                        return;
                    }
                }
            }
        }
    }

    /** Сила связи в палочках от 0 до 4. */
    static int signal(ServerWorld world, BlockPos at) {
        int best = 0;
        String dimension = world.getRegistryKey().getValue().toString();
        for (Entry tower : TowerList.get(world.getServer()).towers) {
            if (!tower.dimension.equals(dimension)) continue;
            double dx = tower.pos.getX() - at.getX(), dz = tower.pos.getZ() - at.getZ();
            double part = Math.sqrt(dx * dx + dz * dz) / RANGE[tower.kind];
            if (part <= 1) best = Math.max(best, Math.max(1, 4 - (int) (part * 4)));
        }
        return best;
    }

    record Entry(String dimension, BlockPos pos, int kind) {}

    /** Список вышек мира: работает и для вышек в незагруженных чанках. */
    static final class TowerList extends PersistentState {
        private static final Type<TowerList> TYPE = new Type<>(TowerList::new, TowerList::read, null);
        final List<Entry> towers = new ArrayList<>();

        static TowerList get(MinecraftServer server) {
            return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "fyevulphone_towers");
        }

        void add(World world, BlockPos pos, int kind) {
            remove(world, pos);
            towers.add(new Entry(world.getRegistryKey().getValue().toString(), pos.toImmutable(), kind));
            markDirty();
        }

        void remove(World world, BlockPos pos) {
            String dimension = world.getRegistryKey().getValue().toString();
            if (towers.removeIf(t -> t.dimension.equals(dimension) && t.pos.equals(pos))) markDirty();
        }

        private static TowerList read(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            TowerList state = new TowerList();
            NbtList list = nbt.getList("towers", 10);
            for (int i = 0; i < list.size(); i++) {
                NbtCompound t = list.getCompound(i);
                state.towers.add(new Entry(t.getString("dim"), BlockPos.fromLong(t.getLong("pos")), t.getInt("kind")));
            }
            return state;
        }

        @Override public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
            NbtList list = new NbtList();
            for (Entry tower : towers) {
                NbtCompound t = new NbtCompound();
                t.putString("dim", tower.dimension);
                t.putLong("pos", tower.pos.asLong());
                t.putInt("kind", tower.kind);
                list.add(t);
            }
            nbt.put("towers", list);
            return nbt;
        }
    }

    static final class Core extends Block implements BlockEntityProvider {
        final int kind;

        Core(Settings settings, int kind) {
            super(settings);
            this.kind = kind;
        }

        @Override public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
            return new TowerEntity(pos, state);
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                                                                               BlockEntityType<T> type) {
            if (world.isClient || type != entity) return null;
            return (w, pos, current, tower) -> ((TowerEntity) tower).tick();
        }

        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                                                       ShapeContext context) {
            return Block.createCuboidShape(0, 0, 0, 16, 4, 16);
        }

        @Override protected MapCodec<? extends Block> getCodec() {
            return createCodec(s -> new Core(s, kind));
        }

        @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
            for (BlockPos offset : layout(kind).keySet()) {
                BlockPos at = ctx.getBlockPos().add(offset);
                if (!ctx.getWorld().isInBuildLimit(at) || !ctx.getWorld().getBlockState(at).isReplaceable()) {
                    if (ctx.getPlayer() != null && !ctx.getWorld().isClient) {
                        ctx.getPlayer().sendMessage(Text.literal("Здесь не хватает места для вышки."), true);
                    }
                    return null;
                }
            }
            return getDefaultState();
        }

        @Override public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer,
                                       ItemStack stack) {
            if (world.isClient) return;
            layout(kind).forEach((offset, part) ->
                world.setBlockState(pos.add(offset), part, Block.NOTIFY_LISTENERS));
            TowerList.get(world.getServer()).add(world, pos, kind);
        }

        @Override public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
            BlockState result = super.onBreak(world, pos, state, player);
            dismantle(world, pos, kind, !player.isCreative());
            return result;
        }

        @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos,
                                                 BlockState next, boolean moved) {
            if (!state.isOf(next.getBlock())) dismantle(world, pos, kind, true);
            super.onStateReplaced(state, world, pos, next, moved);
        }
    }

    static class Part extends Block {
        @Override protected BlockRenderType getRenderType(BlockState state) {
            return BlockRenderType.INVISIBLE;
        }

        private final VoxelShape shape;

        Part(Settings settings, VoxelShape shape) {
            super(settings);
            this.shape = shape;
        }

        @Override protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos,
                                                       ShapeContext context) {
            return shape;
        }

        @Override public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
            BlockState result = super.onBreak(world, pos, state, player);
            dismantleFrom(world, pos, !player.isCreative());
            return result;
        }

        @Override protected void onStateReplaced(BlockState state, World world, BlockPos pos,
                                                 BlockState next, boolean moved) {
            if (!state.isOf(next.getBlock())) dismantleFrom(world, pos, true);
            super.onStateReplaced(state, world, pos, next, moved);
        }
    }

    static final class Beam extends Part {
        Beam(Settings settings) {
            super(settings, Block.createCuboidShape(0, 5, 0, 16, 11, 16));
            setDefaultState(getDefaultState().with(Properties.HORIZONTAL_AXIS, Direction.Axis.X));
        }

        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(Properties.HORIZONTAL_AXIS);
        }
    }
}
