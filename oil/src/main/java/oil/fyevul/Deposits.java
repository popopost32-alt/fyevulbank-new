package oil.fyevul;

import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Месторождения вычисляются из зерна мира, поэтому есть и в уже исследованных местах.
 * Сохраняется только то, сколько нефти выкачано.
 */
final class Deposits extends PersistentState {
    static final int REGION = 96, RADIUS = 8;

    record Deposit(int rx, int rz, int x, int z, int depth, int reserve) {
        double distance(BlockPos pos) { return Math.hypot(pos.getX() - x, pos.getZ() - z); }
    }

    static Deposit in(long seed, int rx, int rz) {
        Random random = Random.create(seed ^ rx * 341873128712L ^ rz * 132897987541L ^ 0x011f1e1dL);
        random.nextLong();
        if (random.nextInt(100) >= 60) return null;
        return new Deposit(rx, rz, rx * REGION + 16 + random.nextInt(64), rz * REGION + 16 + random.nextInt(64),
            20 + random.nextInt(11), 1000 * (100 + random.nextInt(201)));
    }

    static Deposit at(ServerWorld world, BlockPos pos) {
        if (world.getRegistryKey() != World.OVERWORLD) return null;
        Deposit d = in(world.getSeed(), Math.floorDiv(pos.getX(), REGION), Math.floorDiv(pos.getZ(), REGION));
        return d != null && d.distance(pos) <= RADIUS ? d : null;
    }

    static Deposit nearest(ServerWorld world, BlockPos pos) {
        if (world.getRegistryKey() != World.OVERWORLD) return null;
        Deposits state = get(world);
        Deposit best = null;
        int rx = Math.floorDiv(pos.getX(), REGION), rz = Math.floorDiv(pos.getZ(), REGION);
        for (int x = rx - 4; x <= rx + 4; x++) {
            for (int z = rz - 4; z <= rz + 4; z++) {
                Deposit d = in(world.getSeed(), x, z);
                if (d != null && state.left(d) > 0 && (best == null || d.distance(pos) < best.distance(pos))) best = d;
            }
        }
        return best;
    }

    private final NbtCompound taken = new NbtCompound();

    static Deposits get(ServerWorld world) {
        return world.getServer().getOverworld().getPersistentStateManager()
            .getOrCreate(new Type<>(Deposits::new, (nbt, registries) -> {
                Deposits state = new Deposits();
                state.taken.copyFrom(nbt.getCompound("taken"));
                return state;
            }, null), "fyevuloil_deposits");
    }

    int left(Deposit d) { return d.reserve - taken.getInt(d.rx + "," + d.rz); }

    void take(Deposit d, int amount) {
        taken.putInt(d.rx + "," + d.rz, taken.getInt(d.rx + "," + d.rz) + amount);
        markDirty();
    }

    @Override public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        nbt.put("taken", taken.copy());
        return nbt;
    }

    /** Нефтяной пласт в новых чанках на глубине 20–30 блоков. */
    static final class OilFeature extends Feature<DefaultFeatureConfig> {
        OilFeature() { super(DefaultFeatureConfig.CODEC); }

        @Override public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
            StructureWorldAccess world = context.getWorld();
            BlockPos origin = context.getOrigin();
            Deposit d = in(world.getSeed(), Math.floorDiv(origin.getX(), REGION), Math.floorDiv(origin.getZ(), REGION));
            if (d == null || d.x >> 4 != origin.getX() >> 4 || d.z >> 4 != origin.getZ() >> 4) return false;
            int y = world.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, d.x, d.z) - d.depth;
            for (BlockPos pos : BlockPos.iterate(d.x - 7, y - 3, d.z - 7, d.x + 7, y + 3, d.z + 7)) {
                double a = (pos.getX() - d.x) / 7.0, b = (pos.getY() - y) / 3.0, c = (pos.getZ() - d.z) / 7.0;
                if (a * a + b * b + c * c > 1 || pos.getY() <= world.getBottomY() + 1) continue;
                if (!world.getBlockState(pos).isAir() && !world.getBlockState(pos).isOf(Blocks.BEDROCK)) {
                    world.setBlockState(pos, Oil.OIL_SAND.getDefaultState(), 2);
                }
            }
            return true;
        }
    }
}
