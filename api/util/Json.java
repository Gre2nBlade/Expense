package util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;

/**
 * Маленькие утилиты для работы с JSON (без внешних зависимостей).
 */
public final class Json {

    private Json() {}

    /** Экранирование строки для JSON. */
    public static String escape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /** Строка в кавычках. */
    public static String quote(String s) {
        return "\"" + escape(s) + "\"";
    }

    /** Число с двумя знаками после запятой. */
    public static String num(double d) {
        return String.format(Locale.ROOT, "%.2f", d);
    }

    /** Число в компактном виде (для id и т.п.). */
    public static String numInt(long n) {
        return Long.toString(n);
    }

    /**
     * Разбор плоского JSON-объекта вида {"a":1,"b":"x","c":null}.
     * Возвращает LinkedHashMap. Кидает IllegalArgumentException при ошибке.
     */
    public static Map<String, Object> parseObject(String json) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (json == null) return result;
        String s = json.trim();
        if (s.isEmpty()) return result;
        if (s.charAt(0) != '{') throw new IllegalArgumentException("JSON должен быть объектом");
        int i = 1;
        int n = s.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= n) break;
            if (s.charAt(i) == '}') break;
            if (s.charAt(i) == ',') { i++; continue; }

            // ключ
            if (s.charAt(i) != '"') throw new IllegalArgumentException("Ожидался ключ JSON");
            int keyEnd = s.indexOf('"', i + 1);
            if (keyEnd < 0) throw new IllegalArgumentException("Незакрытая строка ключа");
            String key = s.substring(i + 1, keyEnd);
            i = keyEnd + 1;

            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= n || s.charAt(i) != ':') throw new IllegalArgumentException("Ожидалось ':'");
            i++;

            // значение
            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= n) throw new IllegalArgumentException("Нет значения");
            char c = s.charAt(i);
            if (c == '"') {
                int end = i + 1;
                StringBuilder sb = new StringBuilder();
                while (end < n) {
                    char ch = s.charAt(end);
                    if (ch == '\\' && end + 1 < n) {
                        char next = s.charAt(end + 1);
                        switch (next) {
                            case 'n': sb.append('\n'); break;
                            case 'r': sb.append('\r'); break;
                            case 't': sb.append('\t'); break;
                            case 'b': sb.append('\b'); break;
                            case 'f': sb.append('\f'); break;
                            case 'u':
                                if (end + 5 < n) {
                                    try {
                                        sb.append((char) Integer.parseInt(s.substring(end + 2, end + 6), 16));
                                        end += 4;
                                    } catch (NumberFormatException e) {
                                        sb.append(next);
                                    }
                                } else {
                                    sb.append(next);
                                }
                                break;
                            default: sb.append(next);
                        }
                        end += 2;
                    } else if (ch == '"') {
                        end++;
                        break;
                    } else {
                        sb.append(ch);
                        end++;
                    }
                }
                result.put(key, sb.toString());
                i = end;
            } else if (c == '{' || c == '[') {
                // вложенные объекты не поддерживаем — ищем баланс скобок
                int depth = 0;
                int end = i;
                while (end < n) {
                    char ch = s.charAt(end);
                    if (ch == '{' || ch == '[') depth++;
                    else if (ch == '}' || ch == ']') {
                        depth--;
                        if (depth == 0) { end++; break; }
                    } else if (ch == '"') {
                        end = s.indexOf('"', end + 1);
                        if (end < 0) throw new IllegalArgumentException("Незакрытая строка");
                    }
                    end++;
                }
                result.put(key, s.substring(i, end));
                i = end;
            } else {
                int end = i;
                while (end < n && (Character.isLetterOrDigit(s.charAt(end)) || ".+-".indexOf(s.charAt(end)) >= 0)) end++;
                String tok = s.substring(i, end);
                if ("true".equals(tok)) result.put(key, Boolean.TRUE);
                else if ("false".equals(tok)) result.put(key, Boolean.FALSE);
                else if ("null".equals(tok)) result.put(key, null);
                else {
                    try {
                        result.put(key, Double.parseDouble(tok));
                    } catch (NumberFormatException e) {
                        result.put(key, tok);
                    }
                }
                i = end;
            }
        }
        return result;
    }

    public static String getString(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof String ? (String) v : null;
    }

    public static Double getDouble(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof String) {
            try { return Double.parseDouble((String) v); } catch (NumberFormatException e) { return null; }
        }
        return null;
    }

    public static Integer getInt(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v instanceof String) {
            try { return Integer.parseInt((String) v); } catch (NumberFormatException e) { return null; }
        }
        return null;
    }

    public static Boolean getBoolean(Map<String, Object> m, String key) {
        Object v = m.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return Boolean.parseBoolean((String) v);
        return null;
    }

    /** JSON-представление ошибки по общему правилу api-plan: {"detail": "..."}. */
    public static String error(String message) {
        return "{\"detail\":" + quote(message) + "}";
    }
}
