package cars.fyevul;

/** Цистерна-прицеп: ёмкость и правила налива. */
final class Tanks {
    private Tanks() {}

    static final int CAPACITY = 12000;
    /** Кран цистерны: сзади по оси, на этом расстоянии от шкворня и на этой высоте. */
    static final double VALVE_BACK = 10.0, VALVE_HEIGHT = 1.5;

    static int capacity(String trailerKind) { return "tank".equals(trailerKind) ? CAPACITY : 0; }

    /** Сколько литров принимает цистерна: только дизель и топливо, не смешивая. */
    static int add(int capacity, String inside, int amount, String fluid, int liters) {
        if (capacity <= 0 || !(fluid.equals("FUEL") || fluid.equals("DIESEL"))) return 0;
        if (amount > 0 && !inside.equals(fluid)) return 0;
        return Math.max(0, Math.min(liters, capacity - amount));
    }
}
