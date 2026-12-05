import com.sun.net.httpserver.HttpServer;
import handlers.CategoryHandler;
import handlers.HealthHandler;
import handlers.ReportHandler;
import handlers.SettingsHandler;
import handlers.StaticHandler;
import handlers.TaxHandler;
import handlers.TransactionHandler;
import storage.Database;

import java.net.InetSocketAddress;

/**
 * Точка входа Expense API.
 * REST: /api/health, /api/transactions, /api/categories, /api/settings,
 *       /api/taxes/calculate, /api/reports/summary.
 * Статика веб-приложения раздаётся с /.
 */
public class ExpenseServer {

    public static void main(String[] args) throws Exception {
        // попытка подключения к БД при старте (не фатально — повторится при запросах)
        try {
            Database.get();
        } catch (Exception e) {
            System.err.println("Database unavailable at startup: " + e.getMessage());
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/api/health", new HealthHandler());
        server.createContext("/api/transactions", new TransactionHandler());
        server.createContext("/api/categories", new CategoryHandler());
        server.createContext("/api/settings", new SettingsHandler());
        server.createContext("/api/taxes/calculate", new TaxHandler());
        server.createContext("/api/reports/summary", new ReportHandler());
        server.createContext("/", new StaticHandler());
        server.start();
        System.out.println("Expense Server started on http://localhost:8080");
    }
}
