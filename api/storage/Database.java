package storage;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * Управление подключением к PostgreSQL и схемой базы данных.
 */
public final class Database {

    private static Connection conn;
    private static final int MAX_ATTEMPTS = 15;

    private Database() {}

    /** Ленивое подключение + инициализация схемы. */
    public static synchronized Connection get() {
        try {
            if (conn == null || conn.isClosed()) {
                connect();
                initSchema();
            }
            return conn;
        } catch (Exception e) {
            throw new RuntimeException("Database unavailable: " + e.getMessage(), e);
        }
    }

    private static void connect() throws Exception {
        String host = getEnv("DB_HOST", "localhost");
        String port = getEnv("DB_PORT", "5432");
        String dbName = getEnv("DB_NAME", "app");
        String user = getEnv("DB_USER", "postgres");
        String pass = getEnv("DB_PASSWORD", "1234");
        String url = "jdbc:postgresql://" + host + ":" + port + "/" + dbName;
        System.out.println("Connecting to database at " + url + "...");
        int attempts = MAX_ATTEMPTS;
        while (attempts > 0) {
            try {
                conn = DriverManager.getConnection(url, user, pass);
                System.out.println("Connected to PostgreSQL.");
                return;
            } catch (Exception e) {
                attempts--;
                System.out.println("Waiting for PostgreSQL (" + e.getMessage() + "), attempts left: " + attempts);
                try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
            }
        }
        throw new IllegalStateException("Could not connect to PostgreSQL after " + MAX_ATTEMPTS + " attempts");
    }

    private static void initSchema() throws Exception {
        try (Statement stmt = conn.createStatement()) {
            // транзакции
            stmt.execute("CREATE TABLE IF NOT EXISTS transactions (" +
                    "id SERIAL PRIMARY KEY, " +
                    "type VARCHAR(20) NOT NULL, " +
                    "amount NUMERIC(10, 2) NOT NULL, " +
                    "category_id INT, " +
                    "date VARCHAR(20) NOT NULL, " +
                    "comment VARCHAR(255) DEFAULT '' " +
                    ")");
            // категории
            stmt.execute("CREATE TABLE IF NOT EXISTS categories (" +
                    "id SERIAL PRIMARY KEY, " +
                    "name VARCHAR(100) NOT NULL, " +
                    "type VARCHAR(20) NOT NULL, " +
                    "color VARCHAR(7) DEFAULT '#87A9FF' " +
                    ")");
            // настройки — одна строка с id = 1
            stmt.execute("CREATE TABLE IF NOT EXISTS settings (" +
                    "id INT PRIMARY KEY, " +
                    "tax_enabled BOOLEAN NOT NULL DEFAULT FALSE, " +
                    "tax_rate NUMERIC(6, 4) NOT NULL DEFAULT 0.13 " +
                    ")");
            stmt.execute("INSERT INTO settings (id) VALUES (1) ON CONFLICT (id) DO NOTHING");
        }
    }

    /** Проверка живости БД. */
    public static boolean ping() {
        try (Statement s = get().createStatement()) {
            s.execute("SELECT 1");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static String getEnv(String key, String def) {
        String val = System.getenv(key);
        return (val != null && !val.isBlank()) ? val : def;
    }

    /** Утилита: получить первый ResultSet для запроса с параметрами. */
    public static ResultSet query(String sql, Object... params) throws Exception {
        PreparedStatement ps = get().prepareStatement(sql);
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
        return ps.executeQuery();
    }

    public static PreparedStatement prepare(String sql, Object... params) throws Exception {
        PreparedStatement ps = get().prepareStatement(sql);
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
        return ps;
    }
}
