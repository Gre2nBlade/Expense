package services;

import java.sql.ResultSet;

import storage.Database;
import util.Json;

/**
 * Сводные отчёты за период.
 */
public final class ReportService {

    private ReportService() {}

    /** JSON-сводка: доходы, расходы, баланс, по категориям, налог. */
    public static String summary(String from, String to) throws Exception {
        // cache-aside: пробуем получить из Redis
        String cacheKey = Cache.summaryKey(from, to);
        String cached = Cache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        String result = computeSummary(from, to);

        // кладём в кэш, если Redis доступен
        Cache.set(cacheKey, result, Cache.SUMMARY_TTL_SECONDS);
        return result;
    }

    private static String computeSummary(String from, String to) throws Exception {
        double income;
        double expense;
        try (ResultSet rs = Database.query(
                "SELECT COALESCE(SUM(amount) FILTER (WHERE type = 'income'), 0), " +
                        "COALESCE(SUM(amount) FILTER (WHERE type = 'expense'), 0) " +
                        "FROM transactions WHERE date BETWEEN ? AND ?", from, to)) {
            rs.next();
            income = TaxCalculator.round2(rs.getBigDecimal(1).doubleValue());
            expense = TaxCalculator.round2(rs.getBigDecimal(2).doubleValue());
        }

        double balance = TaxCalculator.round2(income - expense);

        StringBuilder byCategory = new StringBuilder();
        try (ResultSet rs = Database.query(
                "SELECT COALESCE(c.name, 'Без категории') AS name, SUM(t.amount) AS amount " +
                        "FROM transactions t LEFT JOIN categories c ON c.id = t.category_id " +
                        "WHERE t.date BETWEEN ? AND ? GROUP BY 1 ORDER BY amount DESC", from, to)) {
            java.util.List<String> items = new java.util.ArrayList<>();
            while (rs.next()) {
                items.add("{\"name\":" + Json.quote(rs.getString(1)) +
                        ",\"amount\":" + Json.num(TaxCalculator.round2(rs.getBigDecimal(2).doubleValue())) + "}");
            }
            byCategory.append('[').append(String.join(",", items)).append(']');
        }

        // настройки налогов
        boolean taxEnabled;
        double taxRate;
        try (ResultSet rs = Database.query("SELECT tax_enabled, tax_rate FROM settings WHERE id = 1")) {
            rs.next();
            taxEnabled = rs.getBoolean(1);
            taxRate = rs.getBigDecimal(2).doubleValue();
        }
        double taxAmount = taxEnabled ? TaxCalculator.calculate(income, taxRate) : 0.0;

        return "{\"total_income\":" + Json.num(income) +
                ",\"total_expense\":" + Json.num(expense) +
                ",\"balance\":" + Json.num(balance) +
                ",\"by_category\":" + byCategory +
                ",\"tax\":{\"enabled\":" + taxEnabled +
                ",\"amount\":" + Json.num(taxAmount) + "}}";
    }
}
