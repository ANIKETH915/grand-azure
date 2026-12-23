package com.grandazure.backend.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import java.util.regex.Pattern;

/** The postgres profile must be selected explicitly. No fallback database or default secrets. */
@Configuration(proxyBeanMethods = false)
@Profile("postgres")
public class DatabaseConfiguration {
    private static final Pattern LOCAL = Pattern.compile(
            "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]{1,5}/[a-zA-Z0-9_-]+\\?sslmode=disable");
    private static final Pattern TLS = Pattern.compile(
            "jdbc:postgresql://[a-zA-Z0-9][a-zA-Z0-9.-]*(?::[0-9]{1,5})?/[a-zA-Z0-9_-]+\\?sslmode=verify-full(?:&channelBinding=require)?");

    static boolean isLocalUrl(String url) { return url != null && LOCAL.matcher(url).matches(); }
    static boolean isTlsUrl(String url) { return url != null && TLS.matcher(url).matches(); }

    private static String required(Environment env, String name) {
        String value = env.getProperty(name);
        if (value == null || value.isBlank() || value.contains("REPLACE_WITH_") || value.contains("CHANGE_ME")) {
            throw new IllegalStateException("Missing or unconfigured required setting: " + name);
        }
        return value.strip();
    }

    private static int poolSize(Environment env) {
        String raw = env.getProperty("GRANDAZURE_DB_MAX_POOL_SIZE");
        if (raw == null || raw.isBlank()) return 5;
        try {
            int n = Integer.parseInt(raw.strip());
            if (n >= 1 && n <= 20) return n;
        } catch (NumberFormatException ignored) {}
        throw new IllegalStateException("GRANDAZURE_DB_MAX_POOL_SIZE must be an integer between 1 and 20.");
    }

    private static HikariConfig hikariConfig(Environment env, String poolName, int maxPoolSize) {
        if (!"true".equals(env.getProperty("GRANDAZURE_DB_MIGRATE"))) {
            throw new IllegalStateException("PostgreSQL startup requires explicit GRANDAZURE_DB_MIGRATE=true for an approved dedicated database.");
        }
        String url = required(env, "GRANDAZURE_DB_URL");
        if (!isLocalUrl(url) && !isTlsUrl(url)) {
            throw new IllegalStateException("Use loopback PostgreSQL with sslmode=disable or a TLS-verified PostgreSQL URL with sslmode=verify-full; no embedded credentials.");
        }
        // Backend JVM only; pgjdbc otherwise sends the legacy Windows Asia/Calcutta alias.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        HikariConfig config = new HikariConfig();
        config.setPoolName(poolName);
        config.setJdbcUrl(url);
        config.setUsername(required(env, "GRANDAZURE_DB_USER"));
        config.setPassword(required(env, "GRANDAZURE_DB_PASSWORD"));
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(0);
        config.setIdleTimeout(300000);
        config.setMaxLifetime(900000);
        config.setConnectionTimeout(10000);
        config.setValidationTimeout(3000);
        config.setInitializationFailTimeout(30_000);
        config.addDataSourceProperty("connectTimeout", "5");
        config.addDataSourceProperty("socketTimeout", "30");
        if (isTlsUrl(url)) {
            // Validate server certificate with the Java trust store, plus PG hostname verification.
            config.addDataSourceProperty("sslfactory", "org.postgresql.ssl.DefaultJavaSSLFactory");
        }
        return config;
    }

    @Bean(destroyMethod = "close")
    public HikariDataSource dataSource(Environment env) {
        return new HikariDataSource(hikariConfig(env, "grand-azure-postgres", poolSize(env)));
    }

    @Bean
    public FlywayMigrationStrategy flywayMigrationStrategy(Environment env) {
        return flyway -> {
            if (poolSize(env) >= 2) {
                flyway.migrate();
                return;
            }
            // Flyway PostgreSQL locking requires 2 concurrent connections during startup migration.
            try (HikariDataSource migrationPool = new HikariDataSource(hikariConfig(env, "grand-azure-flyway", 2))) {
                Flyway.configure()
                        .configuration(flyway.getConfiguration())
                        .dataSource(migrationPool)
                        .load()
                        .migrate();
            }
        };
    }
}
