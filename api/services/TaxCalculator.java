package services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;

import storage.Database;

/**
 * Расчёт налогов: процент от дохода за период.
 * Работает только при включённых налогах в настройках.
 */
public final class TaxCalculator {

    private TaxCalculator() {}

    /** Сумма доходов за период (YYYY-MM-DD). */
    public static double totalIncome(String from, String to) throws Exception {
        try (ResultSet rs = Database.query(
                "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'income' AND date BETWEEN ? AND ?",
                from, to)) {
            rs.next();
            return rs.getBigDecimal(1).doubleValue();
        }
    }

    /** Налог с дохода за период. */
    public static double calculate(double totalIncome, double rate) {
        return BigDecimal.valueOf(totalIncome)
                .multiply(BigDecimal.valueOf(rate))
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    /** Округление до 2 знаков. */
    public static double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
