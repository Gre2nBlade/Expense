package handlers;

import com.sun.net.httpserver.HttpExchange;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Map;

import models.Settings;
import services.Cache;
import storage.Database;
import util.Http;
import util.Json;

/**
 * Настройки: GET /api/settings, PUT /api/settings.
 */
public class SettingsHandler implements com.sun.net.httpserver.HttpHandler {

    @Override
    public void handle(HttpExchange ex) throws java.io.IOException {
        try {
            String method = Http.method(ex);
            String[] seg = Http.pathSegments(ex, "/api/settings");

            if (seg.length != 0) {
                Http.sendJson(ex, 404, Json.error("Не найдено"));
                return;
            }
            if ("GET".equals(method)) {
                get(ex);
            } else if ("PUT".equals(method)) {
                put(ex);
            } else {
                Http.sendJson(ex, 405, Json.error("Метод не поддерживается"));
            }
        } catch (Exception e) {
            e.printStackTrace();
            Http.sendJson(ex, 500, Json.error(e.getMessage()));
        }
    }

    private static Settings read() throws Exception {
        try (PreparedStatement ps = Database.prepare("SELECT tax_enabled, tax_rate FROM settings WHERE id = 1");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return new Settings(rs.getBoolean(1), rs.getBigDecimal(2).doubleValue());
        }
    }

    private void get(HttpExchange ex) throws Exception {
        Http.sendJson(ex, 200, read().toJson());
    }

    private void put(HttpExchange ex) throws Exception {
        Map<String, Object> body = Json.parseObject(Http.readBody(ex));

        StringBuilder set = new StringBuilder();
        java.util.List<Object> params = new java.util.ArrayList<>();

        if (body.containsKey("tax_enabled")) {
            Boolean enabled = Json.getBoolean(body, "tax_enabled");
            if (enabled == null) {
                Http.sendJson(ex, 400, Json.error("tax_enabled должен быть true или false"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("tax_enabled = ?");
            params.add(enabled);
        }
        if (body.containsKey("tax_rate")) {
            Double rate = Json.getDouble(body, "tax_rate");
            if (rate == null || rate < 0 || rate > 1) {
                Http.sendJson(ex, 400, Json.error("tax_rate должен быть числом от 0 до 1 (например, 0.13)"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("tax_rate = ?");
            params.add(rate);
        }

        if (set.length() == 0) {
            Http.sendJson(ex, 400, Json.error("Нет полей для обновления"));
            return;
        }

        try (PreparedStatement ps = Database.prepare(
                "UPDATE settings SET " + set + " WHERE id = 1", params.toArray())) {
            ps.executeUpdate();
        }
        Cache.invalidateReports();
        Http.sendJson(ex, 200, read().toJson());
    }
}
