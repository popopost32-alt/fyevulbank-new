package rail.fyevul;

import rail.fyevul.TrainStation.Cell;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

/** Чертежи цехов. u — вбок, h — высота, v — вглубь от пульта. */
final class TrainPlans {
    private final Map<Cell, Block> p = new LinkedHashMap<>();

    private void set(int u, int h, int v, Block block) { p.put(new Cell(u, h, v + dv), block); }

    private void box(int u0, int h0, int v0, int u1, int h1, int v1, Block block) {
        for (int u = u0; u <= u1; u++) {
            for (int h = h0; h <= h1; h++) {
                for (int v = v0; v <= v1; v++) set(u, h, v, block);
            }
        }
    }

    private void ring(int cu, int cv, double inner, double outer, int h, Block block) {
        int n = (int) Math.ceil(outer);
        for (int u = -n; u <= n; u++) {
            for (int v = -n; v <= n; v++) {
                double d = Math.hypot(u, v);
                if (d <= outer && d >= inner) set(cu + u, h, cv + v, block);
            }
        }
    }

    /** Стопка шин или дисков: кольца одного цвета. */
    private void tires(int cu, int cv, int h0, int h1, Block block) {
        for (int h = h0; h <= h1; h++) {
            ring(cu, cv, 0.9, 1.7, h, block);
            set(cu, h, cv, h % 2 == 0 ? Blocks.IRON_BLOCK : Blocks.GRAY_CONCRETE);
        }
    }

