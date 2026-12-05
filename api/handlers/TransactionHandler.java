package handlers;

import com.sun.net.httpserver.HttpExchange;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import models.Transaction;
import services.Cache;
import storage.Database;
import util.Http;
import util.Json;
import util.Validate;

/**
 * CRUD транзакций: GET/POST /api/transactions, GET/PUT/DELETE /api/transactions/{id}.
 */
public class TransactionHandler implements com.sun.net.httpserver.HttpHandler {

    @Override
    public void handle(HttpExchange ex) throws java.io.IOException {
        try {
            String method = Http.method(ex);
            String[] seg = Http.pathSegments(ex, "/api/transactions");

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
                if ("GET".equals(method)) {
                    get(ex, id);
                } else if ("PUT".equals(method)) {
                    update(ex, id);
                } else if ("DELETE".equals(method)) {
                    delete(ex, id);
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

    // ---------- чтение ----------

    private static Transaction readTransaction(ResultSet rs) throws Exception {
        return new Transaction(
                rs.getInt("id"),
                rs.getString("type"),
                rs.getBigDecimal("amount").doubleValue(),
                rs.getInt("category_id") == 0 && rs.getObject("category_id") == null ? null : rs.getInt("category_id"),
                rs.getString("date"),
                rs.getString("comment"));
    }

    private static Transaction getById(int id) throws Exception {
        try (PreparedStatement ps = Database.prepare(
                "SELECT id, type, amount, category_id, date, comment FROM transactions WHERE id = ?", id);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return readTransaction(rs);
            return null;
        }
    }

    // ---------- список ----------

    private void list(HttpExchange ex) throws Exception {
        Map<String, String> q = Http.queryParams(ex);

        StringBuilder sql = new StringBuilder(
                "SELECT id, type, amount, category_id, date, comment FROM transactions WHERE 1=1");
        List<Object> params = new ArrayList<>();

        String type = q.get("type");
        if (type != null && !type.isEmpty()) {
            if (!Validate.isValidType(type)) {
                Http.sendJson(ex, 400, Json.error("type должен быть income или expense"));
                return;
            }
            sql.append(" AND type = ?");
            params.add(type);
        }
        String categoryId = q.get("category_id");
        if (categoryId != null && !categoryId.isEmpty()) {
            try {
                sql.append(" AND category_id = ?");
                params.add(Integer.parseInt(categoryId));
            } catch (NumberFormatException e) {
                Http.sendJson(ex, 400, Json.error("category_id должен быть числом"));
                return;
            }
        }
        String from = q.get("from");
        if (from != null && !from.isEmpty()) {
            if (!Validate.isValidDate(from)) {
                Http.sendJson(ex, 400, Json.error("from: ожидается дата YYYY-MM-DD"));
                return;
            }
            sql.append(" AND date >= ?");
            params.add(from);
        }
        String to = q.get("to");
        if (to != null && !to.isEmpty()) {
            if (!Validate.isValidDate(to)) {
                Http.sendJson(ex, 400, Json.error("to: ожидается дата YYYY-MM-DD"));
                return;
            }
            sql.append(" AND date <= ?");
            params.add(to);
        }

        int limit = parseLimit(q.get("limit"), 100);
        int offset = parseOffset(q.get("offset"));
        sql.append(" ORDER BY date DESC, id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<String> items = new ArrayList<>();
        try (PreparedStatement ps = Database.prepare(sql.toString(), params.toArray());
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                items.add(readTransaction(rs).toJson());
            }
        }
        Http.sendJson(ex, 200, "[" + String.join(",", items) + "]");
    }

    private static int parseLimit(String s, int def) {
        try {
            int v = Integer.parseInt(s);
            return Math.max(1, Math.min(v, 500));
        } catch (Exception e) {
            return def;
        }
    }

    private static int parseOffset(String s) {
        try {
            return Math.max(0, Integer.parseInt(s));
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------- создание ----------

    private void create(HttpExchange ex) throws Exception {
        Map<String, Object> body = Json.parseObject(Http.readBody(ex));

        String type = Json.getString(body, "type");
        Double amount = Json.getDouble(body, "amount");
        String date = Json.getString(body, "date");
        String comment = Json.getString(body, "comment");
        Integer categoryId = Json.getInt(body, "category_id");

        String error = validateFields(type, amount, date, categoryId);
        if (error != null) {
            Http.sendJson(ex, 400, Json.error(error));
            return;
        }

        try (PreparedStatement ps = Database.prepare(
                "INSERT INTO transactions (type, amount, category_id, date, comment) VALUES (?, ?, ?, ?, ?) RETURNING id",
                type, amount, categoryId, date, comment != null ? comment : "")) {
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Transaction t = getById(rs.getInt(1));
                Cache.invalidateReports();
                Http.sendJson(ex, 201, t.toJson());
            }
        }
    }

    // ---------- получение по ID ----------

    private void get(HttpExchange ex, int id) throws Exception {
        Transaction t = getById(id);
        if (t == null) {
            Http.sendJson(ex, 404, Json.error("Транзакция не найдена"));
            return;
        }
        Http.sendJson(ex, 200, t.toJson());
    }

    // ---------- обновление ----------

    private void update(HttpExchange ex, int id) throws Exception {
        Transaction existing = getById(id);
        if (existing == null) {
            Http.sendJson(ex, 404, Json.error("Транзакция не найдена"));
            return;
        }

        Map<String, Object> body = Json.parseObject(Http.readBody(ex));

        StringBuilder set = new StringBuilder();
        List<Object> params = new ArrayList<>();

        if (body.containsKey("type")) {
            String type = Json.getString(body, "type");
            if (!Validate.isValidType(type)) {
                Http.sendJson(ex, 400, Json.error("type должен быть income или expense"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("type = ?");
            params.add(type);
        }
        if (body.containsKey("amount")) {
            Double amount = Json.getDouble(body, "amount");
            if (amount == null || amount <= 0) {
                Http.sendJson(ex, 400, Json.error("amount должен быть положительным числом"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("amount = ?");
            params.add(amount);
        }
        if (body.containsKey("category_id")) {
            Integer categoryId = Json.getInt(body, "category_id");
            if (categoryId != null && !categoryExists(categoryId)) {
                Http.sendJson(ex, 400, Json.error("Категория с id " + categoryId + " не найдена"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("category_id = ?");
            params.add(categoryId);
        }
        if (body.containsKey("date")) {
            String date = Json.getString(body, "date");
            if (!Validate.isValidDate(date)) {
                Http.sendJson(ex, 400, Json.error("date: ожидается дата YYYY-MM-DD"));
                return;
            }
            set.append(set.length() == 0 ? "" : ", ").append("date = ?");
            params.add(date);
        }
        if (body.containsKey("comment")) {
            String comment = Json.getString(body, "comment");
            set.append(set.length() == 0 ? "" : ", ").append("comment = ?");
            params.add(comment != null ? comment : "");
        }

        if (set.length() == 0) {
            Http.sendJson(ex, 400, Json.error("Нет полей для обновления"));
            return;
        }

        params.add(id);
        try (PreparedStatement ps = Database.prepare(
                "UPDATE transactions SET " + set + " WHERE id = ?", params.toArray())) {
            if (ps.executeUpdate() == 0) {
                Http.sendJson(ex, 404, Json.error("Транзакция не найдена"));
                return;
            }
        }
        Cache.invalidateReports();
        Http.sendJson(ex, 200, getById(id).toJson());
    }

    // ---------- удаление ----------

    private void delete(HttpExchange ex, int id) throws Exception {
        try (PreparedStatement ps = Database.prepare("DELETE FROM transactions WHERE id = ?", id)) {
            if (ps.executeUpdate() == 0) {
                Http.sendJson(ex, 404, Json.error("Транзакция не найдена"));
                return;
            }
        }
        Cache.invalidateReports();
        Http.sendJson(ex, 200, "{\"status\":\"deleted\",\"id\":" + id + "}");
    }

    // ---------- валидация (общая) ----------

    private static String validateFields(String type, Double amount, String date, Integer categoryId) throws Exception {
        if (!Validate.isValidType(type)) return "type должен быть income или expense";
        if (amount == null || amount <= 0) return "amount должен быть положительным числом";
        if (!Validate.isValidDate(date)) return "date: ожидается дата YYYY-MM-DD";
        if (categoryId != null && !categoryExists(categoryId)) return "Категория с id " + categoryId + " не найдена";
        return null;
    }

    private static boolean categoryExists(int id) throws Exception {
        try (PreparedStatement ps = Database.prepare("SELECT 1 FROM categories WHERE id = ?", id);
             ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }
}
