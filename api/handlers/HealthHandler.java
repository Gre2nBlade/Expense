package handlers;

import com.sun.net.httpserver.HttpExchange;

import storage.Database;
import util.Http;
import util.Json;

/**
 * Проверка живости сервера и базы: GET /api/health.
 */
public class HealthHandler implements com.sun.net.httpserver.HttpHandler {

    @Override
    public void handle(HttpExchange ex) throws java.io.IOException {
        try {
            if (!"GET".equals(Http.method(ex))) {
                Http.sendJson(ex, 405, Json.error("Метод не поддерживается"));
                return;
            }
            boolean dbOk = Database.ping();
            Http.sendJson(ex, 200,
                    "{\"status\":\"ok\",\"database\":\"" + (dbOk ? "connected" : "disconnected") + "\"}");
        } catch (Exception e) {
            Http.sendJson(ex, 500, Json.error(e.getMessage()));
        }
    }
}
