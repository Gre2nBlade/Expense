package util;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Валидация полей.
 */
public final class Validate {

    private Validate() {}

    private static final Pattern DATE_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern COLOR_PATTERN = Pattern.compile("#[0-9a-fA-F]{6}");

    /** Проверка даты YYYY-MM-DD (включая реальность календарной даты). */
    public static boolean isValidDate(String s) {
        if (s == null || !DATE_PATTERN.matcher(s).matches()) return false;
        try {
            LocalDate.parse(s);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /** Проверка цвета #RRGGBB. */
    public static boolean isHexColor(String s) {
        return s != null && COLOR_PATTERN.matcher(s).matches();
    }

    /** Тип транзакции/категории допустим? */
    public static boolean isValidType(String t) {
        return "income".equals(t) || "expense".equals(t);
    }
}
