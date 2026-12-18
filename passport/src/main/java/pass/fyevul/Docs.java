package pass.fyevul;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

/** Данные паспорта: страницы, проверка ввода, чтение/запись в предмет. */
final class Docs {
    /** Страница книжки. Ключ — имя списка строк в данных паспорта. */
    record Page(String key, String title, String subtitle, int color) {}

    static final List<Page> PAGES = List.of(
        new Page("main", "ПАСПОРТ ГРАЖДАНИНА", "", 0xff1b3a73),
        new Page("edu1", "Зачётная книжка · 1", "Школа, колледж, училище", 0xff1f6a7a),
        new Page("edu2", "Зачётная книжка · 2", "Университет, институт, наука", 0xff2a5a8a),
        new Page("police", "Служба в полиции", "Звания и должности", 0xff3b4a6b),
        new Page("medarmy", "Медицина и армия", "Медицинская карта · Военный билет", 0xff4a5560),
        new Page("lic", "Лицензии и права", "Разрешения и водительские категории", 0xffb06a1c),
        new Page("visa1", "Визы · 1", "До четырёх виз на странице", 0xff5a3a86),
        new Page("visa2", "Визы · 2", "До четырёх виз на странице", 0xff5a3a86),
        new Page("visa3", "Визы · 3", "До четырёх виз на странице", 0xff5a3a86),
        new Page("visa4", "Визы · 4", "До четырёх виз на странице", 0xff5a3a86));

    /** Списки записей в данных паспорта (страница «medarmy» использует два: med и army). */
    static final List<String> LISTS = List.of("med", "army", "edu1", "edu2", "police", "lic",
        "visa1", "visa2", "visa3", "visa4");

    static final int MIN_AGE = 14, MAX_AGE = 99;
    private static final Pattern NAME = Pattern.compile("[\\p{IsLatin}\\p{IsCyrillic}][\\p{IsLatin}\\p{IsCyrillic} '\\-]{1,39}");

    private Docs() {}

    /** Приводит имя к аккуратному виду: без лишних пробелов, слова с заглавной. */
    static String cleanName(String raw) {
        StringBuilder out = new StringBuilder();
        for (String word : raw.trim().split("\\s+")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /** Текст ошибки или null, если всё хорошо. */
    static String validate(String name, int age) {
        if (!NAME.matcher(name).matches()) {
            return "Имя: 2–40 букв, латиницей или кириллицей (можно пробел и дефис)";
        }
        boolean latin = name.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN);
        boolean cyrillic = name.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC);
        if (latin && cyrillic) return "Пишите имя одним алфавитом: либо латиница, либо кириллица";
        if (age < MIN_AGE || age > MAX_AGE) return "Возраст: от " + MIN_AGE + " до " + MAX_AGE;
        return null;
    }

    static NbtCompound create(UUID owner, String name, int age, boolean female, int serial, long day) {
        NbtCompound data = new NbtCompound();
        data.putString("owner", owner.toString());
        data.putString("name", name);
        data.putInt("age", age);
        data.putBoolean("female", female);
        data.putString("number", String.format("ФС %06d", serial));
        data.putLong("day", day);
        for (String key : LISTS) data.put(key, new NbtList());
        return data;
    }

    static NbtCompound data(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    /** Строки записей на странице (пустой список, если записей нет). */
    static List<String> lines(NbtCompound data, String key) {
        NbtList list = data.getList(key, NbtElement.STRING_TYPE);
        List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < list.size(); i++) out.add(list.getString(i));
        return out;
    }

    static void addLine(NbtCompound data, String key, String line) {
        NbtList list = data.getList(key, NbtElement.STRING_TYPE);
        list.add(NbtString.of(line));
        data.put(key, list);
    }
}
