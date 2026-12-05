package services;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.time.Duration;
import java.util.Set;

/**
 * Кэш сводных отчётов (cache-aside) на Redis.
 *
 * Ключ: report:summary:{from}:{to}:v{N}, TTL 300 секунд.
 * При недоступности Redis кэш отключается, API работает напрямую с PostgreSQL.
 */
public final class Cache {

    public static final String SUMMARY_PREFIX = "report:summary:";
    public static final int SUMMARY_TTL_SECONDS = 300;
    private static final String SUMMARY_VERSION = "v1";

    private static JedisPool pool;
    private static volatile boolean enabled = false;

    private Cache() {}

    static {
        init();
    }

    private static void init() {
        String host = getEnv("REDIS_HOST", "");
        if (host.isBlank()) {
            System.out.println("Redis: REDIS_HOST не задан — работаем без кэша");
            return;
        }
        int port = Integer.parseInt(getEnv("REDIS_PORT", "6379"));
        try {
            JedisPoolConfig cfg = new JedisPoolConfig();
            cfg.setMaxTotal(8);
            cfg.setMaxIdle(4);
            cfg.setMinIdle(1);
            cfg.setJmxEnabled(false);
            cfg.setBlockWhenExhausted(true);
            cfg.setMaxWait(Duration.ofMillis(1500));
            pool = new JedisPool(cfg, host, port, 2000);
            try (Jedis jedis = pool.getResource()) {
                jedis.ping();
            }
            enabled = true;
            System.out.println("Redis connected at " + host + ":" + port);
        } catch (Exception e) {
            enabled = false;
            System.out.println("Redis unavailable (" + e.getMessage() + ") — работаем без кэша");
        }
    }

    public static boolean isEnabled() {
        return enabled;
    }

    /** Ключ кэша сводки за период. */
    public static String summaryKey(String from, String to) {
        return SUMMARY_PREFIX + from + ":" + to + ":" + SUMMARY_VERSION;
    }

    public static String get(String key) {
        if (!enabled) return null;
        try (Jedis jedis = pool.getResource()) {
            return jedis.get(key);
        } catch (Exception e) {
            return null;
        }
    }

    public static void set(String key, String value, int ttlSeconds) {
        if (!enabled) return;
        try (Jedis jedis = pool.getResource()) {
            jedis.setex(key, ttlSeconds, value);
        } catch (Exception ignored) {
            // кэш необязателен — молча пропускаем
        }
    }

    /** Удаление всех ключей кэша отчётов. */
    public static void invalidateReports() {
        if (!enabled) return;
        try (Jedis jedis = pool.getResource()) {
            Set<String> keys = jedis.keys(SUMMARY_PREFIX + "*");
            if (keys != null && !keys.isEmpty()) {
                jedis.del(keys.toArray(new String[0]));
            }
        } catch (Exception ignored) {
        }
    }

    private static String getEnv(String key, String def) {
        String val = System.getenv(key);
        return (val != null && !val.isBlank()) ? val : def;
    }
}
