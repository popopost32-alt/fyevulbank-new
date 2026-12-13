package mine.fyevul;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;

/**
 * Карьер по мотивам Полтавского ГОКа: вытянутая чаша с уступами, спиральный съезд,
 * пласты породы, водосборник на дне, самосвалы и экскаваторы.
 * u — вбок, v — вперёд от игрока, depth — вниз от поверхности.
 */
final class Quarry {
    static final int A = 84, B = 66, RIM = 7, HALF = 98, CV = 78;
    static final int DEPTH = 45, BENCH = 5, WIDTH = 6, LINING = 10;
    static final double START = -Math.PI / 2, TURNS = 3 * Math.PI;

    enum Type { COAL, IRON, BAUXITE }

    enum Kind { RIM, BENCH, ROAD, POOL }

    /** halves — глубина поверхности в половинах блока. */
    record Column(int halves, Kind kind, double s) {}

    private static double wobble(double phi) {
        return 1 + 0.04 * Math.sin(3 * phi + 1) + 0.025 * Math.sin(7 * phi + 2);
    }

    private static double radius(double phi) {
        return Math.hypot(A * Math.cos(phi), B * Math.sin(phi));
    }

    /** Расстояние от края чаши, на котором идёт съезд на глубине h. */
    private static double roadAt(double h) {
        return h * WIDTH / BENCH - 3;
    }

    static Column column(int u, int v) {
        double x = u / (double) A, y = (v - CV) / (double) B;
        double phi = Math.atan2(y, x), rho = Math.hypot(x, y);
        double s = (1 - rho / wobble(phi)) * radius(phi);
        double t = (phi - START + 4 * Math.PI) % (2 * Math.PI);
        for (double theta = t; theta <= TURNS; theta += 2 * Math.PI) {
            double h = DEPTH * theta / TURNS, off = s - roadAt(h);
            if (Math.abs(off) <= 3.5) {
                return new Column((int) Math.round(h * 2), Kind.ROAD, s);
            }
        }
        if (s < -RIM) return null;
        if (s < 0) return new Column(0, Kind.RIM, s);
        double rough = Math.max(0, s + 0.9 * Math.sin(phi * 13) + 0.6 * Math.sin(phi * 29));
        int depth = Math.min(DEPTH, ((int) (rough / WIDTH) + 1) * BENCH);
        if (depth == DEPTH && rho < 0.12) return new Column(DEPTH * 2, Kind.POOL, s);
        return new Column(depth * 2, Kind.BENCH, s);
    }

    /** Точка на оси съезда: {u, v, глубина}. */
    static double[] road(double theta) {
        double h = DEPTH * theta / TURNS, phi = START + theta;
        double rho = wobble(phi) * (1 - roadAt(h) / radius(phi));
        return new double[] {A * rho * Math.cos(phi), CV + B * rho * Math.sin(phi), h};
    }

    /** Порода на данной глубине: у железного — полосатые красно-серые кварциты, у угольного — чёрные пласты. */
    static BlockState rock(Type type, int x, int depth, int z) {
        int hash = (x * 73428767) ^ (depth * 912931) ^ (z * 42317861);
        hash ^= hash >>> 13;
        hash *= 0x5bd1e995;
        int p = Math.floorMod(hash ^ (hash >>> 15), 1000);
        int band = depth + (int) Math.round(Math.sin(x / 11.0) + Math.sin(z / 13.0));
        Block block;
        if (band <= 2) {
            block = Blocks.DIRT;
        } else if (band <= 6) {
            block = band % 2 == 0 ? Blocks.SMOOTH_SANDSTONE : Blocks.YELLOW_TERRACOTTA;
        } else if (band <= 9) {
            block = p < 500 ? Blocks.GRANITE : Blocks.TERRACOTTA;
        } else if (type == Type.BAUXITE) {
            block = switch (band % 6) {
                case 0, 1 -> p < 500 ? Mine.BAUXITE_ORE : Blocks.ORANGE_TERRACOTTA;
                case 2 -> p < 200 ? Mine.BAUXITE_ORE : Blocks.RED_SANDSTONE;
                case 3 -> p < 80 ? Mine.BAUXITE_ORE : Blocks.LIGHT_GRAY_TERRACOTTA;
                case 4 -> p < 200 ? Mine.BAUXITE_ORE : Blocks.TERRACOTTA;
                default -> p < 120 ? Mine.BAUXITE_ORE : Blocks.GRANITE;
            };
        } else if (type == Type.IRON) {
            block = switch (band % 6) {
                case 0, 1 -> p < 420 ? Mine.IRON_ORE : Blocks.RED_TERRACOTTA;
                case 2 -> p < 220 ? Mine.IRON_ORE : Blocks.BROWN_TERRACOTTA;
                case 3, 4 -> p < 180 ? Mine.IRON_ORE : Blocks.TUFF;
                default -> p < 260 ? Mine.DEEP_IRON_ORE : Blocks.DEEPSLATE;
            };
        } else {
            block = switch (band % 7) {
                case 0, 1 -> p < 640 ? Mine.COAL_ORE : Blocks.BLACKSTONE;
                case 2, 3 -> p < 60 ? Mine.COAL_ORE : Blocks.ANDESITE;
                default -> p < 60 ? Mine.COAL_ORE : Blocks.STONE;
            };
        }
        return block.getDefaultState();
    }

