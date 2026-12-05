package handlers;

import com.sun.net.httpserver.HttpExchange;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import models.Category;
import services.Cache;
import storage.Database;
import util.Http;
import util.Json;
import util.Validate;

/**
 * CRUD категорий: GET/POST /api/categories, GET? нет — PUT/DELETE /api/categories/{id}.
 */
public class CategoryHandler implements com.sun.net.httpserver.HttpHandler {

    @Override
    public void handle(HttpExchange ex) throws java.io.IOException {
        try {
            String method = Http.method(ex);
            String[] seg = Http.pathSegments(ex, "/api/categories");

            if (seg.length == 0) {
                if ("GET".equals(method)) {
                    list(ex);
                } else if ("POST".equals(method)) {
                    create(ex);
                } else {
                    Http.sendJson(ex, 405, Json.error("Метод не поддерживается"));
                }
            } else if (seg.length == 1) {
                int id;
                try {
                    id = Integer.parseInt(seg[0]);
                } catch (NumberFormatException e) {
                    Http.sendJson(ex, 400, Json.error("Некорректный формат ID"));
                    return;
                }
                if ("PUT".equals(method)) {
                    update(ex, id);
                } else if ("DELETE".equals(method)) {
                    delete(ex, id);
                } else if ("GET".equals(method)) {
                    get(ex, id);
                } else {
                    Http.sendJson(ex, 405, Json.error("Метод не поддерживается"));
                }
            } else {
                Http.sendJson(ex, 404, Json.error("Не найдено"));
            }
        } catch (Exception e) {
            e.printStackTrace();
            Http.sendJson(ex, 500, Json.error(e.getMessage()));
        }
    }

    private static Category readCategory(ResultSet rs) throws Exception {
        return new Category(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("type"),
                rs.getString("color"));
    }

    private static Category getById(int id) throws Exception {
        try (PreparedStatement ps = Database.prepare(
                "SELECT id, name, type, color FROM categories WHERE id = ?", id);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return readCategory(rs);
            return null;
        }
    }

    private void list(HttpExchange ex) throws Exception {
        List<String> items = new ArrayList<>();
        try (PreparedStatement ps = Database.prepare(
                "SELECT id, name, type, color FROM categories ORDER BY type, name");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                items.add(readCategory(rs).toJson());
            }
        }
        Http.sendJson(ex, 200, "[" + String.join(",", items) + "]");
    }

    private void get(HttpExchange ex, int id) throws Exception {
        Category c = getById(id);
        if (c == null) {
            Http.sendJson(ex, 404, Json.error("Категория не найдена"));
            return;
        }
        Http.sendJson(ex, 200, c.toJson());
    }

    private void create(HttpExchange ex) throws Exception {
        Map<String, Object> body = Json.parseObject(Http.readBody(ex));

        String name = Json.getString(body, "name");
        String type = Json.getString(body, "type");
        String color = Json.getString(body, "color");
        if (color == null || !Validate.isHexColor(color)) color = "#87A9FF";

        String error = validateFields(name, type);
        if (error != null) {
            Http.sendJson(ex, 400, Json.error(error));
            return;
        }

        try (PreparedStatement ps = Database.prepare(
                "INSERT INTO categories (name, type, color) VALUES (?, ?, ?) RETURNING id",
                name.trim(), type, color)) {
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Category c = getById(rs.getInt(1));
                Http.sendJson(ex, 201, c.toJson());
            }
        }
    }

    private void update(HttpExchange ex, int id) throws Exception {
        Category existing = getById(id);
        if (existing == null) {
            Http.sendJson(ex, 404, Json.error("Категория не найдена"));
            return;
        }

        Map<String, Object> body = Json.parseObject(Http.readBody(ex));

        StringBuilder set = new StringBuilder();
        List<Object> params = new ArrayList<>();

        if (body.containsKey("name")) {
            String name = Json.getString(body, "name");
            if (name == null || name.trim().isEmpty()) {
                Http.sendJson(ex, 400, Json.error("name не может быть пустым"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("name = ?");
            params.add(name.trim());
        }
        if (body.containsKey("type")) {
            String type = Json.getString(body, "type");
            if (!Validate.isValidType(type)) {
                Http.sendJson(ex, 400, Json.error("type должен быть income или expense"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("type = ?");
            params.add(type);
        }
        if (body.containsKey("color")) {
            String color = Json.getString(body, "color");
            if (color != null && !Validate.isHexColor(color)) {
                Http.sendJson(ex, 400, Json.error("color: ожидается HEX-цвет вида #RRGGBB"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("color = ?");
            params.add(color != null ? color : "#87A9FF");
        }

        if (set.length() == 0) {
            Http.sendJson(ex, 400, Json.error("Нет полей для обновления"));
            return;
        }

        params.add(id);
        try (PreparedStatement ps = Database.prepare(
                "UPDATE categories SET " + set + " WHERE id = ?", params.toArray())) {
            if (ps.executeUpdate() == 0) {
                Http.sendJson(ex, 404, Json.error("Категория не найдена"));
                return;
            }
        }
        Cache.invalidateReports();
        Http.sendJson(ex, 200, getById(id).toJson());
    }

    private void delete(HttpExchange ex, int id) throws Exception {
        Category existing = getById(id);
        if (existing == null) {
            Http.sendJson(ex, 404, Json.error("Категория не найдена"));
            return;
        }

        java.sql.Connection conn = Database.get();
        boolean oldAuto = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            // отвязываем транзакции от удаляемой категории
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE transactions SET category_id = NULL WHERE category_id = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM categories WHERE id = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            conn.commit();
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(oldAuto);
        }

        Cache.invalidateReports();
        Http.sendJson(ex, 200, "{\"status\":\"deleted\",\"id\":" + id + "}");
    }

    private static String validateFields(String name, String type) {
        if (name == null || name.trim().isEmpty()) return "name не может быть пустым";
        if (!Validate.isValidType(type)) return "type должен быть income или expense";
        return null;
    }
}
