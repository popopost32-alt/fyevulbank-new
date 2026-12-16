package cars.fyevul;

import java.util.ArrayList;
import java.util.List;

/** Каталог: модели машин, типы прицепов и рецепты станков. */
final class Models {
    /**
     * wheels — сколько колёс на самой машине; size — 0 легковые колёса, 1 грузовые; sheets — листов в кузове;
     * fluid и tank — чем и сколько заправляется; top — максимальная скорость, блоков в тик.
     */
    record Model(String id, String brand, String name, int year, boolean truck, int wheels, int size,
                 int sheets, int paint, String fluid, int tank, double top) {
        String title() { return brand + " " + name; }

        /** Какой двигатель нужен: 0 легковой, 1 грузовой. */
        int engine() { return truck ? 1 : 0; }
    }

    record Trailer(String id, String title, int color) {}

    /** Что кладётся вторым в станок. */
    enum Second {
        NONE("", ""), RUBBER("резины", "Резина"), ROD("прутков", "Прутки"), CARPET("ковров", "Ковры");

        final String genitive, slot;

        Second(String genitive, String slot) {
            this.genitive = genitive;
            this.slot = slot;
        }
    }

    /** Один рецепт станка: листы, второй материал, для двигателя ещё уголь и литры топлива, и время. */
    record Variant(String title, int sheets, Second second, int count, int coal, int fuel, int time) {}

    static final List<Model> MODELS = List.of(
        new Model("zhiguli9", "Жигуль", "Девятка 2109", 1987, false, 4, 0, 5, 0xffe6e8ec, "FUEL", 50, 1.0),
        new Model("zubr53", "Зубр", "Тягач 53", 1990, true, 6, 1, 10, 0xffc8452e, "DIESEL", 300, 0.6));

    static final List<Trailer> TRAILERS = List.of(
        new Trailer("timber", "Лесовоз", 0xff8a6a3a),
        new Trailer("tent", "Тентованный", 0xff3f6fb0),
        new Trailer("bulk", "Сыпучие грузы", 0xffc49a2a),
        new Trailer("tank", "Цистерна", 0xffb8bec8));

    static final String[] SIZES = {"легковое", "грузовое"};
    static final String[] ENGINES = {"легковой", "грузовой"};

    static Model model(String id) {
        for (Model model : MODELS) if (model.id().equals(id)) return model;
        return MODELS.get(0);
    }

    static Trailer trailer(String id) {
        for (Trailer trailer : TRAILERS) if (trailer.id().equals(id)) return trailer;
        return TRAILERS.get(0);
    }

    static List<Variant> variants(Station.Kind kind) {
        List<Variant> list = new ArrayList<>();
        switch (kind) {
            case WHEEL -> {
                list.add(new Variant("Колесо легковое", 2, Second.RUBBER, 10, 0, 0, 100));
                list.add(new Variant("Колесо грузовое", 2, Second.RUBBER, 10, 0, 0, 160));
            }
            case BODY -> {
                for (Model model : MODELS) {
                    list.add(new Variant((model.truck() ? "Кабина: " : "Кузов: ") + model.title(),
                        model.sheets(), Second.NONE, 0, 0, 0, 120 + model.sheets() * 8));
                }
            }
            case TRAILER -> {
                list.add(new Variant("Прицеп: Лесовоз", 5, Second.ROD, 10, 0, 0, 160));
                list.add(new Variant("Прицеп: Тентованный", 20, Second.CARPET, 5, 0, 0, 220));
                list.add(new Variant("Прицеп: Сыпучие грузы", 30, Second.NONE, 0, 0, 0, 280));
                list.add(new Variant("Прицеп: Цистерна", 40, Second.NONE, 0, 0, 0, 340));
            }
            case ENGINE -> {
                list.add(new Variant("Двигатель легковой", 5, Second.ROD, 10, 5, 500, 200));
                list.add(new Variant("Двигатель грузовой", 10, Second.ROD, 20, 10, 1000, 300));
            }
            default -> {
                for (Model model : MODELS) list.add(new Variant(model.title() + ", " + model.year(), 0, Second.NONE, 0, 0, 0, 0));
            }
        }
        return list;
    }
}