    private static Block road(Type type, boolean slab) {
        return switch (type) {
            case COAL -> slab ? Blocks.ANDESITE_SLAB : Blocks.ANDESITE;
            case IRON -> slab ? Blocks.GRANITE_SLAB : Blocks.GRANITE;
            case BAUXITE -> slab ? Blocks.RED_SANDSTONE_SLAB : Blocks.RED_SANDSTONE;
        };
    }

    private static final List<Job> JOBS = new ArrayList<>();
    private static final Map<UUID, BlockPos> CONFIRM = new HashMap<>();

    static void clear() {
        JOBS.clear();
        CONFIRM.clear();
    }

    static boolean building() { return !JOBS.isEmpty(); }

    static void start(ServerWorld world, BlockPos origin, Direction facing, Type type, PlayerEntity owner) {
        JOBS.add(new Job(world, origin, facing, type, owner == null ? null : owner.getUuid()));
    }

    static void tick(ServerWorld world) {
        JOBS.removeIf(job -> job.world == world && job.step(30_000_000L));
    }

    /** Сначала проверка на сундуки, потом колонка за колонкой, в конце техника. */
    static final class Job {
        final ServerWorld world;
        final BlockPos origin;
        final Direction forward, side;
        final Type type;
        final UUID owner;
        private final List<long[]> chunks = new ArrayList<>();
        private int chunk, column;
        private final BlockPos.Mutable at = new BlockPos.Mutable();

