package mine.fyevul;

import java.util.LinkedHashMap;
import java.util.Map;
import mine.fyevul.Furnace.Cell;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

/** Чертежи печей. u — вбок, h — высота, v — вглубь от пульта. */
final class Plans {
    private final Map<Cell, Block> p = new LinkedHashMap<>();

    private void set(int u, int h, int v, Block block) { p.put(new Cell(u, h, v), block); }

    private void box(int u0, int h0, int v0, int u1, int h1, int v1, Block block) {
        for (int u = u0; u <= u1; u++) {
            for (int h = h0; h <= h1; h++) {
                for (int v = v0; v <= v1; v++) set(u, h, v, block);
            }
        }
    }

    /** Кольцо или круг (inner = 0) на одной высоте. */
    private void ring(int cu, int cv, double inner, double outer, int h, Block block) {
        int n = (int) Math.ceil(outer);
        for (int u = -n; u <= n; u++) {
            for (int v = -n; v <= n; v++) {
                double d = Math.hypot(u, v);
                if (d <= outer && d >= inner) set(cu + u, h, cv + v, block);
            }
        }
    }

    private void cyl(int cu, int cv, double r, int h0, int h1, Block block) {
        for (int h = h0; h <= h1; h++) ring(cu, cv, 0, r, h, block);
    }

