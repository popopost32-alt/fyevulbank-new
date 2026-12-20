package rail.fyevul;

import java.util.ArrayList;
import java.util.List;

/** Каталог поездов: локомотивы четырёх типов и вагоны, плюс рецепты станков. */
final class TrainModels {
    private TrainModels() {}

    enum Cls { LOCO, COACH, FREIGHT }

    enum Power {
        COAL("Угольный"), STEAM("Паровой"), DIESEL("Дизельный"), ELECTRIC("Электрический"), NONE("");

        final String title;

        Power(String title) { this.title = title; }
    }

    /** bogies — тележек под составом; sheets — листов в кузове; carpets — ковров для отделки (пассажирские). */
    record Model(String id, String name, int year, Cls cls, Power power, int bogies, int sheets, int carpets,
                 int color, double top) {
        boolean loco() { return cls == Cls.LOCO; }

        /** Какая тележка нужна: 0 вагонная, 1 локомотивная. */
        int bogieKind() { return loco() ? 1 : 0; }

        String title() { return name; }

        String kindName() {
            return switch (cls) {
                case LOCO -> power.title + " локомотив";
                case COACH -> "пассажирский вагон";
                case FREIGHT -> "грузовой вагон";
            };
        }
    }

    /** Что кладётся вторым и третьим в станок. */
    enum Second {
        NONE("", ""), ROD("прутков", "Прутки"), CARPET("ковров", "Ковры");

        final String genitive, slot;

        Second(String genitive, String slot) {
            this.genitive = genitive;
            this.slot = slot;
        }
    }

    enum Third {
        NONE("", ""), COAL("угля", "Уголь"), COPPER("меди", "Медь");

        final String genitive, slot;

        Third(String genitive, String slot) {
            this.genitive = genitive;
            this.slot = slot;
        }
    }

    /** Один рецепт станка. */
    record Variant(String title, int sheets, Second second, int count, Third third, int thirdCount, int fuel, int time) {}

    private static Model loco(String id, String name, int year, Power power, int bogies, int sheets, int color, double top) {
        return new Model(id, name, year, Cls.LOCO, power, bogies, sheets, 0, 0xff000000 | color, top);
    }

    private static Model coach(String id, String name, int year, int sheets, int carpets, int color) {
        return new Model(id, name, year, Cls.COACH, Power.NONE, 2, sheets, carpets, 0xff000000 | color, 0);
    }

    private static Model freight(String id, String name, int year, int sheets, int color) {
        return new Model(id, name, year, Cls.FREIGHT, Power.NONE, 2, sheets, 0, 0xff000000 | color, 0);
    }

    static final List<Model> MODELS = List.of(
        loco("ov", "Ов «Овечка»", 1890, Power.COAL, 2, 30, 0x2b2b2e, 0.5),
        loco("shch", "Щ «Щука»", 1912, Power.COAL, 3, 36, 0x25282d, 0.6),
        loco("su250", "Су-250", 1925, Power.STEAM, 3, 48, 0x1f2226, 0.8),
        loco("l", "Л", 1945, Power.STEAM, 3, 52, 0x23292e, 0.9),
        loco("p36", "П36", 1950, Power.STEAM, 3, 56, 0x1c3b2b, 1.0),
        loco("tem2", "ТЭМ2", 1960, Power.DIESEL, 2, 44, 0xc8a02a, 0.8),
        loco("m62", "М62", 1965, Power.DIESEL, 2, 48, 0x2f6a3c, 1.0),
        loco("tep70", "ТЭП70", 1973, Power.DIESEL, 2, 52, 0x2a4f8a, 1.3),
        loco("te116", "2ТЭ116", 1990, Power.DIESEL, 2, 56, 0xb3321f, 1.1),
        loco("chs2", "ЧС2", 1962, Power.ELECTRIC, 2, 46, 0x2c6a49, 1.2),
        loco("vl80", "ВЛ80", 1963, Power.ELECTRIC, 2, 50, 0x2d5aa0, 1.0),
        loco("ep1", "ЭП1", 2000, Power.ELECTRIC, 2, 52, 0xc0352b, 1.4),
        loco("es1", "ЭС1 «Ласточка»", 2011, Power.ELECTRIC, 2, 54, 0xe8eaee, 1.6),
        coach("coupe", "Купейный вагон", 1980, 34, 8, 0x2f6a8f),
        coach("platz", "Плацкартный вагон", 1975, 32, 6, 0x3f7a4a),
        coach("lux", "Вагон-люкс (СВ)", 1990, 38, 14, 0x8a2433),
        coach("rest", "Вагон-ресторан", 1985, 36, 10, 0xc89a2a),
        freight("boxcar", "Крытый вагон", 1970, 30, 0x7a3b2a),
        freight("flat", "Платформа", 1970, 20, 0x4a4f56),
        freight("gondola", "Полувагон", 1972, 26, 0x6b5a46),
        freight("tanker", "Цистерна", 1978, 32, 0x2b2f36),
        freight("hopper", "Зерновоз", 1983, 30, 0xb7b9bd),
        freight("reefer", "Рефрижератор", 1988, 36, 0xe4e7ea));

    static Model model(String id) {
        for (Model model : MODELS) if (model.id().equals(id)) return model;
        return MODELS.get(0);
    }

    static final String[] BOGIES = {"вагонная", "локомотивная"};

    static List<Variant> variants(TrainStation.Kind kind) {
        List<Variant> list = new ArrayList<>();
        switch (kind) {
            case BOGIE -> {
                list.add(new Variant("Тележка вагонная", 6, Second.ROD, 10, Third.NONE, 0, 0, 140));
                list.add(new Variant("Тележка локомотивная", 12, Second.ROD, 16, Third.NONE, 0, 0, 220));
            }
            case BODY -> {
                for (Model m : MODELS) {
                    list.add(new Variant((m.loco() ? "Кузов: " : "Вагон: ") + m.title(), m.sheets(),
                        m.carpets() > 0 ? Second.CARPET : Second.NONE, m.carpets(), Third.NONE, 0, 0,
                        150 + m.sheets() * 6));
                }
            }
            case POWER -> {
                list.add(new Variant("Угольная топка", 10, Second.ROD, 10, Third.COAL, 10, 0, 240));
                list.add(new Variant("Паровой котёл", 25, Second.ROD, 20, Third.COAL, 20, 0, 320));
                list.add(new Variant("Дизель-генератор", 20, Second.ROD, 20, Third.COAL, 5, 1500, 360));
                list.add(new Variant("Тяговые двигатели", 20, Second.ROD, 20, Third.COPPER, 32, 0, 360));
            }
            default -> {
                for (Model m : MODELS) list.add(new Variant(m.title() + ", " + m.year(), 0, Second.NONE, 0, Third.NONE, 0, 0, 0));
            }
        }
        return list;
    }
}
