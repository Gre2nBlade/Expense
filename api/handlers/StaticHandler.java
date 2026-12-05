package handlers;

import com.sun.net.httpserver.HttpExchange;

import java.io.File;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import util.Http;
import util.Json;

/**
 * Раздача статики веб-приложения и 404 для неизвестных /api/*.
 */
public class StaticHandler implements com.sun.net.httpserver.HttpHandler {

    private static final Map<String, String> MIME = new HashMap<>();
    static {
        MIME.put("html", "text/html; charset=utf-8");
        MIME.put("htm", "text/html; charset=utf-8");
        MIME.put("css", "text/css; charset=utf-8");
        MIME.put("js", "application/javascript; charset=utf-8");
        MIME.put("json", "application/json; charset=utf-8");
        MIME.put("png", "image/png");
        MIME.put("jpg", "image/jpeg");
        MIME.put("jpeg", "image/jpeg");
        MIME.put("gif", "image/gif");
        MIME.put("svg", "image/svg+xml");
        MIME.put("ico", "image/x-icon");
        MIME.put("woff2", "font/woff2");
        MIME.put("woff", "font/woff");
        MIME.put("ttf", "font/ttf");
        MIME.put("txt", "text/plain; charset=utf-8");
    }

    private final Path webRoot;

    public StaticHandler() {
        String dir = System.getenv("WEB_DIR");
        if (dir == null || dir.isBlank()) dir = "web";
        this.webRoot = new File(dir).toPath().toAbsolutePath().normalize();
    }

    @Override
    public void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String method = Http.method(ex);

        // неизвестные API-пути — JSON 404
        if (path.startsWith("/api/")) {
            Http.sendJson(ex, 404, Json.error("Не найдено"));
            return;
        }
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            Http.sendJson(ex, 405, Json.error("Метод не поддерживается"));
            return;
        }

        String rel = path;
        if (rel.equals("/") || rel.isEmpty()) rel = "/index.html";
        while (rel.startsWith("/")) rel = rel.substring(1);
        try {
            rel = URLDecoder.decode(rel, StandardCharsets.UTF_8);
        } catch (Exception ignored) {}

        // защита от выхода за пределы web-каталога
        Path file = webRoot.resolve(rel).normalize();
        if (!file.startsWith(webRoot) || !Files.isRegularFile(file)) {
            Http.sendJson(ex, 404, Json.error("Не найдено"));
            return;
        }

        String ext = "";
        int dot = rel.lastIndexOf('.');
        if (dot >= 0) ext = rel.substring(dot + 1).toLowerCase();
        String contentType = MIME.getOrDefault(ext, "application/octet-stream");

        byte[] bytes = Files.readAllBytes(file);
        Http.sendBytes(ex, 200, bytes, contentType);
    }
}
