package util;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * HTTP-утилиты для обработчиков.
 */
public final class Http {

    private Http() {}

    public static String readBody(HttpExchange ex) throws IOException {
        InputStream is = ex.getRequestBody();
        return new String(is.readAllBytes(), StandardCharsets.UTF_8);
    }

    /** Ответ JSON (по умолчанию). */
    public static void sendJson(HttpExchange ex, int status, String body) throws IOException {
        send(ex, status, body, "application/json; charset=utf-8");
    }

    public static void send(HttpExchange ex, int status, String body, String contentType) throws IOException {
        sendBytes(ex, status, body.getBytes(StandardCharsets.UTF_8), contentType);
    }

    public static void sendBytes(HttpExchange ex, int status, byte[] bytes, String contentType) throws IOException {
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        OutputStream os = ex.getResponseBody();
        os.write(bytes);
        os.close();
    }

    /** Заголовки для CORS (удобно при разработке фронта отдельно). */
    public static void addCors(HttpExchange ex) {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    /** Query-параметры запроса (декодированные). */
    public static Map<String, String> queryParams(HttpExchange ex) {
        Map<String, String> result = new HashMap<>();
        String query = ex.getRequestURI().getRawQuery();
        if (query == null || query.isEmpty()) return result;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq < 0) {
                result.put(decode(pair), "");
            } else {
                result.put(decode(pair.substring(0, eq)), decode(pair.substring(eq + 1)));
            }
        }
        return result;
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return s;
        }
    }

    /** Сегменты пути после префикса контекста. */
    public static String[] pathSegments(HttpExchange ex, String contextPrefix) {
        String path = ex.getRequestURI().getPath();
        if (path.startsWith(contextPrefix)) {
            path = path.substring(contextPrefix.length());
        }
        while (path.startsWith("/")) path = path.substring(1);
        if (path.isEmpty()) return new String[0];
        return path.split("/");
    }

    public static String method(HttpExchange ex) {
        return ex.getRequestMethod().toUpperCase();
    }
}
