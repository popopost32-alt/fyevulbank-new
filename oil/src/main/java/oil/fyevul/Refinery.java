package oil.fyevul;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.block.enums.DoubleBlockHalf;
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
 * Нефтеперерабатывающий завод 150×150, высотой до 50: ворота, стоянка, сквер, контора, главный цех
 * со станками и трубами, шаровые и лежачие ёмкости, колонны и дымовые трубы. Строится постепенно, по частям каждый тик.
 */
final class Refinery {
    private Refinery() {}

    static final int HALF = 75, DEPTH = 150, HEIGHT = 50;

    /** Заполнение параллелепипеда: u — вбок (−75..74), h — вверх, v — от игрока (0..149). */
    record Fill(int u0, int h0, int v0, int u1, int h1, int v1, BlockState state) {}

    /** Форма: принадлежит ли клетка телу. Строится только оболочка, поэтому без щелей. */
    private interface Solid { boolean in(int u, int h, int v); }

    private static final class Plan {
        final List<Fill> fills = new ArrayList<>();

        void state(int u, int h, int v, BlockState state) { fills.add(new Fill(u, h, v, u, h, v, state)); }

        void fill(int u0, int h0, int v0, int u1, int h1, int v1, BlockState state) {
            if (u1 < u0 || h1 < h0 || v1 < v0) return; // пустой слой
            fills.add(new Fill(u0, h0, v0, u1, h1, v1, state));
        }

        void box(int u0, int h0, int v0, int u1, int h1, int v1, Block block) {
            fill(u0, h0, v0, u1, h1, v1, block.getDefaultState());
        }

        /** Оболочка тела; caps = false — без крышки и дна (для открытой трубы). */
        void shell(int u0, int h0, int v0, int u1, int h1, int v1, Solid body, boolean caps,
                   IntFunction<Block> paint) {
            for (int h = h0; h <= h1; h++) {
                for (int v = v0; v <= v1; v++) {
                    int from = Integer.MIN_VALUE;
                    for (int u = u0; u <= u1 + 1; u++) {
                        boolean edge = u <= u1 && body.in(u, h, v) && (!body.in(u - 1, h, v) || !body.in(u + 1, h, v)
                            || !body.in(u, h, v - 1) || !body.in(u, h, v + 1)
                            || caps && (!body.in(u, h - 1, v) || !body.in(u, h + 1, v)));
                        if (edge && from == Integer.MIN_VALUE) from = u;
                        if (!edge && from != Integer.MIN_VALUE) {
                            box(from, h, v, u - 1, h, v, paint.apply(h));
                            from = Integer.MIN_VALUE;
                        }
                    }
                }
            }
        }

        /** Конструкция мода, повёрнутая «от ворот», вместе со всеми частями. */
        void building(int u, int v, Big.Core core) {
            state(u, 1, v, core.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH));
            for (BlockPos cell : Big.cells(core.kind, Direction.SOUTH)) {
                state(u + cell.getX(), 1 + cell.getY(), v + cell.getZ(), Oil.PART.getDefaultState());
            }
        }

        private static boolean disc(double du, double dv, double r) { return du * du + dv * dv <= (r + 0.4) * (r + 0.4); }

        /** Вертикальный цилиндр с куполом высотой dome. */
        void domed(int cu, int cv, int r, int height, int dome, IntFunction<Block> paint) {
            shell(cu - r, 1, cv - r, cu + r, height + dome, cv + r, (u, h, v) -> {
                if (h < 1) return true;
                if (h > height + dome) return false;
                double rise = Math.max(0, h - height) / (dome + 0.5);
                return disc(u - cu, v - cv, r * Math.sqrt(Math.max(0, 1 - rise * rise)));
            }, true, paint);
        }

