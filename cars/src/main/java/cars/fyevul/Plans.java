package cars.fyevul;

import cars.fyevul.Station.Cell;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;

/** Чертежи цехов. u — вбок, h — высота, v — вглубь от пульта. */
final class Plans {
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

    /** Колёсный цех: пресс-вулканизатор, стопки дисков и резины. */
    static Map<Cell, Block> wheel() {
        Plans b = new Plans();
        b.module(Blocks.ORANGE_CONCRETE);
        b.belts();
        b.dv = 3;
        b.gantry(4, 2, 9, 7);
        b.box(-1, 1, 4, 1, 2, 7, Blocks.BLACK_CONCRETE);          // станина пресса
        b.ring(0, 6, 0.9, 1.7, 3, Blocks.BLACK_CONCRETE);         // шина в форме
        b.set(0, 3, 6, Blocks.IRON_BLOCK);
        b.box(-1, 5, 5, 1, 5, 7, Blocks.SMOOTH_STONE);           // верхняя плита
        b.set(-1, 6, 6, Blocks.PISTON);
        b.set(1, 6, 6, Blocks.PISTON);
        b.box(-4, 7, 6, 4, 7, 6, Blocks.IRON_BLOCK);              // балка над прессом
        b.set(-2, 1, 2, Blocks.LIGHT_GRAY_CONCRETE);              // пульт нагрева
        b.set(-2, 2, 2, Blocks.ORANGE_CONCRETE);
        b.tires(-3, 4, 1, 2, Blocks.LIGHT_GRAY_CONCRETE);         // стальные диски
        b.tires(-3, 7, 1, 2, Blocks.QUARTZ_BLOCK);                // алюминиевые диски
        b.box(3, 1, 2, 4, 2, 3, Blocks.BLACK_CONCRETE);           // кипы резины
        b.tires(3, 7, 1, 3, Blocks.BLACK_CONCRETE);               // готовые колёса
        b.box(2, 1, 4, 2, 1, 5, Blocks.POLISHED_BLACKSTONE);      // рольганг
        return b.p;
    }

