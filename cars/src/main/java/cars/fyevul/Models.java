package cars.fyevul;

import java.util.ArrayList;
import java.util.List;

/** Каталог: модели машин, типы прицепов и рецепты станков. */
final class Models {
    /** wheels — сколько колёс на самой машине; size — 0 легковые колёса, 1 грузовые. */
    record Model(String id, String brand, String name, int year, boolean truck, int wheels, int size,
                 int sheets, int rods, int paint) {
        String title() { return brand + " " + name; }
    }

    record Trailer(String id, String title, int sheets, int rods, int color) {}

    /** Один рецепт станка: листов, второго материала (прутки или резина) и время. */
    record Variant(String title, int sheets, int second, int time) {}

    static final List<Model> MODELS = List.of(
        new Model("zhiguli9", "Жигуль", "Девятка 2109", 1987, false, 4, 0, 14, 6, 0xffe6e8ec),
        new Model("zubr53", "Зубр", "Тягач 53", 1990, true, 6, 1, 22, 10, 0xffc8452e));

    static final List<Trailer> TRAILERS = List.of(
        new Trailer("timber", "Лесовоз", 6, 12, 0xff8a6a3a),
        new Trailer("tent", "Тентованный", 12, 8, 0xff3f6fb0),
        new Trailer("bulk", "Сыпучие грузы", 20, 4, 0xffc49a2a),
        new Trailer("tank", "Цистерна", 18, 6, 0xffb8bec8));

    static final String[] SIZES = {"легковое", "грузовое"};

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
                list.add(new Variant("Колесо легковое", 2, 3, 100));
                list.add(new Variant("Колесо грузовое", 4, 6, 160));
            }
            case BODY -> {
                for (Model model : MODELS) {
                    list.add(new Variant((model.truck() ? "Кабина: " : "Кузов: ") + model.title(),
                        model.sheets(), model.rods(), 120 + model.sheets() * 8));
                }
            }
            case TRAILER -> {
                for (Trailer trailer : TRAILERS) {
                    list.add(new Variant("Прицеп: " + trailer.title(), trailer.sheets(), trailer.rods(),
                        100 + trailer.sheets() * 6));
                }
            }
            default -> {
                for (Model model : MODELS) list.add(new Variant(model.title() + ", " + model.year(), 0, 0, 0));
            }
        }
        return list;
    }
}