        /** Шаровой резервуар на опорах с поясом обслуживания и трубой. */
        void sphere(int cu, int ch, int cv, int r) {
            shell(cu - r, ch - r, cv - r, cu + r, ch + r, cv + r,
                (u, h, v) -> disc(Math.hypot(u - cu, h - ch), v - cv, r), true,
                h -> h == ch + 3 || h == ch - 3 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.WHITE_CONCRETE);
            for (int i = 0; i < 8; i++) {
                int u = cu + (int) Math.round((r - 1) * Math.cos(Math.PI * i / 4));
                int v = cv + (int) Math.round((r - 1) * Math.sin(Math.PI * i / 4));
                box(u, 1, v, u, ch - 2, v, Blocks.POLISHED_BLACKSTONE_WALL);
            }
            shell(cu - r - 2, ch, cv - r - 2, cu + r + 2, ch, cv + r + 2,
                (u, h, v) -> disc(u - cu, v - cv, r + 1) && !disc(u - cu, v - cv, r), false, h -> Blocks.POLISHED_DEEPSLATE);
            box(cu, ch + r + 1, cv, cu, ch + r + 2, cv, Blocks.IRON_BLOCK);
            box(cu, ch + r + 2, cv - r - 2, cu, ch + r + 2, cv, Blocks.IRON_BLOCK);
            box(cu, 1, cv - r - 2, cu, ch + r + 1, cv - r - 2, Blocks.IRON_BLOCK);
            box(cu - 3, 0, cv - 3, cu + 3, 0, cv + 3, Blocks.DEEPSLATE_TILES);
        }