    /** Кузовной цех: штамповочный пресс с матрицей и роботом. */
    static Map<Cell, Block> body() {
        Plans b = new Plans();
        b.module(Blocks.LIGHT_BLUE_CONCRETE);
        b.belts();
        b.beltU(-5, -4, 4, false);                                 // ветка к листам
        b.beltU(4, 5, 5, false);                                   // ветка от готовых кузовов
        b.dv = 3;
        b.gantry(4, 3, 10, 8);
        b.box(-3, 1, 5, 3, 2, 9, Blocks.BLACK_CONCRETE);          // стол пресса
        b.box(-2, 3, 6, 2, 3, 8, Blocks.LIGHT_GRAY_CONCRETE);     // лист в матрице
        b.box(-1, 4, 6, 1, 4, 8, Blocks.LIGHT_GRAY_CONCRETE);     // отштампованный капот
        b.box(-3, 6, 5, 3, 6, 9, Blocks.IRON_BLOCK);              // ползун
        b.set(-2, 7, 7, Blocks.PISTON);
        b.set(2, 7, 7, Blocks.PISTON);
        b.box(-4, 8, 7, 4, 8, 7, Blocks.IRON_BLOCK);
        b.box(-3, 1, 1, -2, 2, 2, Blocks.SMOOTH_STONE);           // листы
        b.box(2, 1, 1, 3, 2, 2, Blocks.LIGHT_BLUE_CONCRETE);      // готовые кузова
        b.set(3, 3, 1, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.set(2, 3, 1, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.box(4, 1, 6, 4, 3, 6, Blocks.ORANGE_CONCRETE);          // робот-манипулятор
        b.line(4, 4, 6, 3, 5, 8, Blocks.ORANGE_CONCRETE);
        b.set(3, 5, 8, Blocks.BLACK_CONCRETE);
        return b.p;
    }

    /** Прицепной цех: стапель для рамы и сварочные роботы. */
    static Map<Cell, Block> trailer() {
        Plans b = new Plans();
        b.module(Blocks.LIME_CONCRETE);
        b.belts();
        b.dv = 3;
        b.gantry(4, 3, 14, 6);
        b.box(-2, 1, 4, -2, 1, 13, Blocks.IRON_BLOCK);            // стапель: лонжероны
        b.box(2, 1, 4, 2, 1, 13, Blocks.IRON_BLOCK);
        for (int v = 4; v <= 13; v += 3) b.box(-1, 2, v, 1, 2, v, Blocks.GRAY_CONCRETE);
        b.box(-2, 2, 4, -2, 2, 13, Blocks.LIGHT_GRAY_CONCRETE);
        b.box(2, 2, 4, 2, 2, 13, Blocks.LIGHT_GRAY_CONCRETE);
        for (int uu : new int[] {-3, 3}) {                        // сварочные роботы
            b.box(uu, 1, 7, uu, 3, 7, Blocks.ORANGE_CONCRETE);
            b.line(uu, 4, 7, uu - Integer.signum(uu), 3, 8, Blocks.ORANGE_CONCRETE);
            b.set(uu - Integer.signum(uu), 2, 8, Blocks.SEA_LANTERN);
        }
        b.box(-4, 1, 11, -3, 2, 12, Blocks.IRON_BLOCK);           // пачки прутков
        b.box(3, 1, 11, 4, 2, 12, Blocks.SMOOTH_STONE);           // листы
        return b.p;
    }

    /** Моторный цех: стенд сборки двигателя, станок расточки, склад угля и топливный бак. */
    static Map<Cell, Block> engine() {
        Plans b = new Plans();
        b.module(Blocks.RED_CONCRETE);
        b.belts();
        b.dv = 3;
        b.gantry(4, 3, 10, 7);
        b.box(-2, 1, 5, 2, 1, 8, Blocks.BLACK_CONCRETE);          // стенд
        b.box(-1, 2, 5, 1, 3, 8, Blocks.IRON_BLOCK);              // блок цилиндров
        b.set(-1, 4, 5, Blocks.PISTON);                           // поршни
        b.set(-1, 4, 6, Blocks.PISTON);
        b.set(-1, 4, 7, Blocks.PISTON);
        b.set(-1, 4, 8, Blocks.PISTON);
        b.box(0, 4, 5, 1, 4, 8, Blocks.LIGHT_GRAY_CONCRETE);      // головка блока
        b.box(-2, 3, 6, -2, 3, 7, Blocks.COPPER_BLOCK);           // коллектор
        b.set(2, 3, 7, Blocks.ORANGE_CONCRETE);
        b.box(-2, 5, 6, 2, 5, 7, Blocks.IRON_BLOCK);              // тельфер
        b.set(0, 6, 6, Blocks.CHAIN);
        b.set(0, 6, 7, Blocks.CHAIN);
        b.box(-4, 7, 6, 4, 7, 7, Blocks.IRON_BLOCK);
        b.box(-4, 1, 2, -3, 2, 3, Blocks.COAL_BLOCK);             // уголь
        b.box(-4, 3, 2, -4, 3, 3, Blocks.COAL_BLOCK);
        b.ring(3, 3, 0.0, 1.6, 1, Blocks.WHITE_CONCRETE);         // топливный бак
        b.ring(3, 3, 0.0, 1.6, 2, Blocks.WHITE_CONCRETE);
        b.ring(3, 3, 0.0, 1.6, 3, Blocks.LIGHT_GRAY_CONCRETE);
        b.set(3, 4, 3, Blocks.IRON_BARS);
        b.line(2, 4, 3, -1, 4, 3, Blocks.IRON_BARS);               // трубка к стенду
        b.box(3, 1, 7, 4, 2, 9, Blocks.ORANGE_CONCRETE);          // токарный станок
        b.box(3, 3, 7, 4, 3, 9, Blocks.BLACK_CONCRETE);
        b.box(-4, 1, 8, -3, 2, 10, Blocks.SMOOTH_STONE);          // готовые двигатели
        b.box(-4, 3, 8, -3, 3, 10, Blocks.LIGHT_GRAY_CONCRETE);
        return b.p;
    }

    /** Сборочный цех: мостовой кран над площадкой сборки; главная лента приходит от соседних цехов. */
    static Map<Cell, Block> assembly() {
        Plans b = new Plans();
        b.module(Blocks.YELLOW_CONCRETE);
        b.beltU(-HW, HW, 2, true);                                // главная лента из соседних цехов
        b.beltV(0, 3, 6);                                         // ветка прямо к площадке сборки
        b.beltV(-3, 3, 8);                                        // к складу колёс и кузовов
        b.beltV(3, 3, 9);                                         // к складу прицепов
        b.dv = 3;
        b.box(-3, 0, 4, 3, 0, 4, Blocks.WHITE_CONCRETE);          // разметка площадки
        b.box(-3, 0, 12, 3, 0, 12, Blocks.WHITE_CONCRETE);
        b.box(-3, 0, 4, -3, 0, 12, Blocks.WHITE_CONCRETE);
        b.box(3, 0, 4, 3, 0, 12, Blocks.WHITE_CONCRETE);
        for (int uu : new int[] {-6, 6}) b.box(uu, 8, 2, uu, 8, 14, Blocks.YELLOW_CONCRETE);   // подкрановые пути
        b.box(-6, 8, 8, 6, 8, 8, Blocks.IRON_BLOCK);              // мост крана
        b.box(-6, 9, 8, 6, 9, 8, Blocks.YELLOW_CONCRETE);
        b.set(0, 9, 9, Blocks.BLACK_CONCRETE);                    // тележка
        b.set(0, 7, 8, Blocks.CHAIN);
        b.set(0, 6, 8, Blocks.CHAIN);
        b.set(0, 5, 8, Blocks.CHAIN);
        b.set(0, 4, 8, Blocks.HOPPER);                            // крюк
        b.box(-1, 1, 6, 1, 1, 6, Blocks.BLACK_CONCRETE);          // машина на сборке: колёса
        b.box(-1, 1, 10, 1, 1, 10, Blocks.BLACK_CONCRETE);
        b.box(-1, 2, 6, 1, 2, 10, Blocks.WHITE_CONCRETE);         // кузов
        b.box(0, 3, 7, 0, 3, 9, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.tires(-5, 5, 1, 3, Blocks.BLACK_CONCRETE);              // склад колёс
        b.box(-5, 1, 8, -4, 2, 11, Blocks.LIGHT_GRAY_CONCRETE);   // склад кузовов
        b.box(-5, 3, 8, -4, 3, 11, Blocks.LIGHT_BLUE_STAINED_GLASS);
        b.box(4, 1, 6, 5, 1, 12, Blocks.IRON_BLOCK);              // склад прицепов
        b.box(4, 2, 6, 5, 2, 12, Blocks.LIGHT_GRAY_CONCRETE);
        return b.p;
    }
}
