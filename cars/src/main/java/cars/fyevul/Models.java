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

    private static Model car(String id, String brand, String name, int year, int sheets, int paint, int tank, double top) {
        return new Model(id, brand, name, year, false, 4, 0, sheets, 0xff000000 | paint, "FUEL", tank, top);
    }

    private static Model truck(String id, String brand, String name, int year, int sheets, int paint, int tank, double top) {
        return new Model(id, brand, name, year, true, 6, 1, sheets, 0xff000000 | paint, "DIESEL", tank, top);
    }

    /** Первые две модели — исходные (Девятка и Зубр), остальные добавлены позже. */
    static final List<Model> MODELS = List.of(
        new Model("zhiguli9", "Жигулик", "Девятка 9021", 1987, false, 4, 0, 5, 0xffe6e8ec, "FUEL", 50, 1.0),
        new Model("zubr53", "Зубр", "Тягач 53", 1990, true, 6, 1, 10, 0xffc8452e, "DIESEL", 300, 0.6),
        car("granta", "Hell", "Granda", 2019, 5, 0x9aa4ae, 50, 1.0),
        car("priora", "Hell", "Prior", 2013, 5, 0x8a2c2c, 43, 1.0),
        car("priorahatch", "Hell", "Prior Хэтчбек", 2013, 5, 0x2e5a3a, 43, 1.0),
        car("niva", "Hell", "Nivka Legend", 2012, 6, 0x6f8a3f, 42, 0.85),
        car("patriot", "УАС", "Патриарх", 2016, 8, 0x6a7b52, 70, 0.85),
        car("fabia", "Vědro", "Fábio", 2018, 5, 0xc23030, 45, 1.0),
        car("rapid", "Vědro", "Rapido", 2017, 5, 0xd8dce0, 50, 1.05),
        car("octavia", "Vědro", "Oktáva", 2020, 6, 0x1e4f8a, 55, 1.1),
        car("octaviacombi", "Vědro", "Oktáva Combi", 2020, 6, 0x3f4a44, 55, 1.1),
        car("superb", "Vědro", "Superbo", 2019, 7, 0x1b1c20, 66, 1.15),
        car("kodiaq", "Vědro", "Kodiak", 2021, 8, 0x4a6b57, 60, 1.05),
        car("yeti", "Vědro", "Yetti", 2014, 6, 0xd9a21b, 55, 0.95),
        car("focus", "Fjord", "Fokus", 2015, 5, 0x2c6fb7, 55, 1.05),
        car("mustang", "Fjord", "Mustan GT", 2018, 7, 0xc41e24, 60, 1.4),
        car("f150", "Fjord", "F-151", 2020, 9, 0x2d3a5a, 100, 1.0),
        car("bmw320", "BMV", "Dreier", 2019, 6, 0x1f3a6e, 55, 1.2),
        car("bmwx5", "BMV", "Fünfer X", 2020, 8, 0x3a3d44, 70, 1.1),
        car("bmwm2", "BMV", "Em-Zwei", 2021, 6, 0xe8a200, 50, 1.3),
        car("merce200", "Dienstfahrzeug", "Limousine 200", 2019, 7, 0xb9bec6, 60, 1.15),
        car("merceg63", "Dienstfahrzeug", "Geländer 63", 2020, 9, 0x25282d, 100, 1.1),
        car("tipo", "Latte", "Tipa", 2017, 5, 0x597a9a, 48, 1.0),
        car("fiat500", "Latte", "Piccolo", 2016, 4, 0xf0d8a0, 35, 0.9),
        car("phantom", "Road Road", "Majestic", 2018, 10, 0x4a1420, 90, 1.0),
        car("urus", "Torello", "Uros", 2019, 9, 0x3a8a3a, 85, 1.3),
        car("aventador", "Torello", "Aventor", 2017, 9, 0xe8c010, 90, 1.5),
        truck("kamaz5490", "КАМАС", "9054", 2019, 11, 0x2a5fa3, 350, 0.6),
        truck("maz6430", "МАС", "0346", 2015, 11, 0xb02a22, 350, 0.6),
        truck("volvofh", "Volvox", "FX", 2020, 12, 0xf2f3f5, 450, 0.7),
        truck("scaniar", "Scandia", "R 400", 2018, 12, 0x1c2f5c, 450, 0.7),
        truck("actros", "Dienstfahrzeug", "Lastwagen", 2019, 12, 0xa7adb6, 400, 0.7),
        truck("mantgx", "MEN", "TGZ", 2020, 12, 0x2c3036, 420, 0.68));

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