        /** Лежачая цистерна вдоль u с круглыми торцами, опорами и мостиком. */
        void vessel(int u0, int u1, int ch, int cv, int r) {
            shell(u0, ch - r, cv - r, u1, ch + r, cv + r, (u, h, v) -> {
                if (u < u0 || u > u1) return false;
                double d = Math.min(u - u0, u1 - u), cap = 6;
                double radius = d >= cap ? r : r * Math.sqrt(1 - (cap - d) * (cap - d) / (cap * cap * 1.4));
                return disc(h - ch, v - cv, radius);
            }, true, h -> h == ch ? Blocks.RED_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
            for (int u = u0 + 9; u <= u1 - 9; u += 15) {
                box(u, 1, cv - r + 3, u + 1, ch - r + 1, cv + r - 3, Blocks.DEEPSLATE_BRICKS);
                box(u, ch + r + 1, cv, u, ch + r + 3, cv, Blocks.IRON_BLOCK);
            }
            box(u0 + 9, ch + r + 3, cv, u1 - 9, ch + r + 3, cv, Blocks.IRON_BLOCK);
            box(u0, 6, cv - r - 3, u1, 6, cv - r - 1, Blocks.POLISHED_DEEPSLATE);
            for (int u = u0; u <= u1; u += 4) {
                box(u, 1, cv - r - 3, u, 5, cv - r - 3, Blocks.POLISHED_BLACKSTONE_WALL);
                box(u, 7, cv - r - 3, u, 7, cv - r - 3, Blocks.POLISHED_BLACKSTONE_WALL);
            }
        }

        /** Ректификационная колонна со стальными площадками. */
        void column(int cu, int cv, int r, int height) {
            domed(cu, cv, r, height, 3, h -> h % 16 == 12 ? Blocks.ORANGE_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
            for (int h = 8; h < height; h += 8) {
                shell(cu - r - 2, h, cv - r - 2, cu + r + 2, h, cv + r + 2,
                    (u, y, v) -> disc(u - cu, v - cv, r + 2) && !disc(u - cu, v - cv, r), false,
                    y -> Blocks.POLISHED_DEEPSLATE);
                for (int[] at : new int[][] {{r + 2, 0}, {-r - 2, 0}, {0, r + 2}, {0, -r - 2}}) {
                    box(cu + at[0], h + 1, cv + at[1], cu + at[0], h + 1, cv + at[1], Blocks.POLISHED_BLACKSTONE_WALL);
                }
            }
            for (int du : new int[] {-r - 2, r + 2}) {
                for (int dv : new int[] {-r - 2, r + 2}) box(cu + du, 1, cv + dv, cu + du, height - 6, cv + dv, Blocks.POLISHED_BLACKSTONE);
            }
            box(cu, height + 4, cv, cu, height + 5, cv, Blocks.IRON_BLOCK);
            box(cu, height + 5, cv - r - 3, cu, height + 5, cv, Blocks.IRON_BLOCK);
            box(cu, 1, cv - r - 3, cu, height + 4, cv - r - 3, Blocks.IRON_BLOCK);
        }

        void chimney(int cu, int cv) {
            shell(cu - 3, 1, cv - 3, cu + 3, 45, cv + 3, (u, h, v) -> disc(u - cu, v - cv, h < 16 ? 3 : 2), false,
                h -> h <= 3 ? Blocks.STONE_BRICKS : (h / 6) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.RED_CONCRETE);
            shell(cu - 2, 45, cv - 2, cu + 2, 45, cv + 2, (u, h, v) -> disc(u - cu, v - cv, 2), false, h -> Blocks.STONE_BRICKS);
            box(cu - 1, 45, cv - 1, cu + 1, 45, cv + 1, Blocks.STONE_BRICKS);
            for (int[] at : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                box(cu + at[0], 46, cv + at[1], cu + at[0], 46, cv + at[1], Oil.CHIMNEY);
            }
        }

        void walls(int u0, int v0, int u1, int v1, int h0, int h1, Block block) {
            box(u0, h0, v0, u1, h1, v0, block);
            box(u0, h0, v1, u1, h1, v1, block);
            box(u0, h0, v0, u0, h1, v1, block);
            box(u1, h0, v0, u1, h1, v1, block);
        }

        /** Цех: цоколь, высокие окна между пилястрами, пилообразная крыша из ступеней. */
        void hall(int u0, int v0, int u1, int v1, int height) {
            box(u0, 0, v0, u1, 0, v1, Blocks.SMOOTH_STONE);
            for (int u = u0 + 5; u < u1; u += 8) {
                for (int v = v0 + 2; v < v1; v += 8) box(u, 0, v, u, 0, v, Blocks.SEA_LANTERN);
            }
            walls(u0, v0, u1, v1, 1, height, Blocks.BRICKS);
            walls(u0, v0, u1, v1, 1, 2, Blocks.DEEPSLATE_BRICKS);
            walls(u0, v0, u1, v1, height - 1, height, Blocks.STONE_BRICKS);
            for (int u = u0; u <= u1; u++) {
                int at = (u - u0) % 6;
                for (int v : new int[] {v0, v1}) {
                    if (at == 0 || u == u1) box(u, 1, v, u, height, v, Blocks.STONE_BRICKS);
                    else if (at >= 2 && at <= 4) box(u, 4, v, u, height - 4, v, Blocks.LIGHT_BLUE_STAINED_GLASS);
                }
            }
            for (int v = v0; v <= v1; v++) {
                int at = (v - v0) % 6;
                for (int u : new int[] {u0, u1}) {
                    if (at == 0 || v == v1) box(u, 1, v, u, height, v, Blocks.STONE_BRICKS);
                    else if (at >= 2 && at <= 4) box(u, 4, v, u, height - 4, v, Blocks.LIGHT_BLUE_STAINED_GLASS);
                }
            }
            BlockState slope = Blocks.DEEPSLATE_TILE_STAIRS.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, Direction.SOUTH);
            for (int v = v0; v <= v1; v++) {
                int tooth = (v - v0) % 6;
                if (tooth < 5) {
                    int top = height + 1 + tooth;
                    fill(u0, top, v, u1, top, v, slope);
                    box(u0, height + 1, v, u0, top - 1, v, Blocks.BRICKS);
                    box(u1, height + 1, v, u1, top - 1, v, Blocks.BRICKS);
                } else {
                    box(u0, height + 1, v, u1, height + 5, v, Blocks.BRICKS);
                    box(u0 + 1, height + 1, v, u1 - 1, height + 4, v, Blocks.GLASS);
                    box(u0, height + 5, v, u1, height + 5, v, Blocks.DEEPSLATE_TILES);
                }
            }
            int mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
            for (int v : new int[] {v0, v1}) {
                box(mu - 5, 1, v, mu + 5, 8, v, Blocks.POLISHED_BLACKSTONE);
                box(mu - 4, 1, v, mu + 4, 7, v, Blocks.AIR);
            }
            box(u1, 1, mv - 3, u1, 6, mv + 3, Blocks.AIR);
        }

        private void desk(int u, int h, int v) {
            BlockState top = Blocks.SPRUCE_SLAB.getDefaultState().with(Properties.SLAB_TYPE, SlabType.TOP);
            fill(u, h, v, u + 1, h, v, top);
            state(u, h, v + 1, Blocks.DARK_OAK_STAIRS.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.SOUTH));
            box(u + 1, h + 1, v, u + 1, h + 1, v, Blocks.LANTERN);
        }

