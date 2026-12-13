package oil.fyevul;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.SlabType;
import net.minecraft.state.property.Properties;
import net.minecraft.util.BlockRotation;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Нефтеперерабатывающий завод 250×250, высотой до 50: контора с кабинетами, главный цех
 * со станками и трубами, свободный цех, шаровые и лежачие ёмкости, колонны и дымовые трубы. Строится постепенно, по частям каждый тик.
 */
final class Refinery {
    private Refinery() {}

    static final int HALF = 125, DEPTH = 250, HEIGHT = 50;

    /** Заполнение параллелепипеда: u — вбок (−125..124), h — вверх, v — от игрока (0..249). */
    record Fill(int u0, int h0, int v0, int u1, int h1, int v1, BlockState state) {}

    private static final class Plan {
        final List<Fill> fills = new ArrayList<>();

        void state(int u, int h, int v, BlockState state) { fills.add(new Fill(u, h, v, u, h, v, state)); }

        void box(int u0, int h0, int v0, int u1, int h1, int v1, Block block) {
            if (u1 < u0 || h1 < h0 || v1 < v0) return; // пустой слой
            fills.add(new Fill(u0, h0, v0, u1, h1, v1, block.getDefaultState()));
        }

        /** Отрезки одного ряда круга радиуса r на расстоянии d от центра: {от, до} в обе стороны. */
        private static int[] arc(int r, int d, boolean filled) {
            int out = (int) Math.sqrt((r + 0.5) * (r + 0.5) - d * d);
            double inner = (r - 0.7) * (r - 0.7) - d * d;
            return new int[] {filled || inner < 0 ? 0 : Math.min(out, (int) Math.sqrt(inner) + 1), out};
        }

        /** Горизонтальное кольцо или круг. */
        void ring(int cu, int cv, int r, int h, Block block, boolean filled) {
            for (int dv = -r; dv <= r; dv++) {
                int[] a = arc(r, dv, filled);
                box(cu - a[1], h, cv + dv, cu - a[0], h, cv + dv, block);
                box(cu + a[0], h, cv + dv, cu + a[1], h, cv + dv, block);
            }
        }

        void cylinder(int cu, int cv, int r, int h0, int h1, Block block) {
            for (int h = h0; h <= h1; h++) ring(cu, cv, r, h, block, false);
        }

        /** Конструкция мода, повёрнутая «от ворот», вместе со всеми частями. */
        void building(int u, int v, Big.Core core) {
            state(u, 1, v, core.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH));
            for (BlockPos cell : Big.cells(core.kind, Direction.SOUTH)) {
                state(u + cell.getX(), 1 + cell.getY(), v + cell.getZ(), Oil.PART.getDefaultState());
            }
        }

        /** Шар на восьми ногах с трубой, спускающейся спереди. */
        void sphere(int cu, int ch, int cv, int r) {
            for (int d = -r; d <= r; d++) {
                int slice = (int) Math.round(Math.sqrt(r * r - d * d));
                ring(cu, cv, slice, ch + d, Blocks.WHITE_CONCRETE, Math.abs(d) >= r - 2);
            }
            ring(cu, cv, r, ch, Blocks.LIGHT_GRAY_CONCRETE, false);
            for (int i = 0; i < 8; i++) {
                int u = cu + (int) Math.round((r - 1) * Math.cos(Math.PI * i / 4));
                int v = cv + (int) Math.round((r - 1) * Math.sin(Math.PI * i / 4));
                box(u, 1, v, u, ch - 1, v, Blocks.DEEPSLATE_TILES);
            }
            box(cu, ch + r + 1, cv - r - 2, cu, ch + r + 1, cv, Blocks.LIGHT_GRAY_CONCRETE);
            box(cu, 1, cv - r - 2, cu, ch + r, cv - r - 2, Blocks.LIGHT_GRAY_CONCRETE);
        }

