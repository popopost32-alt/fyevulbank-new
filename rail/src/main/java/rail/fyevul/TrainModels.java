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

    /** Окраска: цвета кузова, полосы, крыши и ходовой части (RGB). */
    record Livery(String name, int main, int stripe, int roof, int under) {}

    /** bogies — тележек под составом; sheets — листов в кузове; carpets — ковров для отделки (пассажирские).
     *  length — длина кузова, pivot — расстояние между крайними тележками, liveries — заводские окраски. */
    record Model(String id, String name, int year, Cls cls, Power power, int bogies, int sheets, int carpets,
                 String country, double length, double pivot, List<Livery> liveries) {
        boolean loco() { return cls == Cls.LOCO; }

        /** Какая тележка нужна: 0 вагонная, 1 локомотивная. */
        int bogieKind() { return loco() ? 1 : 0; }

        String title() { return name; }

        int color() { return 0xff000000 | liveries.get(0).main(); }

        Livery livery(int index) { return liveries.get(Math.floorMod(index, liveries.size())); }

        String kindName() {
            return switch (cls) {
                case LOCO -> power.title + " локомотив";
                case COACH -> "пассажирский вагон";
                case FREIGHT -> "грузовой вагон";
            };
        }

        /** Коротко для экрана станка. */
        String tag() {
            return switch (cls) {
                case LOCO -> power.title.toLowerCase();
                case COACH -> "пассажирский";
                case FREIGHT -> "грузовой";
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

    private static Livery lv(String name, int main, int stripe, int roof) { return new Livery(name, main, stripe, roof, 0x2b2d31); }

    private static Model loco(String id, String name, int year, Power power, String country, int bogies, int sheets,
                              double length, double pivot, Livery... liveries) {
        return new Model(id, name, year, Cls.LOCO, power, bogies, sheets, 0, country, length, pivot, List.of(liveries));
    }

    private static final String MIX = "Европа и Азия";

    /** Окраски пассажирских вагонов: по одной у шести железных дорог. */
    private static final Livery[] COACH_LIVERIES = {
        lv("Укрзалізниця", 0x2a5aa0, 0xf2c500, 0x8a8f94), lv("РЖД", 0xa8232a, 0xdadada, 0x7a7f84),
        lv("DB Intercity", 0xeaeaea, 0xb3001b, 0x888d92), lv("ÖBB", 0xc8102e, 0xf0f0f0, 0x8a8f94),
        lv("China Railway", 0x1f6b3c, 0xe8c840, 0x7a8086), lv("Indian Railways", 0x2f58a8, 0xf0f0f0, 0x8a8f94)};

    private static Model coach(String id, String name, int year, int sheets, int carpets, double length, double pivot, int first) {
        Livery[] all = COACH_LIVERIES.clone();
        Livery lead = all[first];
        all[first] = all[0];
        all[0] = lead;
        return new Model(id, name, year, Cls.COACH, Power.NONE, 2, sheets, carpets, MIX, length, pivot, List.of(all));
    }

    /** Грузовой вагон: своя типовая окраска первой и общие дороги следом. */
    private static Model freight(String id, String name, int year, int sheets, double length, double pivot, int main, int stripe) {
        List<Livery> list = new ArrayList<>();
        list.add(lv("Типовая", main, stripe, 0x55585d));
        list.add(lv("Серая", 0x8a8d92, 0xd0d0d0, 0x66696e));
        list.add(lv("DB Cargo", 0xb3001b, 0x333333, 0x55585d));
        list.add(lv("Rail Cargo", 0xc8102e, 0x8a8f94, 0x55585d));
        list.add(lv("China Railway", 0x3a3d42, 0xd8d8d8, 0x55585d));
        list.add(lv("Укрзалізниця", 0x8b3a2a, 0x2a5aa0, 0x55585d));
        list.add(lv("РЖД", 0x7a2e24, 0xe0e0e0, 0x55585d));
        return new Model(id, name, year, Cls.FREIGHT, Power.NONE, 2, sheets, 0, MIX, length, pivot, list);
    }

    static final List<Model> MODELS = List.of(
        // угольные
        loco("t3", "Prussian T 3", 1882, Power.COAL, "Германия", 2, 30, 9.6, 4.6,
            lv("Прусская зелёная", 0x2c5a38, 0xb3262b, 0x222222), lv("Чёрная DRG", 0x1e1e20, 0xb3262b, 0x1e1e20)),
        loco("hunslet", "Hunslet Austerity", 1943, Power.COAL, "Великобритания", 2, 30, 8.8, 4.0,
            lv("Угольная зелёная", 0x2f5e3e, 0xe0c040, 0x222222), lv("Чёрная", 0x1c1c1e, 0xe0c040, 0x1c1c1e)),
        // паровые
        loco("mallard", "LNER A4 «Mallard»", 1938, Power.STEAM, "Великобритания", 3, 56, 22.4, 14.0,
            lv("Garter Blue", 0x3c6fa6, 0xb3262b, 0x2e5580), lv("BR Blue", 0x2b4c8c, 0xb3262b, 0x1f3560),
            lv("Brunswick Green", 0x1e4a2c, 0xe2b64a, 0x16351f)),
        loco("br01", "DB BR 01", 1925, Power.STEAM, "Германия", 3, 54, 21.4, 13.0,
            lv("DB чёрно-красная", 0x1e1e20, 0xb3262b, 0x1e1e20), lv("Зелёная", 0x2c5a38, 0xb3262b, 0x1e1e20)),
        loco("d51", "JNR D51", 1936, Power.STEAM, "Япония", 3, 50, 18.8, 12.0,
            lv("JNR чёрная", 0x1b1b1d, 0xb3262b, 0x1b1b1d), lv("Чёрная с золотом", 0x1b1b1d, 0xd8a928, 0x1b1b1d)),
        loco("qj", "QJ", 1956, Power.STEAM, "Китай", 3, 52, 21.4, 13.5,
            lv("CR чёрная", 0x1c1c1e, 0xc23a2c, 0x1c1c1e), lv("CR зелёная", 0x23563a, 0xc23a2c, 0x1c1c1e)),
        loco("p36", "П36", 1950, Power.STEAM, "Россия", 3, 56, 22.4, 14.0,
            lv("Зелёная с красным", 0x1d5535, 0xb3262b, 0x1a1a1a), lv("Чёрная", 0x1c1c1e, 0xb3262b, 0x1c1c1e)),
        // дизельные
        loco("v200", "DB V 200", 1953, Power.DIESEL, "Германия", 2, 44, 18.5, 12.4,
            lv("Пурпурно-красная", 0x7b2230, 0xd7d1c4, 0x8a8f94), lv("Океанская синяя", 0x1f5ca8, 0xe6dcc0, 0x8a8f94),
            lv("Красная DB", 0xb3001b, 0xdddddd, 0x8a8f94)),
        loco("deltic", "British Rail Class 55 «Deltic»", 1961, Power.DIESEL, "Великобритания", 2, 52, 21.1, 14.5,
            lv("BR синяя", 0x2b5a9a, 0xd8d8d8, 0x7c7f83), lv("BR зелёная", 0x2c5a3c, 0xe7c63a, 0x7c7f83)),
        loco("class66", "EMD Class 66", 1998, Power.DIESEL, "Европа", 2, 50, 21.3, 15.5,
            lv("DB Cargo", 0xb3001b, 0x2f2f2f, 0x6a6e73), lv("Freightliner", 0x2c6b3a, 0xf1c40f, 0x6a6e73),
            lv("GB Railfreight", 0x23427e, 0xe58a1f, 0x6a6e73)),
        loco("df200", "JR Freight DF200", 1992, Power.DIESEL, "Япония", 2, 52, 19.7, 13.0,
            lv("JR Freight красная", 0xb0242a, 0xe8e8e8, 0x7a7e84), lv("JR Freight серая", 0x8c9096, 0xb0242a, 0x6a6e73)),
        loco("wdm3a", "WDM-3A", 1993, Power.DIESEL, "Индия", 2, 46, 17.1, 11.5,
            lv("Синяя", 0x2a5ba0, 0xece7d2, 0x8a8f94), lv("Красно-кремовая", 0xa3262a, 0xece7d2, 0x8a8f94)),
        loco("te116", "2ТЭ116", 1971, Power.DIESEL, "Украина", 4, 70, 36.0, 25.3,
            lv("Укрзалізниця", 0x1f4a8f, 0xf2c500, 0x6a6e73), lv("Красно-серая", 0xb3321f, 0x333333, 0x6a6e73)),
        // электрические
        loco("br101", "DB BR 101", 1996, Power.ELECTRIC, "Германия", 2, 52, 18.9, 10.4,
            lv("DB Intercity", 0xeeeeee, 0xb3001b, 0x8a8f94), lv("Красная DB", 0xb3001b, 0xdddddd, 0x8a8f94)),
        loco("re460", "SBB Re 460", 1991, Power.ELECTRIC, "Швейцария", 2, 50, 18.6, 9.6,
            lv("SBB красная", 0xc4141c, 0xdcdcdc, 0x7c7f83), lv("Серая", 0x9aa0a6, 0xc4141c, 0x7c7f83)),
        loco("bb26000", "SNCF BB 26000", 1988, Power.ELECTRIC, "Франция", 2, 50, 17.5, 10.0,
            lv("Carmillon", 0x2a4f9b, 0xc8102e, 0x8c9096), lv("Серая", 0x9aa0a6, 0xe8e8e8, 0x8c9096)),
        loco("e5", "JR East E5 «Хаябуса»", 2011, Power.ELECTRIC, "Япония", 2, 56, 25.0, 17.5,
            lv("Зелёно-белая", 0xf0f2f4, 0xe85a8a, 0x2f8f5f)),
        loco("crh380a", "CRH380A", 2010, Power.ELECTRIC, "Китай", 2, 58, 25.0, 17.5,
            lv("Бело-голубая", 0xf0f3f6, 0x2a62a8, 0xdfe3e8), lv("Бело-золотая", 0xf0f3f6, 0xd6a53a, 0xdfe3e8)),
        loco("hrcs2", "Интерсити+ HRCS2", 2012, Power.ELECTRIC, "Украина", 2, 54, 25.0, 17.5,
            lv("Інтерсіті+", 0x1f4a8f, 0xf2c500, 0xe6e9ec), lv("Белая", 0xeef0f2, 0x1f4a8f, 0xe6e9ec)),
        loco("ep20", "ЭП20", 2011, Power.ELECTRIC, "Россия", 4, 64, 33.0, 24.0,
            lv("РЖД серо-красная", 0xb3262b, 0x8a8f94, 0x6a6f74), lv("Серая", 0x9fa5ab, 0xb3262b, 0x6a6f74)),
        // пассажирские вагоны
        coach("coupe", "Купейный вагон", 1980, 34, 8, 24.0, 17.0, 0),
        coach("platz", "Плацкартный вагон", 1975, 32, 6, 24.0, 17.0, 1),
        coach("lux", "Вагон-люкс (СВ)", 1990, 38, 14, 24.0, 17.0, 2),
        coach("rest", "Вагон-ресторан", 1985, 36, 10, 24.0, 17.0, 3),
        // грузовые вагоны
        freight("boxcar", "Крытый вагон", 1970, 30, 14.0, 9.0, 0x7a3b2a, 0x5a5e64),
        freight("flat", "Платформа", 1970, 20, 14.0, 9.0, 0x4a4f56, 0x2f6a8f),
        freight("gondola", "Полувагон", 1972, 26, 14.0, 9.0, 0x6b5a46, 0x3a3d42),
        freight("tanker", "Цистерна", 1978, 32, 12.5, 8.5, 0x2b2f36, 0xc8a02a),
        freight("hopper", "Зерновоз", 1983, 30, 12.0, 8.0, 0xb7b9bd, 0x3a6aa8),
        freight("reefer", "Рефрижератор", 1988, 36, 15.0, 10.0, 0xe4e7ea, 0x3a8a5a));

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
