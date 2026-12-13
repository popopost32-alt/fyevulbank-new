package phone.fyevul;

/** Память, приложения и характеристики моделей. Порядок моделей как в Phones.MODELS. */
final class PhoneData {
    private PhoneData() {}

    static final int[] CAPACITY = {220, 240, 180, 128, 200}; // гигабайты
    static final int SYSTEM_GB = 24, SETTINGS_GB = 1, STORE_GB = 2;
    static final String[] APPS = {"Часы", "Компас", "Карта", "ФьевИн", "Звонок", "Змей", "Тетри", "22", "4092"};
    static final String[] APP_ICONS = {"clock", "compass", "map", "net", "call", "snake", "tetris", "cards", "merge"};
    static final int[] APP_GB = {6, 10, 14, 4, 8, 4, 5, 2, 3};
    static final int CALL_APP = 4;
    static final int FIRST_GAME = 5; // приложения с этого номера лежат в папке «Игры»

    static boolean anyGame(int mask) { return mask >> FIRST_GAME != 0; }

    static boolean installed(int mask, int app) { return (mask & (1 << app)) != 0; }

    static int usedGb(int mask) {
        int used = SYSTEM_GB + SETTINGS_GB + STORE_GB;
        for (int i = 0; i < APPS.length; i++) if (installed(mask, i)) used += APP_GB[i];
        return used;
    }

    static String store(int model) { return model == 0 ? "ЯбШоп" : "СторШоп"; }

    /**
     * Характеристики взяты с сайтов производителей (iPhone 17, Galaxy S26,
     * Pura 80 Pro, Camon 40 Pro), названия изменены. ФьевулПхон повторяет Самфон.
     * Память игровая: столько же, сколько показывает пункт «Память».
     */
    static final String[][] ABOUT = {
        {"Модель", "Яблофон 17", "Система", "ЯбОС 26", "Чип", "Яб A19",
         "Экран", "6,3\" OLED 120 Гц", "Камеры", "48+48 Мп", "Селфи", "18 Мп",
         "Видео", "до 30 часов", "Вес", "177 г"},
        {"Модель", "Самфон S26", "Система", "Андроид 16", "Чип", "Эксинус 2600",
         "Экран", "6,3\" 120 Гц", "Камеры", "50+12+10 Мп", "Селфи", "12 Мп",
         "Батарея", "4300 мАч", "ОЗУ", "12 ГБ"},
        {"Модель", "Хуафон Пюра 80", "Система", "ХуаОС 15", "Экран", "6,8\" 120 Гц",
         "Камеры", "50+40+48 Мп", "Селфи", "13 Мп", "Батарея", "5170 мАч",
         "ОЗУ", "12 ГБ", "Вес", "219 г"},
        {"Модель", "Техфон Комон 40", "Система", "Андроид 15", "Чип", "Гелиос G100",
         "Экран", "6,78\" 120 Гц", "Камеры", "50+8 Мп", "Селфи", "50 Мп",
         "Батарея", "5200 мАч", "ОЗУ", "8+8 ГБ"},
        {"Модель", "ФьевулПхон 1", "Система", "ФьевулОС", "Чип", "Фьевул F26",
         "Экран", "6,3\" 120 Гц", "Камеры", "50+12+10 Мп", "Селфи", "12 Мп",
         "Батарея", "4300 мАч", "ОЗУ", "12 ГБ"},
    };
}
