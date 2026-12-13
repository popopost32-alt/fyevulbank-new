package oil.fyevul;

enum Fluid {
    NONE("Пусто", 0x555a60), OIL("Нефть", 0x14100c), ASPHALT("Асфальт", 0x50505a), DIESEL("Дизель", 0xc89b2a),
    KEROSENE("Керосин", 0x6fbce6), FUEL("Топливо", 0xe0602c), BITUMEN("Битум", 0x6a3818);

    final String title;
    final int color;

    Fluid(String title, int color) {
        this.title = title;
        this.color = color;
    }
}
