package handlers;

import com.sun.net.httpserver.HttpExchange;

import java.util.Map;

import services.ReportService;
import util.Http;
import util.Json;
import util.Validate;

/**
 * Сводка за период: GET /api/reports/summary?from=...&to=...
 */
public class ReportHandler implements com.sun.net.httpserver.HttpHandler {

    @Override
    public void handle(HttpExchange ex) throws java.io.IOException {
        try {
            if (!"GET".equals(Http.method(ex))) {
                Http.sendJson(ex, 405, Json.error("Метод не поддерживается"));
                return;
            }
            String[] seg = Http.pathSegments(ex, "/api/reports/summary");
            if (seg.length != 0) {
                Http.sendJson(ex, 404, Json.error("Не найдено"));
                return;
            }

            Map<String, String> q = Http.queryParams(ex);
            String from = q.get("from");
            String to = q.get("to");
            if (from == null || from.isEmpty() || to == null || to.isEmpty()) {
                Http.sendJson(ex, 400, Json.error("Требуются параметры from и to (YYYY-MM-DD)"));
                return;
            }
            if (!Validate.isValidDate(from) || !Validate.isValidDate(to)) {
                Http.sendJson(ex, 400, Json.error("from/to: ожидается дата YYYY-MM-DD"));
                return;
            }

            Http.sendJson(ex, 200, ReportService.summary(from, to));
        } catch (Exception e) {
            e.printStackTrace();
            Http.sendJson(ex, 500, Json.error(e.getMessage()));
        }
    }
}