        /** Огромная лежачая ёмкость вдоль u на опорах, с мостиком и трубами сверху. */
        void vessel(int u0, int u1, int ch, int cv, int r) {
            for (int u = u0; u <= u1; u++) {
                double d = Math.min(u - u0, u1 - u), cap = 8;
                int slice = d >= cap ? r : (int) Math.round(r * Math.sqrt(1 - (cap - d) * (cap - d) / (cap * cap * 1.3)));
                boolean band = (u - u0) % 30 == 14 || (u - u0) % 30 == 15;
                Block block = band ? Blocks.GRAY_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE;
                for (int dh = -slice; dh <= slice; dh++) {
                    int[] a = arc(slice, dh, u == u0 || u == u1);
                    box(u, ch + dh, cv - a[1], u, ch + dh, cv - a[0], block);
                    box(u, ch + dh, cv + a[0], u, ch + dh, cv + a[1], block);
                }
            }
            for (int u = u0 + 14; u < u1 - 10; u += 30) {
                box(u, 1, cv - r + 3, u + 2, ch - r + 2, cv + r - 3, Blocks.DEEPSLATE_BRICKS);
            }
            box(u0, 8, cv - r - 4, u1, 8, cv - r - 1, Blocks.POLISHED_DEEPSLATE);
            for (int u = u0; u <= u1; u += 6) {
                box(u, 1, cv - r - 4, u, 7, cv - r - 4, Blocks.DEEPSLATE_TILES);
                box(u, 9, cv - r - 4, u, 9, cv - r - 4, Blocks.STONE_BRICK_WALL);
            }
            for (int v : new int[] {cv - 4, cv + 4}) {
                box(u0 + 8, ch + r + 4, v, u1 - 8, ch + r + 4, v, Blocks.WHITE_CONCRETE);
                for (int u = u0 + 8; u <= u1 - 8; u += 26) box(u, ch + r - 1, v, u, ch + r + 3, v, Blocks.WHITE_CONCRETE);
            }
        }

        /** Ректификационная колонна в чёрной стальной этажерке. */
        void column(int cu, int cv) {
            cylinder(cu, cv, 5, 1, 42, Blocks.GRAY_CONCRETE);
            ring(cu, cv, 4, 43, Blocks.GRAY_CONCRETE, true);
            ring(cu, cv, 2, 44, Blocks.BLACK_CONCRETE, true);
            for (int h = 9; h <= 36; h += 9) {
                ring(cu, cv, 6, h, Blocks.POLISHED_BLACKSTONE, false);
                box(cu - 7, h, cv - 7, cu + 7, h, cv - 7, Blocks.POLISHED_BLACKSTONE);
                box(cu - 7, h, cv + 7, cu + 7, h, cv + 7, Blocks.POLISHED_BLACKSTONE);
            }
            for (int du : new int[] {-7, 7}) {
                for (int dv : new int[] {-7, 7}) box(cu + du, 1, cv + dv, cu + du, 40, cv + dv, Blocks.BLACKSTONE);
            }
            box(cu, 45, cv, cu, 47, cv, Blocks.WHITE_CONCRETE);
            box(cu, 47, cv - 11, cu, 47, cv - 1, Blocks.WHITE_CONCRETE);
            box(cu, 34, cv - 11, cu, 46, cv - 11, Blocks.WHITE_CONCRETE);
        }

        /** Низкий широкий резервуар с пологой крышей. */
        void lowTank(int cu, int cv) {
            cylinder(cu, cv, 15, 1, 12, Blocks.WHITE_CONCRETE);
            ring(cu, cv, 15, 6, Blocks.LIGHT_GRAY_CONCRETE, false);
            ring(cu, cv, 15, 13, Blocks.LIGHT_GRAY_CONCRETE, false);
            ring(cu, cv, 13, 13, Blocks.WHITE_CONCRETE, true);
            ring(cu, cv, 9, 14, Blocks.WHITE_CONCRETE, true);
            ring(cu, cv, 4, 15, Blocks.WHITE_CONCRETE, true);
        }

        void walls(int u0, int v0, int u1, int v1, int h0, int h1, Block block) {
            box(u0, h0, v0, u1, h1, v0, block);
            box(u0, h0, v1, u1, h1, v1, block);
            box(u0, h0, v0, u0, h1, v1, block);
            box(u1, h0, v0, u1, h1, v1, block);
        }