    private void line(int u0, int h0, int v0, int u1, int h1, int v1, Block block) {
        int n = Math.max(1, Math.max(Math.abs(u1 - u0), Math.max(Math.abs(h1 - h0), Math.abs(v1 - v0))));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            set((int) Math.round(u0 + (u1 - u0) * t), (int) Math.round(h0 + (h1 - h0) * t),
                (int) Math.round(v0 + (v1 - v0) * t), block);
        }
    }

    /** Размеры цеха одинаковы у всех станков: ширина 13, длина 19, стены только сзади, крыша на высоте 10. */
    static final int HW = 6, DEPTH = 18, TOP = 9;

    /** Сдвиг содержимого вглубь: первые три ряда от пульта — проход с главной лентой. */
    private int dv;

    /** Пол, задняя стена, колонны, балки и крыша; боковых стен нет — соседние цехи сливаются. */
    private void module(Block accent) {
        int saved = dv;
        dv = 0;
        box(-HW, 0, 0, HW, 0, DEPTH, Blocks.GRAY_CONCRETE);
        box(-HW, 0, 0, HW, 0, 0, Blocks.YELLOW_CONCRETE);
        box(-HW, 0, DEPTH, HW, 0, DEPTH, Blocks.YELLOW_CONCRETE);
        box(-HW, 1, 0, -2, 1, 0, Blocks.SMOOTH_STONE);                       // низкая стойка перед пультом
        box(2, 1, 0, HW, 1, 0, Blocks.SMOOTH_STONE);
        for (int u : new int[] {-HW, HW}) {
            for (int v : new int[] {6, 12}) {                                 // колонны (не на ленте)
                box(u, 1, v, u, TOP, v, Blocks.LIGHT_GRAY_CONCRETE);
                set(u, TOP + 1, v, Blocks.SEA_LANTERN);
            }
            box(u, TOP, 1, u, TOP, DEPTH, accent);                            // боковая балка
        }
        box(-HW, 1, DEPTH, HW, TOP, DEPTH, Blocks.LIGHT_GRAY_CONCRETE);       // задняя стена
        box(-HW + 2, 3, DEPTH, HW - 2, 4, DEPTH, Blocks.LIGHT_BLUE_STAINED_GLASS);
        box(-HW, TOP, DEPTH, HW, TOP, DEPTH, accent);
        box(-HW, TOP - 1, 0, HW, TOP, 0, accent);                             // портал спереди
        box(-HW, TOP + 1, 0, HW, TOP + 1, DEPTH, Blocks.GRAY_CONCRETE);       // крыша
        box(-1, TOP + 1, 2, 1, TOP + 1, DEPTH - 1, Blocks.LIGHT_BLUE_STAINED_GLASS);
        for (int v = 3; v < DEPTH; v += 4) {
            set(-3, TOP + 1, v, Blocks.SEA_LANTERN);
            set(3, TOP + 1, v, Blocks.SEA_LANTERN);
        }
        dv = saved;
    }

    /** Лента вдоль u (декор): тёмное полотно из чередующихся блоков, по краям низкие борта. */
    private void beltU(int u0, int u1, int v, boolean rails) {
        int saved = dv;
        dv = 0;
        for (int u = Math.min(u0, u1); u <= Math.max(u0, u1); u++) {
            set(u, 1, v, u % 2 == 0 ? Blocks.BLACK_CONCRETE : Blocks.GRAY_CONCRETE);
            if (rails) {
                set(u, 1, v - 1, Blocks.SMOOTH_STONE_SLAB);
                set(u, 1, v + 1, Blocks.SMOOTH_STONE_SLAB);
            }
        }
        dv = saved;
    }

    /** Лента вдоль v (декор). */
    private void beltV(int u, int v0, int v1) {
        int saved = dv;
        dv = 0;
        for (int v = Math.min(v0, v1); v <= Math.max(v0, v1); v++) {
            set(u, 1, v, v % 2 == 0 ? Blocks.BLACK_CONCRETE : Blocks.GRAY_CONCRETE);
        }
        dv = saved;
    }

    /** Одинаковая у всех станков обвязка: боковые ветки, потом главная лента через весь цех (из края в край). */
    private void belts() {
        beltV(-5, 3, DEPTH - 2);
        beltV(5, 3, DEPTH - 2);
        beltU(-HW, HW, 2, true);
    }

    /** Рама из четырёх стоек и балок сверху. */
    private void gantry(int u, int v0, int v1, int top) {
        for (int uu : new int[] {-u, u}) {
            for (int vv : new int[] {v0, v1}) {
                box(uu, 1, vv, uu, top, vv, Blocks.IRON_BLOCK);
                set(uu, top + 1, vv, Blocks.SEA_LANTERN);
            }
            box(uu, top, v0, uu, top, v1, Blocks.IRON_BLOCK);
        }
        box(-u, top, v0, u, top, v0, Blocks.IRON_BLOCK);
        box(-u, top, v1, u, top, v1, Blocks.IRON_BLOCK);
    }

    /** Горизонтальная труба вдоль v: сечение — круг в плоскости (u, h). */
    private void tube(int cu, int ch, double inner, double outer, int v0, int v1, Block block) {
        int n = (int) Math.ceil(outer);
        for (int u = -n; u <= n; u++) {
            for (int h = -n; h <= n; h++) {
                double d = Math.hypot(u, h);
                if (d <= outer && d >= inner) box(cu + u, ch + h, v0, cu + u, ch + h, v1, block);
            }
        }
    }

    /** Тележечный цех: пресс для рам, стопки колёсных пар и горн для нагрева бандажей. */
    static Map<Cell, Block> bogie() {
        TrainPlans b = new TrainPlans();
        b.module(Blocks.ORANGE_CONCRETE);
        b.belts();
        b.dv = 3;
        b.gantry(4, 2, 12, 7);
        b.box(-3, 1, 4, 3, 1, 9, Blocks.BLACK_CONCRETE);          // стапель рамы тележки
        b.box(-3, 2, 4, -2, 2, 9, Blocks.IRON_BLOCK);             // боковины рамы
        b.box(2, 2, 4, 3, 2, 9, Blocks.IRON_BLOCK);
        b.box(-3, 2, 5, 3, 2, 5, Blocks.LIGHT_GRAY_CONCRETE);     // поперечные балки
        b.box(-3, 2, 8, 3, 2, 8, Blocks.LIGHT_GRAY_CONCRETE);
        b.box(-4, 1, 5, 4, 1, 5, Blocks.POLISHED_BLACKSTONE);     // оси колёсных пар
        b.box(-4, 1, 8, 4, 1, 8, Blocks.POLISHED_BLACKSTONE);
        for (int u : new int[] {-4, 4}) {
            b.tires(u, 5, 1, 1, Blocks.BLACK_CONCRETE);
            b.tires(u, 8, 1, 1, Blocks.BLACK_CONCRETE);
        }
        b.box(-3, 6, 6, 3, 6, 7, Blocks.IRON_BLOCK);              // ползун пресса
        b.set(-2, 7, 6, Blocks.PISTON);
        b.set(2, 7, 6, Blocks.PISTON);
        b.box(-4, 7, 6, 4, 7, 7, Blocks.IRON_BLOCK);
        b.box(-4, 1, 11, -2, 3, 12, Blocks.BRICKS);               // горн
        b.set(-3, 2, 11, Blocks.MAGMA_BLOCK);
        b.set(-3, 4, 11, Blocks.CHAIN);
        b.tires(3, 12, 1, 3, Blocks.LIGHT_GRAY_CONCRETE);         // колёсные пары на складе
        b.tires(-4, 15, 1, 3, Blocks.BLACK_CONCRETE);
        b.box(3, 1, 2, 4, 2, 3, Blocks.IRON_BLOCK);               // пачки прутков
        b.box(-4, 1, 2, -3, 2, 3, Blocks.SMOOTH_STONE);           // листы
        return b.p;
    }

    /** Вагонный цех: стапель для кузова вагона, сварочные роботы, листы и отделка. */
    static Map<Cell, Block> body() {
        TrainPlans b = new TrainPlans();
        b.module(Blocks.LIGHT_BLUE_CONCRETE);
        b.belts();
        b.dv = 3;
        b.gantry(5, 2, 14, 8);
        b.box(-2, 1, 3, 2, 1, 13, Blocks.BLACK_CONCRETE);         // стапель
        b.box(-2, 2, 3, 2, 2, 13, Blocks.LIGHT_GRAY_CONCRETE);    // пол вагона
        b.box(-2, 3, 3, -2, 5, 13, Blocks.LIGHT_BLUE_CONCRETE);   // борта
        b.box(2, 3, 3, 2, 5, 13, Blocks.LIGHT_BLUE_CONCRETE);
        for (int v = 4; v <= 12; v += 2) {                        // окна
            b.set(-2, 4, v, Blocks.LIGHT_BLUE_STAINED_GLASS);
            b.set(2, 4, v, Blocks.LIGHT_BLUE_STAINED_GLASS);
        }
        b.box(-2, 6, 3, 2, 6, 13, Blocks.LIGHT_GRAY_CONCRETE);    // крыша на кондукторе
        for (int uu : new int[] {-4, 4}) {                        // сварочные роботы
            b.box(uu, 1, 6, uu, 4, 6, Blocks.ORANGE_CONCRETE);
            b.line(uu, 5, 6, uu - Integer.signum(uu) * 2, 4, 7, Blocks.ORANGE_CONCRETE);
            b.set(uu - Integer.signum(uu) * 2, 3, 7, Blocks.SEA_LANTERN);
            b.box(uu, 1, 11, uu, 4, 11, Blocks.ORANGE_CONCRETE);
            b.line(uu, 5, 11, uu - Integer.signum(uu) * 2, 4, 10, Blocks.ORANGE_CONCRETE);
        }
        b.box(-5, 1, 15, -3, 2, 16, Blocks.SMOOTH_STONE);         // листы
        b.box(3, 1, 15, 5, 2, 16, Blocks.RED_WOOL);               // ковры для отделки
        b.box(3, 3, 15, 5, 3, 16, Blocks.WHITE_WOOL);
        return b.p;
    }

    /** Силовой цех: котёл, дизель, тяговые двигатели, угольный склад и бак. */
    static Map<Cell, Block> power() {
        TrainPlans b = new TrainPlans();
        b.module(Blocks.RED_CONCRETE);
        b.belts();
        b.dv = 3;
        b.gantry(5, 2, 14, 8);
        b.tube(-3, 3, 0.0, 1.9, 3, 9, Blocks.IRON_BLOCK);         // паровой котёл
        b.tube(-3, 3, 0.0, 0.9, 10, 10, Blocks.COPPER_BLOCK);
        b.box(-4, 1, 4, -2, 1, 4, Blocks.POLISHED_BLACKSTONE);    // опоры котла
        b.box(-4, 1, 8, -2, 1, 8, Blocks.POLISHED_BLACKSTONE);
        b.box(-3, 5, 4, -3, 7, 4, Blocks.BLACK_CONCRETE);         // труба
        b.box(2, 1, 4, 4, 1, 9, Blocks.BLACK_CONCRETE);           // дизель на раме
        b.box(2, 2, 4, 4, 3, 9, Blocks.IRON_BLOCK);
        for (int v = 4; v <= 9; v += 1) b.set(3, 4, v, Blocks.PISTON);
        b.box(2, 4, 4, 2, 4, 9, Blocks.LIGHT_GRAY_CONCRETE);
        b.box(4, 4, 4, 4, 4, 9, Blocks.LIGHT_GRAY_CONCRETE);
        b.box(-1, 1, 11, 1, 2, 12, Blocks.COPPER_BLOCK);          // тяговые двигатели
        b.box(-1, 3, 11, 1, 3, 12, Blocks.LIGHT_GRAY_CONCRETE);
        b.set(0, 4, 11, Blocks.LIGHTNING_ROD);
        b.set(0, 4, 12, Blocks.LIGHTNING_ROD);
        b.box(-5, 1, 14, -3, 2, 15, Blocks.COAL_BLOCK);           // уголь
        b.box(-5, 3, 14, -4, 3, 15, Blocks.COAL_BLOCK);
        b.ring(4, 14, 0.0, 1.6, 1, Blocks.WHITE_CONCRETE);        // топливный бак
        b.ring(4, 14, 0.0, 1.6, 2, Blocks.WHITE_CONCRETE);
        b.ring(4, 14, 0.0, 1.6, 3, Blocks.LIGHT_GRAY_CONCRETE);
        b.set(4, 4, 14, Blocks.IRON_BARS);
        return b.p;
    }

    /** Сборочный цех поездов: мостовой кран над путём, на котором стоит состав из тележек и кузова. */
    static Map<Cell, Block> assembly() {
        TrainPlans b = new TrainPlans();
        b.module(Blocks.YELLOW_CONCRETE);
        b.beltU(-HW, HW, 2, true);                                // главная лента из соседних цехов
        b.beltV(-3, 3, 6);
        b.beltV(3, 3, 6);
        b.dv = 3;
        b.box(-3, 0, 3, 3, 0, 14, Blocks.GRAY_CONCRETE);          // сборочный путь
        for (int v = 3; v <= 14; v++) {                           // шпалы и рельсы
            b.set(-2, 1, v, Blocks.IRON_BARS);
            b.set(2, 1, v, Blocks.IRON_BARS);
            if (v % 2 == 0) b.box(-3, 1, v, 3, 1, v, Blocks.SPRUCE_SLAB);
        }
        for (int uu : new int[] {-6, 6}) b.box(uu, 8, 2, uu, 8, 15, Blocks.YELLOW_CONCRETE);   // подкрановые пути
        b.box(-6, 8, 8, 6, 8, 8, Blocks.IRON_BLOCK);              // мост крана
        b.box(-6, 9, 8, 6, 9, 8, Blocks.YELLOW_CONCRETE);
        b.set(0, 9, 9, Blocks.BLACK_CONCRETE);                    // тележка крана
        b.set(0, 7, 8, Blocks.CHAIN);
        b.set(0, 6, 8, Blocks.CHAIN);
        b.set(0, 5, 8, Blocks.HOPPER);                            // крюк
        b.box(-2, 2, 4, 2, 2, 5, Blocks.BLACK_CONCRETE);          // тележки на пути
        b.box(-2, 2, 12, 2, 2, 13, Blocks.BLACK_CONCRETE);
        b.box(-2, 3, 3, 2, 3, 14, Blocks.LIGHT_GRAY_CONCRETE);    // рама вагона
        b.box(-2, 4, 4, 2, 5, 13, Blocks.LIGHT_BLUE_CONCRETE);    // кузов
        b.box(-2, 5, 6, 2, 5, 7, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.box(-2, 5, 10, 2, 5, 11, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.tires(-5, 5, 1, 3, Blocks.BLACK_CONCRETE);              // склад тележек
        b.box(-5, 1, 9, -4, 2, 12, Blocks.LIGHT_GRAY_CONCRETE);   // склад кузовов
        b.box(4, 1, 6, 5, 2, 12, Blocks.IRON_BLOCK);              // склад силовых агрегатов
        b.box(4, 3, 6, 5, 3, 12, Blocks.COPPER_BLOCK);
        return b.p;
    }
}