        /** Контора: вход с дороги прямо в вестибюль и коридор, лестницы, кабинеты. */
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
                }
                for (int u = u0 + 8; u < u1; u += 8) {
                    if (floor < 10) box(u, floor + 5, mid, u, floor + 5, mid, Blocks.SEA_LANTERN);
                    for (int v : new int[] {v0 + 6, mid, v1 - 6}) {
                        state(u, floor + 4, v, Blocks.LANTERN.getDefaultState().with(Properties.HANGING, true));
                    }
                }
            }
            BlockState step = Blocks.STONE_BRICK_STAIRS.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.EAST);
            for (int floor = 0; floor <= 5; floor += 5) {
                int lane = floor == 0 ? v0 + 2 : v1 - 3;
                box(u0 + 3, floor + 5, lane, u0 + 7, floor + 5, lane + 1, Blocks.AIR);
                for (int i = 0; i < 5; i++) fill(u0 + 3 + i, floor + 1 + i, lane, u0 + 3 + i, floor + 1 + i, lane + 1, step);
            }
            // фасад: цоколь, пилястры, парапет
            walls(u0, v0, u1, v1, 1, 1, Blocks.STONE_BRICKS);
            for (int u = u0; u <= u1; u++) {
                if ((u - u0) % 8 != 0 && u != u1) continue;
                box(u, 1, v0, u, 15, v0, Blocks.GRAY_CONCRETE);
                box(u, 1, v1, u, 15, v1, Blocks.GRAY_CONCRETE);
            }
            for (int v : new int[] {v0, v0 + 6, v1 - 6, v1}) {
                box(u0, 1, v, u0, 15, v, Blocks.GRAY_CONCRETE);
                box(u1, 1, v, u1, 15, v, Blocks.GRAY_CONCRETE);
            }
            walls(u0, v0, u1, v1, 16, 16, Blocks.GRAY_CONCRETE);
            // вход: двойная дверь в торце напротив коридора, козырёк и крыльцо
            box(u0, 1, mid - 2, u0, 4, mid + 1, Blocks.POLISHED_BLACKSTONE);
            for (int i = 0; i < 2; i++) {
                BlockState door = Blocks.DARK_OAK_DOOR.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.EAST)
                    .with(Properties.DOOR_HINGE, i == 0 ? DoorHinge.LEFT : DoorHinge.RIGHT);
                state(u0, 1, mid - 1 + i, door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
                state(u0, 2, mid - 1 + i, door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            }
            box(u0 - 3, 4, mid - 3, u0 - 1, 4, mid + 2, Blocks.RED_CONCRETE);
            box(u0 - 3, 1, mid - 3, u0 - 3, 3, mid - 3, Blocks.POLISHED_BLACKSTONE_WALL);
            box(u0 - 3, 1, mid + 2, u0 - 3, 3, mid + 2, Blocks.POLISHED_BLACKSTONE_WALL);
        }

        /** Крупные буквы из блоков, читаются со стороны ворот. */
        void sign(int u, int h, int v, Block block, String... rows) {
            for (int row = 0; row < rows.length; row++) {
                for (int col = 0; col < rows[row].length(); col++) {
                    if (rows[row].charAt(col) == '#') box(u - col, h - row, v, u - col, h - row, v, block);
                }
            }
        }

        void tree(int u, int v) {
            box(u, 0, v, u, 0, v, Blocks.DIRT);
            box(u, 1, v, u, 4, v, Blocks.OAK_LOG);
            BlockState leaves = Blocks.OAK_LEAVES.getDefaultState().with(Properties.PERSISTENT, true);
            for (int du = -2; du <= 2; du++) {
                for (int dv = -2; dv <= 2; dv++) {
                    for (int h = 3; h <= 7; h++) {
                        if (du * du + dv * dv + (h - 5) * (h - 5) <= 6 && (du != 0 || dv != 0 || h > 4)) {
                            state(u + du, h, v + dv, leaves);
                        }
                    }
                }
            }
        }

        void lamp(int u, int v) {
            box(u, 1, v, u, 4, v, Blocks.POLISHED_BLACKSTONE_WALL);
            box(u, 5, v, u, 5, v, Blocks.SEA_LANTERN);
            box(u, 6, v, u, 6, v, Blocks.POLISHED_DEEPSLATE_SLAB);
        }

        /** Машина на стоянке: длиной вдоль v. */
        void car(int u, int v, Block paint) {
            box(u, 1, v, u + 2, 1, v + 4, paint);
            for (int du : new int[] {0, 2}) for (int dv : new int[] {0, 4}) box(u + du, 1, v + dv, u + du, 1, v + dv, Blocks.BLACK_CONCRETE);
            box(u, 2, v + 1, u + 2, 2, v + 3, Blocks.BLACK_STAINED_GLASS);
            box(u, 3, v + 1, u + 2, 3, v + 2, paint);
        }

        void mark(int u0, int v0, int u1, int v1, int mark, Direction facing) {
            fill(u0, 0, v0, u1, 0, v1, Oil.ASPHALT.getDefaultState().with(Road.MARK, mark)
                .with(Properties.HORIZONTAL_FACING, facing));
        }
    }

    static final int MACHINE_V = 34, TANK_V = 46;

    static int machineU(int i) { return -67 + 13 * i; }

    static List<Fill> plan() {
        Plan p = new Plan();
        p.box(-75, 0, 0, 74, 0, 149, Blocks.GRASS_BLOCK);
        p.box(-73, 0, 72, -9, 0, 126, Blocks.LIGHT_GRAY_CONCRETE); // площадки под оборудование
        p.box(8, 0, 74, 70, 0, 134, Blocks.LIGHT_GRAY_CONCRETE);
        p.box(-73, 0, 24, -7, 0, 61, Blocks.SMOOTH_STONE);
        p.box(8, 0, 29, 66, 0, 59, Blocks.SMOOTH_STONE);

        // дороги из асфальта мода с разметкой
        p.mark(-4, 0, 4, 149, Road.NONE, Direction.NORTH);
        p.mark(-75, 63, 74, 69, Road.NONE, Direction.NORTH);
        p.mark(4, 0, 4, 62, Road.EDGE, Direction.NORTH);
        p.mark(4, 70, 4, 149, Road.EDGE, Direction.NORTH);
        p.mark(-4, 0, -4, 62, Road.EDGE, Direction.SOUTH);
        p.mark(-4, 70, -4, 149, Road.EDGE, Direction.SOUTH);
        p.mark(0, 0, 0, 58, Road.DASHED, Direction.SOUTH);
        p.mark(0, 74, 0, 149, Road.DASHED, Direction.SOUTH);
        for (int[] part : new int[][] {{-75, -8}, {8, 74}}) {
            p.mark(part[0], 63, part[1], 63, Road.EDGE, Direction.WEST);
            p.mark(part[0], 69, part[1], 69, Road.EDGE, Direction.EAST);
            p.mark(part[0], 66, part[1], 66, Road.DASHED, Direction.EAST);
        }
        p.mark(-3, 59, 3, 61, Road.ZEBRA, Direction.SOUTH);
        p.mark(-3, 71, 3, 73, Road.ZEBRA, Direction.SOUTH);
        p.mark(-2, 52, -2, 52, Road.ARROW, Direction.SOUTH);
        p.mark(2, 80, 2, 80, Road.ARROW, Direction.NORTH);

        // стоянка
        p.mark(7, 4, 71, 28, Road.NONE, Direction.NORTH);
        p.mark(5, 14, 6, 18, Road.NONE, Direction.NORTH);
        for (int u = 8; u <= 68; u += 5) {
            p.mark(u, 5, u, 11, Road.LINE, Direction.SOUTH);
            p.mark(u, 20, u, 26, Road.LINE, Direction.SOUTH);
        }
        for (int u = 10; u <= 66; u += 15) p.mark(u, 12, u, 12, Road.PARKING, Direction.SOUTH);
        p.car(9, 6, Blocks.RED_CONCRETE);
        p.car(24, 6, Blocks.BLUE_CONCRETE);
        p.car(44, 21, Blocks.WHITE_CONCRETE);
        p.car(54, 6, Blocks.YELLOW_CONCRETE);
        p.car(19, 21, Blocks.LIGHT_GRAY_CONCRETE);

        // сквер перед цехом
        p.box(-60, 0, 14, -14, 0, 15, Blocks.SMOOTH_STONE);
        for (int u = -56; u <= -16; u += 10) {
            p.tree(u, 9);
            p.tree(u - 4, 20);
        }
        for (int u = -51; u <= -21; u += 10) {
            p.state(u, 1, 13, Blocks.SPRUCE_STAIRS.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
            p.state(u + 1, 1, 13, Blocks.SPRUCE_STAIRS.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.NORTH));
            p.box(u, 1, 17, u + 1, 1, 17, Blocks.FLOWERING_AZALEA_LEAVES);
        }
        // зелёные зоны за конторой и в глубине участка
        for (int v = 35; v <= 55; v += 10) p.tree(69, v);
        for (int u = 12; u <= 68; u += 9) p.tree(u, 143);
        for (int v = 76; v <= 132; v += 14) p.tree(72, v);
        for (int u = -68; u <= -12; u += 10) p.tree(u, 145);

        // забор и ворота
        BlockState alongU = Blocks.IRON_BARS.getDefaultState().with(Properties.EAST, true).with(Properties.WEST, true);
        BlockState alongV = Blocks.IRON_BARS.getDefaultState().with(Properties.NORTH, true).with(Properties.SOUTH, true);
        p.walls(-75, 0, 74, 149, 1, 1, Blocks.STONE_BRICKS);
        for (int v : new int[] {0, 149}) p.fill(-74, 2, v, 73, 3, v, alongU);
        for (int u : new int[] {-75, 74}) p.fill(u, 2, 1, u, 3, 148, alongV);
        for (int u = -75; u <= 74; u += 8) {
            p.box(u, 1, 0, u, 4, 0, Blocks.STONE_BRICKS);
            p.box(u, 1, 149, u, 4, 149, Blocks.STONE_BRICKS);
        }
        for (int v = 8; v < 149; v += 8) {
            p.box(-75, 1, v, -75, 4, v, Blocks.STONE_BRICKS);
            p.box(74, 1, v, 74, 4, v, Blocks.STONE_BRICKS);
        }
        p.box(-6, 1, 0, 6, 4, 0, Blocks.AIR);
        for (int u : new int[] {-8, 6}) p.box(u, 1, 0, u + 2, 8, 2, Blocks.STONE_BRICKS);
        p.box(-8, 9, 1, 8, 10, 1, Blocks.RED_CONCRETE);
        for (int u : new int[] {-5, 0, 5}) p.state(u, 8, 1, Blocks.LANTERN.getDefaultState().with(Properties.HANGING, true));
        p.box(-13, 0, 3, -8, 0, 8, Blocks.SMOOTH_STONE); // проходная
        p.walls(-13, 3, -8, 8, 1, 4, Blocks.WHITE_CONCRETE);
        p.walls(-13, 3, -8, 8, 2, 3, Blocks.GLASS);
        p.box(-14, 5, 2, -7, 5, 9, Blocks.RED_CONCRETE);
        p.box(-8, 1, 5, -8, 2, 6, Blocks.AIR);
        for (int v = 10; v <= 138; v += 16) {
            if (v > 55 && v < 80) continue;
            p.lamp(-6, v);
            p.lamp(6, v);
        }
        for (int u = -66; u <= 66; u += 22) {
            if (u != 0) {
                p.lamp(u, 61);
                p.lamp(u, 71);
            }
        }

        p.office(16, 32, 62, 56);
        p.box(5, 0, 41, 15, 0, 46, Blocks.POLISHED_ANDESITE); // дорожка к двери
        p.sign(56, 21, 33, Blocks.RED_CONCRETE, // ФЬЕВУЛ
            "..#...#.....#####.####..#...#...###", ".###..#.....#.....#...#.#...#..#..#",
            "#.#.#.####..####..####...####..#..#", ".###..#...#.#.....#...#.....#..#..#",
            "..#...####..#####.####..####..#...#");
        p.box(21, 16, 33, 57, 16, 33, Blocks.GRAY_CONCRETE);

        p.sphere(20, 13, 88, 8);
        p.sphere(40, 13, 88, 8);
        p.sphere(60, 13, 88, 8);
        for (int u : new int[] {25, 51}) {
            p.domed(u, 119, 11, 10, 4, h -> h == 6 ? Blocks.BLUE_CONCRETE : Blocks.WHITE_CONCRETE);
            p.box(u, 15, 119, u, 16, 119, Blocks.IRON_BLOCK);
        }
        p.vessel(-68, -20, 16, 86, 9);
        for (int u = -62; u <= -30; u += 16) p.column(u, 110, 4, 36);
        p.chimney(-58, 134);
        p.chimney(-40, 134);
        // эстакада труб над дорогой
        for (int u = -68; u <= 68; u += 12) {
            if (Math.abs(u) > 6) p.box(u, 1, 74, u, 8, 74, Blocks.POLISHED_BLACKSTONE);
        }
        p.box(-68, 9, 74, 68, 9, 74, Blocks.IRON_BLOCK);
        p.box(-68, 9, 75, 68, 9, 75, Blocks.ORANGE_TERRACOTTA);

        // главный цех: станки, башни и уже проложенные трубы
        p.hall(-72, 28, -8, 58, 22);
        p.walls(-41, 52, -25, 57, 1, 4, Blocks.WHITE_CONCRETE); // операторская
        p.walls(-41, 52, -25, 57, 2, 3, Blocks.GLASS);
        p.box(-41, 5, 52, -25, 5, 57, Blocks.GRAY_CONCRETE);
        p.box(-34, 1, 52, -32, 3, 52, Blocks.AIR);
        p.desk(-39, 1, 54);
        p.desk(-30, 1, 54);
        Block oil = Oil.PIPES[0];
        p.box(-71, 1, 6, -71, 1, MACHINE_V - 1, oil); // начало трубы — сюда подводят нефть
        p.box(-70, 1, 15, -68, 1, 15, oil);
        p.box(-70, 1, MACHINE_V - 1, machineU(4), 1, MACHINE_V - 1, oil);
        p.building(-68, 16, Oil.TANK);
        for (int i = 0; i < 5; i++) {
            int u = machineU(i);
            p.building(u, MACHINE_V, Oil.MACHINES[i]);
            Block pipe = Oil.PIPES[i + 1];
            p.box(u + 1, 1, MACHINE_V, u + 4, 1, MACHINE_V, pipe);
            p.box(u + 4, 1, MACHINE_V + 1, u + 4, 1, TANK_V - 1, pipe);
            p.building(u + 4, TANK_V, Oil.TANK);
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
                player.sendMessage(Text.literal("§eЗавод снесёт всё на участке 150×150 вперёд от этой точки "
                    + "(по 75 в стороны) и на 50 вверх. Сделай копию мира. Нажми по этому же блоку ещё раз."), false);
            } else {
                CONFIRM.remove(player.getUuid());
                start(world, pos, context.getHorizontalPlayerFacing(), player);
            }
            return ActionResult.SUCCESS;
        }
    }
}