        /** Цех с окнами, пилястрами, воротами и пилообразной крышей. */
        void hall(int u0, int v0, int u1, int v1, int height) {
            box(u0, 0, v0, u1, 0, v1, Blocks.SMOOTH_STONE);
            for (int u = u0 + 5; u < u1; u += 9) {
                for (int v = v0 + 5; v < v1; v += 9) box(u, 0, v, u, 0, v, Blocks.SEA_LANTERN);
            }
            walls(u0, v0, u1, v1, 1, height, Blocks.BRICKS);
            walls(u0, v0, u1, v1, 5, 9, Blocks.LIGHT_BLUE_STAINED_GLASS);
            walls(u0, v0, u1, v1, 13, 16, Blocks.LIGHT_BLUE_STAINED_GLASS);
            for (int u = u0; u <= u1; u += 10) {
                box(u, 1, v0, u, height, v0, Blocks.LIGHT_GRAY_CONCRETE);
                box(u, 1, v1, u, height, v1, Blocks.LIGHT_GRAY_CONCRETE);
            }
            for (int v = v0; v <= v1; v += 10) {
                box(u0, 1, v, u0, height, v, Blocks.LIGHT_GRAY_CONCRETE);
                box(u1, 1, v, u1, height, v, Blocks.LIGHT_GRAY_CONCRETE);
            }
            for (int v = v0; v <= v1; v++) {
                int tooth = (v - v0) % 16, top = height + 1 + tooth / 3;
                box(u0, top, v, u1, top, v, Blocks.GRAY_CONCRETE);
                box(u0, height + 1, v, u0, top - 1, v, Blocks.BRICKS);
                box(u1, height + 1, v, u1, top - 1, v, Blocks.BRICKS);
                if (tooth == 15 || v == v1) box(u0 + 1, height + 1, v, u1 - 1, top - 1, v, Blocks.GLASS);
            }
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            box(mu - 4, 1, v0, mu + 4, 8, v0, Blocks.AIR);
            box(mu - 4, 1, v1, mu + 4, 8, v1, Blocks.AIR);
            box(u0, 1, mv - 4, u0, 8, mv + 4, Blocks.AIR);
            box(u1, 1, mv - 4, u1, 8, mv + 4, Blocks.AIR);
        }

