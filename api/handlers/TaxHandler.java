package handlers;

import com.sun.net.httpserver.HttpExchange;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Map;

import services.TaxCalculator;
import storage.Database;
import util.Http;
import util.Json;
import util.Validate;

/**
 * Расчёт налогов: GET /api/taxes/calculate?from=...&to=...
 */
public class TaxHandler implements com.sun.net.httpserver.HttpHandler {

    @Override
    public void handle(HttpExchange ex) throws java.io.IOException {
        try {
            if (!"GET".equals(Http.method(ex))) {
                Http.sendJson(ex, 405, Json.error("Метод не поддерживается"));
                return;
            }
            String[] seg = Http.pathSegments(ex, "/api/taxes/calculate");
            if (seg.length != 0) {
                Http.sendJson(ex, 404, Json.error("Не найдено"));
                return;
            }
            calculate(ex);
        } catch (Exception e) {
            e.printStackTrace();
            Http.sendJson(ex, 500, Json.error(e.getMessage()));
        }
    }

    private void calculate(HttpExchange ex) throws Exception {
        // настройки
        boolean taxEnabled;
        double taxRate;
        try (PreparedStatement ps = Database.prepare("SELECT tax_enabled, tax_rate FROM settings WHERE id = 1");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            taxEnabled = rs.getBoolean(1);
            taxRate = rs.getBigDecimal(2).doubleValue();
        }

        Map<String, String> q = Http.queryParams(ex);
        String from = q.get("from");
        String to = q.get("to");

        if (!taxEnabled) {
            Http.sendJson(ex, 200,
                    "{\"enabled\":false,\"message\":" + Json.quote("Расчёт налогов отключён") + "}");
            return;
        }

        if (from == null || from.isEmpty() || to == null || to.isEmpty()) {
            Http.sendJson(ex, 400, Json.error("Требуются параметры from и to (YYYY-MM-DD)"));
            return;
        }
        if (!Validate.isValidDate(from) || !Validate.isValidDate(to)) {
            Http.sendJson(ex, 400, Json.error("from/to: ожидается дата YYYY-MM-DD"));
            return;
        }

        double totalIncome = TaxCalculator.totalIncome(from, to);
        double taxAmount = TaxCalculator.calculate(totalIncome, taxRate);

        Http.sendJson(ex, 200,
                "{\"enabled\":true," +
                        "\"period\":{\"from\":" + Json.quote(from) + ",\"to\":" + Json.quote(to) + "}," +
                        "\"total_income\":" + Json.num(totalIncome) + "," +
                        "\"tax_rate\":" + Json.num(taxRate) + "," +
                        "\"tax_amount\":" + Json.num(taxAmount) + "}");
    }
}