        Job(ServerWorld world, BlockPos origin, Direction facing, Type type, UUID owner) {
            this.world = world;
            this.origin = origin;
            this.forward = facing;
            this.side = facing.rotateYCounterclockwise();
            this.type = type;
            this.owner = owner;
            BlockPos a = pos(-HALF, 0, 0), b = pos(HALF, 0, CV * 2);
            for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) {
                for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++) {
                    chunks.add(new long[] {x, z});
                }
            }
        }

        /** y — высота относительно поверхности. */
        BlockPos pos(int u, int y, int v) {
            return at.set(origin.getX() + side.getOffsetX() * u + forward.getOffsetX() * v, origin.getY() + y,
                origin.getZ() + side.getOffsetZ() * u + forward.getOffsetZ() * v);
        }

        private boolean inside(BlockPos p) {
            int dx = p.getX() - origin.getX(), dz = p.getZ() - origin.getZ();
            int u = dx * side.getOffsetX() + dz * side.getOffsetZ();
            int v = dx * forward.getOffsetX() + dz * forward.getOffsetZ();
            return p.getY() >= origin.getY() - 3 && Math.abs(u) <= HALF && v >= 0 && v <= CV * 2
                && column(u, v) != null;
        }

        private void say(String text) {
            PlayerEntity player = owner == null ? null : world.getPlayerByUuid(owner);
            if (player != null) player.sendMessage(Text.literal(text), true);
        }

        private void set(int u, int y, int v, BlockState state) {
            BlockPos p = pos(u, y, v);
            BlockState old = world.getBlockState(p);
            if (old == state || old.isOf(Blocks.BEDROCK) || old.isOf(Blocks.END_PORTAL_FRAME)) return;
            world.setBlockState(p.toImmutable(), state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS);
        }

        private void box(int u0, int y0, int v0, int u1, int y1, int v1, Block block) {
            for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++) {
                for (int y = y0; y <= y1; y++) {
                    for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++) set(u, y, v, block.getDefaultState());
                }
            }
        }

        private void dig(int u, int v, Column c) {
            BlockPos top = pos(u, 0, v);
            world.getChunk(top.getX() >> 4, top.getZ() >> 4);
            int surface = world.getTopY(Heightmap.Type.MOTION_BLOCKING, top.getX(), top.getZ()) - origin.getY();
            int wx = top.getX(), wz = top.getZ();
            int depth = c.halves / 2;
            boolean half = c.halves % 2 == 1;
            int floor = c.kind == Kind.POOL ? -DEPTH - 2 : half ? -depth - 1 : -depth;
            for (int y = floor - LINING; y < floor; y++) set(u, y, v, rock(type, wx, -y, wz));
            BlockState face = switch (c.kind) {
                case ROAD -> road(type, false).getDefaultState();
                case RIM -> (c.s > -5 && c.s < -1 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).getDefaultState();
                default -> rock(type, wx, -floor, wz);
            };
            set(u, floor, v, face);
            int y = floor + 1;
            if (half) set(u, y++, v, road(type, true).getDefaultState());
            if (c.kind == Kind.POOL) {
                set(u, y++, v, Blocks.WATER.getDefaultState());
                set(u, y++, v, Blocks.WATER.getDefaultState());
            }
            for (; y <= Math.max(6, surface); y++) set(u, y, v, Blocks.AIR.getDefaultState());
        }

        /** Одна порция работы. true — закончено. */
        boolean step(long budget) {
            long started = System.nanoTime();
            if (chunk < chunks.size()) {
                for (int i = 0; i < 4 && chunk < chunks.size(); i++, chunk++) {
                    var loaded = world.getChunk((int) chunks.get(chunk)[0], (int) chunks.get(chunk)[1]);
                    for (BlockPos p : loaded.getBlockEntityPositions()) {
                        if (inside(p)) {
                            say("§cНа участке есть сундук или механизм (" + p.getX() + " " + p.getY() + " "
                                + p.getZ() + "). Карьер отменён");
                            return true;
                        }
                    }
                }
                say("Проверка участка: " + 100 * chunk / chunks.size() + "%");
                return false;
            }
            int wide = HALF * 2 + 1, total = wide * (CV * 2 + 1);
            while (column < total && System.nanoTime() - started < budget) {
                int u = column % wide - HALF, v = column / wide;
                Column c = column(u, v);
                if (c != null) dig(u, v, c);
                column++;
            }
            if (column < total) {
                say("Карьер копается: " + 100L * column / total + "%");
                return false;
            }
            decorate();
            say("§aКарьер готов");
            return true;
        }

        private void decorate() {
            for (double theta : new double[] {Math.PI / 2, Math.PI, 2 * Math.PI, 2.5 * Math.PI}) {
                double[] p = road(theta);
                boolean alongV = Math.abs(Math.cos(START + theta)) > 0.5;
                int sign = alongV ? (Math.cos(START + theta) > 0 ? 1 : -1) : (Math.sin(START + theta) > 0 ? -1 : 1);
                truck((int) Math.round(p[0]), -(int) p[2], (int) Math.round(p[1]), alongV ? 0 : sign, alongV ? sign : 0);
            }
            excavator(-24, -DEPTH, CV, -1, 0);
            excavator(24, -DEPTH, CV - 4, 0, -1);
            excavator(-(int) Math.round((A - 33) * wobble(Math.PI)), -30, CV, -1, 0);
            for (int i = 0; i < 12; i++) { // фонари вокруг чаши
                double phi = START + Math.PI / 12 + i * Math.PI / 6;
                double rho = wobble(phi) * (1 + 6 / radius(phi));
                int u = (int) Math.round(A * rho * Math.cos(phi)), v = (int) Math.round(CV + B * rho * Math.sin(phi));
                box(u, 1, v, u, 4, v, Blocks.SPRUCE_FENCE);
                box(u, 5, v, u, 5, v, Blocks.GLOWSTONE);
            }
        }

        /** Блок техники в её координатах: l — вперёд, w — вбок. (du, dv) — куда смотрит. */
        private void part(int u, int y, int v, int du, int dv, int l0, int w0, int h0, int l1, int w1, int h1,
                Block block) {
            box(u + du * l0 - dv * w0, y + h0, v + dv * l0 + du * w0,
                u + du * l1 - dv * w1, y + h1, v + dv * l1 + du * w1, block);
        }

        /** Карьерный самосвал, как БелАЗ. */
        private void truck(int u, int y, int v, int du, int dv) {
            for (int w : new int[] {-2, 2}) {
                part(u, y, v, du, dv, -3, w, 1, -2, w, 2, Blocks.BLACK_CONCRETE);
                part(u, y, v, du, dv, 2, w, 1, 3, w, 2, Blocks.BLACK_CONCRETE);
            }
            part(u, y, v, du, dv, -3, -1, 2, 3, 1, 2, Blocks.GRAY_CONCRETE);
            part(u, y, v, du, dv, -4, -2, 3, 0, 2, 3, Blocks.YELLOW_CONCRETE);
            part(u, y, v, du, dv, -4, -2, 4, 0, -2, 4, Blocks.YELLOW_CONCRETE);
            part(u, y, v, du, dv, -4, 2, 4, 0, 2, 4, Blocks.YELLOW_CONCRETE);
            part(u, y, v, du, dv, 1, -2, 4, 1, 2, 5, Blocks.YELLOW_CONCRETE);
            part(u, y, v, du, dv, -3, -1, 4, 0, 1, 4, switch (type) {
                case COAL -> Blocks.COAL_BLOCK;
                case IRON -> Blocks.RAW_IRON_BLOCK;
                case BAUXITE -> Blocks.ORANGE_TERRACOTTA;
            });
            part(u, y, v, du, dv, 2, -2, 3, 3, 2, 3, Blocks.YELLOW_CONCRETE);
            part(u, y, v, du, dv, 2, -2, 4, 3, -1, 4, Blocks.LIGHT_BLUE_STAINED_GLASS);
            part(u, y, v, du, dv, 2, -2, 5, 3, -1, 5, Blocks.YELLOW_CONCRETE);
        }

        /** Карьерный экскаватор: гусеницы, поворотная кабина, стрела с ковшом. */
        private void excavator(int u, int y, int v, int du, int dv) {
            part(u, y, v, du, dv, -3, -2, 1, 2, -2, 1, Blocks.BLACK_CONCRETE);
            part(u, y, v, du, dv, -3, 2, 1, 2, 2, 1, Blocks.BLACK_CONCRETE);
            part(u, y, v, du, dv, -2, -1, 1, 1, 1, 1, Blocks.GRAY_CONCRETE);
            part(u, y, v, du, dv, -3, -2, 2, 1, 2, 3, Blocks.ORANGE_CONCRETE);
            part(u, y, v, du, dv, -3, -2, 4, -2, 2, 4, Blocks.GRAY_CONCRETE);
            part(u, y, v, du, dv, 0, -2, 4, 1, -1, 4, Blocks.LIGHT_BLUE_STAINED_GLASS);
            part(u, y, v, du, dv, 0, -2, 5, 1, -1, 5, Blocks.ORANGE_CONCRETE);
            int[][] boom = {{2, 3}, {2, 4}, {3, 5}, {4, 6}, {5, 7}, {6, 7}, {7, 6}, {7, 5}, {8, 4}, {8, 3}};
            for (int[] b : boom) part(u, y, v, du, dv, b[0], 0, b[1], b[0], 0, b[1], Blocks.ORANGE_CONCRETE);
            part(u, y, v, du, dv, 7, -1, 1, 9, 1, 2, Blocks.IRON_BLOCK);
        }
    }

    static final class QuarryItem extends Item {
        private final Type type;

        QuarryItem(Type type, Settings settings) {
            super(settings);
            this.type = type;
        }

        @Override public ActionResult useOnBlock(ItemUsageContext context) {
            PlayerEntity player = context.getPlayer();
            if (player == null || !(context.getWorld() instanceof ServerWorld world)) return ActionResult.SUCCESS;
            BlockPos pos = context.getBlockPos();
            if (!player.isCreative()) {
                player.sendMessage(Text.literal("Карьер ставится только в творческом режиме"), false);
            } else if (pos.getY() - DEPTH - 4 < world.getBottomY() || pos.getY() + 30 >= world.getTopY()) {
                player.sendMessage(Text.literal("Здесь не выйдет: под землёй должно быть хотя бы 50 блоков "
                    + "(на плоском мире карьер не поставить)"), false);
            } else if (building()) {
                player.sendMessage(Text.literal("Один карьер уже копается, подожди"), false);
            } else if (!pos.equals(CONFIRM.get(player.getUuid()))) {
                CONFIRM.put(player.getUuid(), pos.toImmutable());
                player.sendMessage(Text.literal("§eКарьер выроет яму примерно 180×150 и 45 вглубь, вперёд от этой "
                    + "точки. Сделай копию мира. Нажми по этому же блоку ещё раз."), false);
            } else {
                CONFIRM.remove(player.getUuid());
                start(world, pos, context.getHorizontalPlayerFacing(), type, player);
            }
            return ActionResult.SUCCESS;
        }
    }
}