        /** Стол со стулом. */
        private void desk(int u, int h, int v) {
            state(u, h, v, Blocks.SPRUCE_SLAB.getDefaultState().with(Properties.SLAB_TYPE, SlabType.TOP));
            state(u + 1, h, v, Blocks.SPRUCE_SLAB.getDefaultState().with(Properties.SLAB_TYPE, SlabType.TOP));
            state(u, h, v + 1, Blocks.DARK_OAK_STAIRS.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, Direction.SOUTH));
            box(u + 1, h + 1, v, u + 1, h + 1, v, Blocks.LANTERN);
        }

        /** Трёхэтажная контора: лестничная клетка, коридор и кабинеты с мебелью. */
        void office(int u0, int v0, int u1, int v1) {
            int mid = (v0 + v1) / 2;
            box(u0, 0, v0, u1, 0, v1, Blocks.SPRUCE_PLANKS);
            walls(u0, v0, u1, v1, 1, 15, Blocks.WHITE_CONCRETE);
            for (int floor = 0; floor <= 10; floor += 5) {
                walls(u0, v0, u1, v1, floor + 2, floor + 3, Blocks.LIGHT_BLUE_STAINED_GLASS);
                box(u0 + 1, floor + 5, v0 + 1, u1 - 1, floor + 5, v1 - 1,
                    floor == 10 ? Blocks.GRAY_CONCRETE : Blocks.SPRUCE_PLANKS);
                box(u0 + 14, floor + 1, mid - 3, u1 - 1, floor + 4, mid - 3, Blocks.BIRCH_PLANKS);
                box(u0 + 14, floor + 1, mid + 3, u1 - 1, floor + 4, mid + 3, Blocks.BIRCH_PLANKS);
                for (int u = u0 + 14; u + 16 <= u1; u += 16) {
                    box(u, floor + 1, v0 + 1, u, floor + 4, mid - 3, Blocks.BIRCH_PLANKS);
                    box(u, floor + 1, mid + 3, u, floor + 4, v1 - 1, Blocks.BIRCH_PLANKS);
                    for (int v : new int[] {mid - 3, mid + 3}) box(u + 7, floor + 1, v, u + 8, floor + 3, v, Blocks.AIR);
                    desk(u + 4, floor + 1, v0 + 3);
                    desk(u + 10, floor + 1, v0 + 3);
                    desk(u + 7, floor + 1, v1 - 5);
                    box(u + 1, floor + 1, v1 - 1, u + 5, floor + 3, v1 - 1, Blocks.BOOKSHELF);
                    box(u + 8, floor + 5, v0 + 6, u + 8, floor + 5, v0 + 6, Blocks.SEA_LANTERN);
                    box(u + 8, floor + 5, v1 - 6, u + 8, floor + 5, v1 - 6, Blocks.SEA_LANTERN);
                    box(u + 8, floor + 5, mid, u + 8, floor + 5, mid, Blocks.SEA_LANTERN);
                }
                box(u0 + 8, floor + 5, mid, u0 + 8, floor + 5, mid, Blocks.SEA_LANTERN);
            }
            BlockState step = Blocks.STONE_BRICK_STAIRS.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, Direction.EAST);
            for (int floor = 0; floor <= 5; floor += 5) {
                int lane = floor == 0 ? v0 + 2 : v1 - 3;
                box(u0 + 3, floor + 5, lane, u0 + 7, floor + 5, lane + 1, Blocks.AIR);
                for (int i = 0; i < 5; i++) {
                    fills.add(new Fill(u0 + 3 + i, floor + 1 + i, lane, u0 + 3 + i, floor + 1 + i, lane + 1, step));
                }
            }
            box(u0 + 20, 1, v0, u0 + 23, 3, v0, Blocks.AIR);
        }
    }

    static final int MACHINE_V = 50;

    static int machineU(int i) { return -100 + 14 * i; }

    static List<Fill> plan() {
        Plan p = new Plan();
        p.box(-125, 0, 0, 124, 0, 249, Blocks.GRAY_CONCRETE);
        p.box(-7, 0, 0, 7, 0, 249, Blocks.BLACK_CONCRETE);
        p.box(-125, 0, 107, 124, 0, 115, Blocks.BLACK_CONCRETE);
        for (int v = 2; v < 246; v += 8) p.box(0, 0, v, 0, 0, v + 3, Blocks.YELLOW_CONCRETE);
        // забор и ворота
        p.walls(-125, 0, 124, 249, 1, 2, Blocks.STONE_BRICKS);
        p.box(-8, 1, 0, 8, 3, 0, Blocks.AIR);
        p.box(-11, 1, 0, -9, 9, 2, Blocks.STONE_BRICKS);
        p.box(9, 1, 0, 11, 9, 2, Blocks.STONE_BRICKS);
        p.box(-11, 10, 1, 11, 12, 1, Blocks.RED_CONCRETE);

        p.office(20, 14, 100, 44);
        p.sphere(36, 17, 76, 11);
        p.sphere(74, 17, 76, 11);
        p.vessel(10, 104, 19, 134, 13);
        for (int u = 28; u <= 88; u += 20) p.column(u, 173);
        p.lowTank(56, 220);
        p.lowTank(98, 220);
        // труба на бетонной тумбе
        p.box(108, 1, 146, 116, 6, 154, Blocks.STONE_BRICKS);
        p.cylinder(112, 150, 3, 7, 33, Blocks.LIGHT_GRAY_CONCRETE);
        p.ring(112, 150, 3, 34, Blocks.GRAY_CONCRETE, true);
        p.box(112, 35, 150, 112, 35, 150, Oil.CHIMNEY);
        // красно-белые дымовые трубы
        for (int cu : new int[] {-105, -82}) {
            for (int h = 1; h <= 48; h++) {
                p.ring(cu, 180, h < 16 ? 4 : 3, h, (h / 6) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE, false);
            }
            p.ring(cu, 180, 3, 48, Blocks.STONE_BRICKS, true);
            for (int[] at : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                p.box(cu + at[0], 49, 180 + at[1], cu + at[0], 49, 180 + at[1], Oil.CHIMNEY);
            }
        }
        // трубная этажерка
        for (int h = 6; h <= 18; h += 6) {
            for (int v = 128; v <= 176; v += 16) p.box(-70, h, v, -20, h, v, Blocks.BLACKSTONE);
            for (int u = -68; u <= -22; u += 7) {
                p.box(u, h + 1, 124, u, h + 1, 184, u % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
                if (h == 18) p.box(u, 1, 184, u, 18, 184, Blocks.LIGHT_GRAY_CONCRETE);
            }
        }
        for (int u = -70; u <= -20; u += 10) {
            for (int v = 128; v <= 176; v += 16) p.box(u, 1, v, u, 19, v, Blocks.BLACKSTONE);
        }
        // эстакада труб над дорогой
        for (int u = -112; u <= 112; u += 16) p.box(u, 1, 111, u, 9, 111, Blocks.DEEPSLATE_TILES);
        p.box(-112, 10, 110, 112, 10, 110, Blocks.WHITE_CONCRETE);
        p.box(-112, 10, 112, 112, 10, 112, Blocks.LIGHT_GRAY_CONCRETE);

        p.hall(-115, 196, -20, 240, 18); // свободный цех под свои станки

        // главный цех: станки, башни и уже проложенные трубы
        p.hall(-118, 24, -18, 104, 22);
        p.walls(-40, 26, -20, 40, 1, 5, Blocks.WHITE_CONCRETE); // операторская
        p.walls(-40, 26, -20, 40, 2, 3, Blocks.GLASS);
        p.box(-40, 6, 26, -20, 6, 40, Blocks.GRAY_CONCRETE);
        p.box(-31, 1, 40, -29, 3, 40, Blocks.AIR);
        p.desk(-37, 1, 29);
        p.desk(-32, 1, 29);
        p.desk(-27, 1, 29);
        Block oil = Oil.PIPES[0];
        p.box(-108, 1, 14, -108, 1, 29, oil); // сюда подводят нефть снаружи
        p.box(-107, 1, 29, -105, 1, 29, oil);
        p.box(-105, 1, 30, -105, 1, MACHINE_V - 1, oil);
        p.box(-104, 1, MACHINE_V - 1, machineU(4), 1, MACHINE_V - 1, oil);
        p.building(-108, 30, Oil.TANK);
        for (int i = 0; i < 5; i++) {
            int u = machineU(i);
            p.building(u, MACHINE_V, Oil.MACHINES[i]);
            Block pipe = Oil.PIPES[i + 1];
            p.box(u + 1, 1, MACHINE_V, u + 4, 1, MACHINE_V, pipe);
            p.box(u + 4, 1, MACHINE_V + 1, u + 4, 1, 65, pipe);
            p.building(u + 4, 66, Oil.TANK);
        }
        return p.fills;
    }

    private static final List<Job> JOBS = new ArrayList<>();
    private static final Map<UUID, BlockPos> CONFIRM = new HashMap<>();

    static void clear() {
        JOBS.clear();
        CONFIRM.clear();
    }

    static boolean building() { return !JOBS.isEmpty(); }

    static void start(ServerWorld world, BlockPos origin, Direction facing, PlayerEntity owner) {
        JOBS.add(new Job(world, origin, facing, owner == null ? null : owner.getUuid()));
    }

    static void tick(ServerWorld world) {
        JOBS.removeIf(job -> job.world == world && job.step());
    }

    /** Сначала проверка на сундуки и механизмы, потом расчистка, потом стройка. */
    private static final class Job {
        final ServerWorld world;
        final BlockPos origin;
        final Direction forward, side;
        final UUID owner;
        final List<Fill> fills = plan();
        final List<BlockPos> pipes = new ArrayList<>(); // соединения труб считаются в конце
        final BlockRotation rotation;
        final List<long[]> chunks = new ArrayList<>();
        int chunk, column, height = -3, fill;
        long index;
        final BlockPos.Mutable at = new BlockPos.Mutable();

        Job(ServerWorld world, BlockPos origin, Direction facing, UUID owner) {
            this.world = world;
            this.origin = origin;
            this.forward = facing;
            this.side = facing.rotateYCounterclockwise();
            this.owner = owner;
            this.rotation = switch (facing) {
                case WEST -> BlockRotation.CLOCKWISE_90;
                case NORTH -> BlockRotation.CLOCKWISE_180;
                case EAST -> BlockRotation.COUNTERCLOCKWISE_90;
                default -> BlockRotation.NONE;
            };
            BlockPos a = pos(-HALF, 0, 0), b = pos(HALF - 1, 0, DEPTH - 1);
            for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) {
                for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++) {
                    chunks.add(new long[] {x, z});
                }
            }
        }

        private BlockPos pos(int u, int h, int v) {
            return at.set(origin.getX() + side.getOffsetX() * u + forward.getOffsetX() * v, origin.getY() + h,
                origin.getZ() + side.getOffsetZ() * u + forward.getOffsetZ() * v);
        }

        private boolean inside(BlockPos p) {
            int dx = p.getX() - origin.getX(), dz = p.getZ() - origin.getZ(), h = p.getY() - origin.getY();
            int u = dx * side.getOffsetX() + dz * side.getOffsetZ();
            int v = dx * forward.getOffsetX() + dz * forward.getOffsetZ();
            return u >= -HALF && u < HALF && v >= 0 && v < DEPTH && h >= 0 && h <= HEIGHT;
        }

        private void say(String text) {
            PlayerEntity player = owner == null ? null : world.getPlayerByUuid(owner);
            if (player != null) player.sendMessage(Text.literal(text), true);
        }

        private boolean set(BlockPos p, BlockState state) {
            BlockState old = world.getBlockState(p);
            if (old == state || old.isOf(Blocks.BEDROCK)) return false;
            world.setBlockState(p.toImmutable(), state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
            return true;
        }

        /** Одна порция работы. true — закончено. */
        boolean step() {
            if (chunk < chunks.size()) {
                for (int i = 0; i < 4 && chunk < chunks.size(); i++, chunk++) {
                    var loaded = world.getChunk((int) chunks.get(chunk)[0], (int) chunks.get(chunk)[1]);
                    for (BlockPos p : loaded.getBlockEntityPositions()) {
                        if (inside(p)) {
                            say("§cНа участке есть сундук или механизм (" + p.getX() + " " + p.getY() + " "
                                + p.getZ() + "). Стройка отменена");
                            return true;
                        }
                    }
                }
                say("Проверка участка: " + 100 * chunk / chunks.size() + "%");
                return false;
            }
            int checks = 0, sets = 0;
            while (column < HALF * 2 * DEPTH && checks < 60000 && sets < 3000) {
                BlockPos p = pos(column % (HALF * 2) - HALF, height, column / (HALF * 2));
                BlockState old = world.getBlockState(p);
                checks++;
                if (height < 0) { // под площадкой засыпаем ямы и воду
                    if ((old.isAir() || !old.getFluidState().isEmpty()) && set(p, Blocks.STONE.getDefaultState())) sets++;
                } else if (!old.isAir() && set(p, Blocks.AIR.getDefaultState())) {
                    sets++;
                }
                if (++height > HEIGHT) {
                    height = -3;
                    column++;
                }
            }
            if (column < HALF * 2 * DEPTH) {
                say("Расчистка: " + 100 * column / (HALF * 2 * DEPTH) + "%");
                return false;
            }
            while (fill < fills.size() && sets < 3000 && checks < 60000) {
                Fill f = fills.get(fill);
                long w = f.u1 - f.u0 + 1, tall = f.h1 - f.h0 + 1, total = w * tall * (f.v1 - f.v0 + 1);
                BlockPos p = pos(f.u0 + (int) (index % w), f.h0 + (int) (index / w % tall),
                    f.v0 + (int) (index / w / tall));
                checks++;
                if (set(p, f.state.rotate(rotation))) sets++;
                if (f.state.getBlock() instanceof Pipes.PipeBlock) pipes.add(p.toImmutable());
                if (++index >= total) {
                    index = 0;
                    fill++;
                }
            }
            if (fill < fills.size()) {
                say("Стройка: " + 100 * fill / fills.size() + "%");
                return false;
            }
            for (BlockPos pipe : pipes) {
                if (world.getBlockState(pipe).getBlock() instanceof Pipes.PipeBlock block) {
                    set(pipe, block.connected(world, pipe));
                }
            }
            say("§aЗавод построен");
            return true;
        }
    }

    static final class RefineryItem extends Item {
        RefineryItem(Settings settings) { super(settings); }

        @Override public ActionResult useOnBlock(ItemUsageContext context) {
            PlayerEntity player = context.getPlayer();
            if (player == null || !(context.getWorld() instanceof ServerWorld world)) return ActionResult.SUCCESS;
            BlockPos pos = context.getBlockPos();
            if (!player.isCreative()) {
                player.sendMessage(Text.literal("Завод ставится только в творческом режиме"), false);
            } else if (pos.getY() < world.getBottomY() + 3 || pos.getY() + HEIGHT >= world.getTopY()) {
                player.sendMessage(Text.literal("Слишком высоко или низко для завода"), false);
            } else if (building()) {
                player.sendMessage(Text.literal("Один завод уже строится, подожди"), false);
            } else if (!pos.equals(CONFIRM.get(player.getUuid()))) {
                CONFIRM.put(player.getUuid(), pos.toImmutable());
                player.sendMessage(Text.literal("§eЗавод снесёт всё на участке 250×250 вперёд от этой точки "
                    + "(по 125 в стороны) и на 50 вверх. Сделай копию мира. Нажми по этому же блоку ещё раз."), false);
            } else {
                CONFIRM.remove(player.getUuid());
                start(world, pos, context.getHorizontalPlayerFacing(), player);
            }
            return ActionResult.SUCCESS;
        }
    }
}
