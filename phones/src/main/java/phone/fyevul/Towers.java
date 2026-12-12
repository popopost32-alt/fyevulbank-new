package phone.fyevul;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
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

    static final Part RED = block("post_red", new Part(settings(), Block.createCuboidShape(5, 0, 5, 11, 16, 11)));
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
    }

    /** Все клетки конструкции относительно основания. */
    static Map<BlockPos, BlockState> layout(int kind) {
        Map<BlockPos, BlockState> cells = new LinkedHashMap<>();
        if (kind == 0) { // антенна 1x5x1
            for (int y = 1; y < 4; y++) put(cells, 0, y, 0, stripe(y, 1));
            put(cells, 0, 4, 0, PANEL.getDefaultState());
        } else if (kind == 1) { // городская 3x20x3
            for (int y = 0; y < 18; y++) corners(cells, 1, y, stripe(y, 4));
            for (int y = 4; y <= 16; y += 4) ring(cells, 1, y);
            for (int y = 1; y < 19; y++) put(cells, 0, y, 0, stripe(y, 4));
            for (Direction d : Direction.Type.HORIZONTAL) {
                put(cells, d.getOffsetX(), 17, d.getOffsetZ(), PANEL.getDefaultState());
            }
            put(cells, 0, 19, 0, PANEL.getDefaultState());
        } else { // трассовая 5x30x5
            for (int y = 0; y <= 12; y++) corners(cells, 2, y, stripe(y, 5));
            for (int y = 12; y < 25; y++) corners(cells, 1, y, stripe(y, 5));
            for (int y = 4; y <= 12; y += 4) ring(cells, 2, y);
            for (int y = 16; y <= 24; y += 4) ring(cells, 1, y);
            for (int y = 1; y < 29; y++) put(cells, 0, y, 0, stripe(y, 5));
            for (int y = 25; y <= 26; y++) {
                for (Direction d : Direction.Type.HORIZONTAL) {
                    put(cells, d.getOffsetX(), y, d.getOffsetZ(), PANEL.getDefaultState());
                }
            }
            put(cells, 0, 29, 0, PANEL.getDefaultState());
        }
        cells.remove(BlockPos.ORIGIN);
        return cells;
    }

    private static void put(Map<BlockPos, BlockState> cells, int x, int y, int z, BlockState state) {
        cells.put(new BlockPos(x, y, z), state);
    }

    private static BlockState stripe(int y, int step) {
        return (y / step) % 2 == 0 ? RED.getDefaultState() : WHITE.getDefaultState();
    }

    private static void corners(Map<BlockPos, BlockState> cells, int r, int y, BlockState state) {
        for (int x : new int[] {-r, r}) for (int z : new int[] {-r, r}) put(cells, x, y, z, state);
    }

    private static void ring(Map<BlockPos, BlockState> cells, int r, int y) {
        for (int t = -r + 1; t < r; t++) {
            for (int side : new int[] {-r, r}) {
                put(cells, t, y, side, BEAM.getDefaultState());
                put(cells, side, y, t,
                    BEAM.getDefaultState().with(Properties.HORIZONTAL_AXIS, Direction.Axis.Z));
            }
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

    static final class Core extends Block {
        final int kind;

        Core(Settings settings, int kind) {
            super(settings);
            this.kind = kind;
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