    /** Наклонная труба или балка; thick — сечение 2×2. */
    private void line(int u0, int h0, int v0, int u1, int h1, int v1, boolean thick, Block block) {
        int n = Math.max(1, Math.max(Math.abs(u1 - u0), Math.max(Math.abs(h1 - h0), Math.abs(v1 - v0))));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            int u = (int) Math.round(u0 + (u1 - u0) * t), h = (int) Math.round(h0 + (h1 - h0) * t);
            int v = (int) Math.round(v0 + (v1 - v0) * t);
            set(u, h, v, block);
            if (thick) {
                set(u + 1, h, v, block);
                set(u, h, v + 1, block);
                set(u, h - 1, v, block);
            }
        }
    }

    private void chimney(int u, int v, double r, int top) {
        for (int h = 1; h <= top; h++) {
            ring(u, v, 0, r, h, h > top - 12 && ((top - h) / 3) % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
        }
        set(u, top + 1, v, Blocks.HAY_BLOCK);
        set(u, top + 2, v, Blocks.CAMPFIRE);
    }

    /** Общая часть цеха: пол, задняя стена, кран, нагревательная печь и рольганг. */
    private static Plans mill(int craneU, int tableEnd) {
        Plans b = new Plans();
        b.box(-17, 0, 0, 17, 0, 15, Blocks.SMOOTH_STONE);
        b.box(-17, 0, 2, 17, 0, 2, Blocks.YELLOW_CONCRETE);
        for (int u = -17; u <= 17; u++) {
            for (int h = 1; h <= 10; h++) {
                b.set(u, h, 15, (u + 17) % 6 == 0 ? Blocks.LIGHT_GRAY_CONCRETE : h >= 4 && h <= 7
                    ? Blocks.LIGHT_BLUE_STAINED_GLASS_PANE : h == 10 ? Blocks.BLUE_CONCRETE : Blocks.WHITE_CONCRETE);
            }
        }
        b.box(-17, 11, 12, 17, 11, 15, Blocks.LIGHT_GRAY_CONCRETE);
        for (int u : new int[] {-17, -9, 9, 17}) b.box(u, 1, 3, u, 10, 3, Blocks.POLISHED_DEEPSLATE_WALL);
        b.box(-17, 11, 3, 17, 11, 3, Blocks.POLISHED_DEEPSLATE);
        b.box(craneU, 12, 3, craneU, 12, 12, Blocks.YELLOW_CONCRETE); // мостовой кран
        b.box(craneU, 10, 8, craneU, 11, 8, Blocks.CHAIN);
        b.set(craneU, 9, 8, Blocks.IRON_BLOCK);
        b.box(-16, 1, 5, -11, 6, 11, Blocks.BRICKS); // нагревательная печь
        b.box(-16, 4, 5, -11, 4, 11, Blocks.POLISHED_DEEPSLATE);
        b.box(-16, 7, 6, -11, 7, 10, Blocks.IRON_BLOCK);
        b.box(-11, 3, 7, -11, 3, 9, Blocks.MAGMA_BLOCK);
        b.chimney(-14, 13, 1.2, 18);
        for (int u = -10; u <= tableEnd; u += 2) {
            b.box(u, 1, 6, u, 1, 6, Blocks.POLISHED_DEEPSLATE_WALL);
            b.box(u, 1, 10, u, 1, 10, Blocks.POLISHED_DEEPSLATE_WALL);
            b.box(u, 2, 6, u, 2, 10, Blocks.POLISHED_BASALT);
        }
        b.box(-10, 2, 5, tableEnd, 2, 5, Blocks.POLISHED_DEEPSLATE_SLAB);
        b.box(-10, 2, 11, tableEnd, 2, 11, Blocks.POLISHED_DEEPSLATE_SLAB);
        return b;
    }

    /** Вертикальный рулон: кольцо в плоскости u–h. */
    private void coil(int cu, int ch, int v0, int v1, double r, Block block) {
        for (int du = -3; du <= 3; du++) {
            for (int dh = -3; dh <= 3; dh++) {
                double d = Math.hypot(du, dh);
                if (d <= r && d >= 0.9) box(cu + du, ch + dh, v0, cu + du, ch + dh, v1, block);
            }
        }
        box(cu, ch, v0, cu, ch, v1, Blocks.GRAY_CONCRETE);
    }

    /** Листопрокатный стан: три клети с валками, моталка с рулоном, стопки листов. */
    static Map<Cell, Block> sheetMill() {
        Plans b = mill(3, 11);
        b.box(-10, 3, 7, -7, 3, 9, Blocks.MAGMA_BLOCK); // раскалённый сляб
        b.box(-2, 3, 7, 11, 3, 9, Blocks.SMOOTH_STONE_SLAB); // прокатанный лист
        for (int u : new int[] {-5, 0, 5}) {
            b.box(u, 1, 4, u + 1, 9, 5, Blocks.BLUE_CONCRETE);
            b.box(u, 1, 11, u + 1, 9, 12, Blocks.BLUE_CONCRETE);
            b.box(u, 8, 6, u + 1, 9, 10, Blocks.BLUE_CONCRETE);
            b.box(u, 4, 6, u, 5, 10, Blocks.IRON_BLOCK);
            b.box(u, 6, 6, u, 6, 10, Blocks.POLISHED_BASALT);
            b.set(u, 10, 4, Blocks.LIGHTNING_ROD);
            b.set(u, 10, 12, Blocks.LIGHTNING_ROD);
            b.box(u, 1, 13, u + 1, 3, 14, Blocks.GRAY_CONCRETE); // привод
        }
        b.coil(14, 3, 7, 9, 2.6, Blocks.IRON_BLOCK);
        b.box(14, 1, 6, 14, 2, 6, Blocks.POLISHED_DEEPSLATE);
        b.box(14, 1, 10, 14, 2, 10, Blocks.POLISHED_DEEPSLATE);
        b.coil(13, 2, 0, 1, 1.5, Blocks.IRON_BLOCK);
        b.box(5, 1, 0, 9, 1, 1, Blocks.SMOOTH_STONE_SLAB);
        b.box(-10, 1, 0, -7, 1, 1, Blocks.IRON_BLOCK); // заготовки
        return b.p;
    }

    /** Прутковый стан: цепочка малых клетей, холодильник и пакеты прутков. */
    static Map<Cell, Block> rodMill() {
        Plans b = mill(12, 5);
        b.box(-10, 3, 8, -4, 3, 8, Blocks.ORANGE_CARPET); // раскалённый пруток
        b.box(-3, 3, 8, 5, 3, 8, Blocks.RED_CARPET);
        for (int u : new int[] {-8, -4, 0, 4}) {
            b.box(u, 1, 4, u, 5, 5, Blocks.CYAN_TERRACOTTA);
            b.box(u, 1, 11, u, 5, 12, Blocks.CYAN_TERRACOTTA);
            b.box(u, 5, 6, u, 5, 10, Blocks.CYAN_TERRACOTTA);
            b.box(u, 4, 7, u, 4, 9, Blocks.IRON_BLOCK);
            b.box(u, 1, 13, u, 2, 14, Blocks.ORANGE_CONCRETE); // моторы
        }
        for (int u : new int[] {-6, -2, 2}) {
            b.box(u, 3, 7, u, 4, 7, Blocks.IRON_BLOCK); // вертикальные валки
            b.box(u, 3, 9, u, 4, 9, Blocks.IRON_BLOCK);
        }
        for (int u : new int[] {7, 11, 15}) b.box(u, 1, 4, u, 1, 12, Blocks.POLISHED_DEEPSLATE_WALL);
        for (int v = 4; v <= 12; v += 2) b.box(7, 2, v, 16, 2, v, Blocks.END_ROD); // холодильник
        for (int u : new int[] {3, 11}) {
            b.box(u, 1, 0, u + 4, 2, 1, Blocks.END_ROD);
            b.box(u + 2, 1, 0, u + 2, 2, 1, Blocks.IRON_BLOCK); // обвязка пакета
        }
        return b.p;
    }

    /** Доменная печь: горн, заплечики, шахта, колошник, башня, газоотводы, пылеуловитель, скип, кауперы. */
    static Map<Cell, Block> blast() {
        Plans b = new Plans();
        final int cv = 10;
        b.box(-15, 0, 0, 15, 0, 27, Blocks.SMOOTH_STONE);
        // корпус печи
        for (int h = 1; h <= 28; h++) {
            double r = h <= 3 ? 4.3 : h <= 7 ? 4.3 + (h - 3) * 0.22 : h <= 9 ? 5.3
                : h <= 24 ? 5.1 - (h - 9) * 0.12 : h <= 27 ? 2.9 : 2.2;
            Block shell = h <= 3 ? Blocks.DEEPSLATE_BRICKS : h == 4 || h % 4 == 1 ? Blocks.POLISHED_DEEPSLATE
                : h > 24 ? Blocks.GRAY_CONCRETE : Blocks.BROWN_TERRACOTTA;
            b.ring(0, cv, 0, r, h, shell);
        }
        // кольцевой воздухопровод и фурмы
        b.ring(0, cv, 5.8, 6.7, 7, Blocks.WAXED_CUT_COPPER);
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
            int far = d[0] != 0 && d[1] != 0 ? 4 : 6;
            b.line(d[0] * far, 6, cv + d[1] * far, d[0] * (far - 1), 4, cv + d[1] * (far - 1), false,
                Blocks.WAXED_COPPER_BLOCK);
        }
        // металлическая башня с площадками и ограждениями
        for (int u : new int[] {-7, 7}) {
            for (int v : new int[] {cv - 7, cv + 7}) b.box(u, 1, v, u, 30, v, Blocks.POLISHED_DEEPSLATE_WALL);
        }
        for (int h : new int[] {11, 19, 26}) {
            double r = h == 11 ? 5.0 : h == 19 ? 4.0 : 3.0;
            b.ring(0, cv, r, r + 2, h, Blocks.POLISHED_DEEPSLATE_SLAB);
            b.ring(0, cv, r + 1.2, r + 2, h + 1, Blocks.IRON_BARS);
            for (int i = -7; i <= 7; i++) {
                b.set(i, h, cv - 7, Blocks.POLISHED_DEEPSLATE_SLAB);
                b.set(i, h, cv + 7, Blocks.POLISHED_DEEPSLATE_SLAB);
                b.set(-7, h, cv + i, Blocks.POLISHED_DEEPSLATE_SLAB);
                b.set(7, h, cv + i, Blocks.POLISHED_DEEPSLATE_SLAB);
            }
        }
        // четыре газоотвода сходятся вверху
        for (int u : new int[] {-2, 2}) {
            for (int v : new int[] {-2, 2}) {
                b.box(u, 27, cv + v, u, 33, cv + v, Blocks.GRAY_CONCRETE);
                b.line(u, 33, cv + v, 0, 36, cv, false, Blocks.GRAY_CONCRETE);
            }
        }
        b.box(-1, 36, cv - 1, 1, 37, cv + 1, Blocks.GRAY_TERRACOTTA);
        b.box(0, 38, cv, 0, 39, cv, Blocks.LIGHTNING_ROD);
        // пылеуловитель и наклонный газопровод к нему
        for (int u : new int[] {-13, -9}) {
            for (int v : new int[] {cv, cv + 4}) b.box(u, 1, v, u, 6, v, Blocks.POLISHED_DEEPSLATE_WALL);
        }
        for (int h = 4; h <= 8; h++) b.ring(-11, cv + 2, 0, 0.6 + (h - 4) * 0.6, h, Blocks.GRAY_TERRACOTTA);
        b.cyl(-11, cv + 2, 3.2, 9, 16, Blocks.GRAY_TERRACOTTA);
        b.ring(-11, cv + 2, 0, 3.4, 12, Blocks.POLISHED_DEEPSLATE);
        b.cyl(-11, cv + 2, 2.3, 17, 17, Blocks.GRAY_CONCRETE);
        b.cyl(-11, cv + 2, 1.4, 18, 18, Blocks.GRAY_CONCRETE);
        b.line(0, 36, cv, -11, 20, cv + 2, true, Blocks.GRAY_CONCRETE);
        b.box(-11, 19, cv + 2, -11, 20, cv + 2, Blocks.GRAY_CONCRETE);
        // скиповый подъёмник с вагонеткой
        for (int v : new int[] {cv - 1, cv + 1}) b.line(15, 1, v, 3, 30, v, false, Blocks.POLISHED_BLACKSTONE);
        for (int i = 1; i < 10; i++) b.set(15 - (i * 12 + 5) / 10, 1 + i * 29 / 10, cv, Blocks.IRON_BARS);
        b.box(8, 18, cv, 9, 19, cv, Blocks.WAXED_EXPOSED_COPPER);
        b.box(9, 1, cv - 1, 9, 13, cv - 1, Blocks.POLISHED_DEEPSLATE_WALL);
        b.box(9, 1, cv + 1, 9, 13, cv + 1, Blocks.POLISHED_DEEPSLATE_WALL);
        b.box(13, 1, cv - 3, 15, 2, cv + 3, Blocks.DEEPSLATE_BRICKS); // бункер загрузки
        // три каупера (воздухонагревателя) с куполами
        for (int u : new int[] {-8, 0, 8}) {
            b.cyl(u, 23, 3.2, 1, 19, Blocks.LIGHT_GRAY_CONCRETE);
            for (int h : new int[] {5, 11, 17}) b.ring(u, 23, 0, 3.3, h, Blocks.POLISHED_ANDESITE);
            b.cyl(u, 23, 3.4, 20, 20, Blocks.IRON_BLOCK);
            b.cyl(u, 23, 2.8, 21, 21, Blocks.LIGHT_GRAY_CONCRETE);
            b.cyl(u, 23, 2.0, 22, 22, Blocks.LIGHT_GRAY_CONCRETE);
            b.cyl(u, 23, 1.0, 23, 23, Blocks.LIGHT_GRAY_CONCRETE);
            b.line(u, 8, 20, u, 8, 19, false, Blocks.WAXED_CUT_COPPER);
        }
        b.line(-8, 8, 19, 8, 8, 19, false, Blocks.WAXED_CUT_COPPER); // горячее дутьё
        b.line(0, 8, 19, 0, 7, cv + 6, false, Blocks.WAXED_CUT_COPPER);
        b.chimney(12, 24, 1.5, 34);
        // литейный двор: навес, желоба с чугуном, чугуновоз
        for (int u : new int[] {-6, 6}) b.box(u, 1, 1, u, 5, 1, Blocks.POLISHED_DEEPSLATE_WALL);
        for (int i = 0; i < 4; i++) b.box(-6, 5 + i / 2, 1 + i, 6, 5 + i / 2, 1 + i, Blocks.GRAY_CONCRETE);
        b.box(-6, 5, 1, 6, 5, 1, Blocks.RED_TERRACOTTA);
        b.box(0, 0, 2, 0, 0, 6, Blocks.MAGMA_BLOCK);
        b.box(-9, 0, 3, -1, 0, 3, Blocks.MAGMA_BLOCK);
        b.box(-1, 1, 5, 1, 2, 5, Blocks.SHROOMLIGHT); // чугунная лётка
        b.box(-14, 1, 2, -10, 1, 2, Blocks.BLACK_CONCRETE);
        b.box(-14, 1, 4, -10, 1, 4, Blocks.BLACK_CONCRETE);
        b.box(-13, 2, 2, -11, 3, 4, Blocks.GRAY_TERRACOTTA);
        b.box(-14, 2, 3, -10, 3, 3, Blocks.GRAY_TERRACOTTA);
        b.set(-12, 3, 3, Blocks.MAGMA_BLOCK);
        return b.p;
    }

    /** Алюминиевый завод: электролизный цех, силосы глинозёма, газоочистка, подстанция, труба. */
    static Map<Cell, Block> potroom() {
        Plans b = new Plans();
        b.box(-16, 0, 0, 16, 0, 36, Blocks.SMOOTH_STONE);
        b.box(-2, 0, 0, 2, 0, 33, Blocks.GRAY_CONCRETE);
        // стены цеха с пилястрами и высокими окнами
        for (int v = 4; v <= 34; v++) {
            for (int u : new int[] {-9, 9}) {
                for (int h = 1; h <= 9; h++) {
                    Block wall = (v - 4) % 5 == 0 ? Blocks.LIGHT_GRAY_CONCRETE : h <= 2 ? Blocks.IRON_BARS
                        : h <= 7 && (v - 4) % 5 >= 2 && (v - 4) % 5 <= 3 ? Blocks.LIGHT_BLUE_STAINED_GLASS_PANE
                        : h == 9 ? Blocks.BLUE_CONCRETE : Blocks.WHITE_CONCRETE;
                    b.set(u, h, v, wall);
                }
            }
        }
        // двускатная крыша и аэрационный фонарь по всей длине
        for (int v = 4; v <= 34; v++) {
            for (int u = -10; u <= 10; u++) {
                int h = 10 + (10 - Math.abs(u)) / 3;
                if (Math.abs(u) > 2) b.set(u, h, v, Blocks.LIGHT_GRAY_CONCRETE);
            }
            for (int u : new int[] {-2, 2}) b.box(u, 13, v, u, 14, v, Blocks.IRON_BARS);
            b.box(-3, 15, v, 3, 15, v, Blocks.GRAY_CONCRETE);
            if (v % 5 == 4) b.box(-2, 13, v, -2, 14, v, Blocks.IRON_BLOCK);
            if (v % 5 == 4) b.box(2, 13, v, 2, 14, v, Blocks.IRON_BLOCK);
        }
        // торцы: сзади глухой, спереди большие ворота
        for (int v : new int[] {4, 34}) {
            for (int u = -9; u <= 9; u++) {
                for (int h = 1; h <= 9 + (10 - Math.abs(u)) / 3; h++) {
                    if (v == 4 && Math.abs(u) <= 6 && h <= 8) continue;
                    b.set(u, h, v, h == 9 ? Blocks.BLUE_CONCRETE : Blocks.WHITE_CONCRETE);
                }
            }
        }
        // два ряда электролизёров с анодными штангами и медными шинами
        for (int side : new int[] {-1, 1}) {
            for (int v = 7; v <= 31; v += 4) {
                for (int u = 3; u <= 6; u++) {
                    b.box(side * u, 1, v, side * u, 1, v + 2, Blocks.POLISHED_DEEPSLATE);
                    b.set(side * u, 2, v, Blocks.SMOOTH_STONE_SLAB);
                    b.set(side * u, 2, v + 1, Blocks.IRON_BLOCK);
                    b.set(side * u, 2, v + 2, Blocks.SMOOTH_STONE_SLAB);
                }
                b.set(side * 3, 2, v + 1, Blocks.SHROOMLIGHT);
                b.set(side * 4, 3, v + 1, Blocks.LIGHTNING_ROD);
                b.set(side * 5, 3, v + 1, Blocks.LIGHTNING_ROD);
            }
            b.box(side * 7, 1, 6, side * 7, 1, 33, Blocks.WAXED_CUT_COPPER);
            b.box(side * 8, 6, 5, side * 8, 6, 33, Blocks.POLISHED_DEEPSLATE); // подкрановый путь
        }
        b.box(-7, 7, 17, 7, 7, 17, Blocks.YELLOW_CONCRETE); // мостовой кран
        b.box(1, 5, 17, 1, 6, 17, Blocks.CHAIN);
        b.set(1, 4, 17, Blocks.IRON_BLOCK);
        // силосы глинозёма с конвейерной галереей
        for (int v : new int[] {10, 20}) {
            b.cyl(13, v, 3.2, 1, 17, Blocks.WHITE_CONCRETE);
            for (int h : new int[] {6, 12, 17}) b.ring(13, v, 0, 3.3, h, Blocks.LIGHT_GRAY_CONCRETE);
            b.cyl(13, v, 2.4, 18, 18, Blocks.LIGHT_GRAY_CONCRETE);
            b.cyl(13, v, 1.4, 19, 19, Blocks.LIGHT_GRAY_CONCRETE);
        }
        b.line(13, 21, 10, 13, 21, 20, true, Blocks.WAXED_OXIDIZED_COPPER);
        b.box(13, 20, 10, 13, 20, 10, Blocks.IRON_BLOCK);
        b.box(13, 20, 20, 13, 20, 20, Blocks.IRON_BLOCK);
        b.line(13, 21, 15, 7, 13, 15, false, Blocks.WAXED_OXIDIZED_COPPER);
        b.line(13, 1, 31, 13, 21, 20, false, Blocks.POLISHED_BLACKSTONE);
        // газоочистка: фильтры на опорах и газоходы
        for (int v : new int[] {12, 18, 24}) {
            for (int u : new int[] {-15, -12}) {
                b.box(u, 1, v, u, 3, v, Blocks.POLISHED_DEEPSLATE_WALL);
                b.box(u, 1, v + 3, u, 3, v + 3, Blocks.POLISHED_DEEPSLATE_WALL);
            }
            b.box(-15, 4, v, -12, 8, v + 3, Blocks.LIGHT_GRAY_TERRACOTTA);
            b.box(-15, 9, v, -12, 9, v + 3, Blocks.IRON_BARS);
            b.line(-10, 8, v + 1, -12, 7, v + 1, false, Blocks.GRAY_CONCRETE);
        }
        b.line(-14, 10, 13, -14, 10, 30, true, Blocks.GRAY_CONCRETE);
        b.chimney(-13, 31, 2.1, 36);
        // подстанция с трансформаторами за оградой
        for (int u = -16; u <= -10; u++) {
            b.set(u, 1, 1, Blocks.IRON_BARS);
            b.set(u, 1, 8, Blocks.IRON_BARS);
        }
        for (int v = 1; v <= 8; v++) b.set(-16, 1, v, Blocks.IRON_BARS);
        for (int u : new int[] {-15, -12}) {
            b.box(u, 1, 3, u + 1, 3, 6, Blocks.GRAY_CONCRETE);
            b.box(u, 4, 3, u + 1, 4, 3, Blocks.END_ROD);
            b.box(u, 4, 5, u + 1, 4, 5, Blocks.END_ROD);
            b.set(u, 4, 4, Blocks.WAXED_CUT_COPPER);
        }
        b.line(-12, 4, 4, -9, 6, 6, false, Blocks.WAXED_CUT_COPPER);
        // склад готовых чушек
        for (int u : new int[] {11, 14}) {
            for (int v : new int[] {1, 4}) {
                b.box(u, 1, v, u + 1, 1, v + 1, Blocks.IRON_BLOCK);
                b.set(u, 2, v, Blocks.IRON_BLOCK);
            }
        }
        return b.p;
    }
}
