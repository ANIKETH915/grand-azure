package database;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class DatabaseInitializer {
    private DatabaseInitializer() { }

    public static synchronized void initialize() throws Exception {
        Path dbPath = DatabaseConfig.getDatabasePath();
        Files.createDirectories(dbPath.toAbsolutePath().getParent());
        List<String> statements = loadSchema();
        // Initialize before warming the pool. Never replace an existing database.
        try (Connection conn = DriverManager.getConnection(DatabaseConfig.getUrl(),
                DatabaseConfig.getUser(), DatabaseConfig.getPassword())) {
            conn.setAutoCommit(false);
            try (Statement statement = conn.createStatement()) {
                for (String sql : statements) {
                    statement.executeUpdate(sql);
                }
                conn.commit();
            } catch (Exception failure) {
                try { conn.rollback(); } catch (Exception rollback) { failure.addSuppressed(rollback); }
                throw failure;
            }
        }
        DatabaseConnection.warmup();
        String upload = DatabaseConfig.getUploadDir();
        if (upload != null && !upload.isBlank()) {
            System.setProperty("hotel.upload.dir", upload);
        }
    }

    private static List<String> loadSchema() throws Exception {
        InputStream in = DatabaseInitializer.class.getResourceAsStream("/db/desktop-schema.sql");
        if (in == null) throw new IllegalStateException("Missing /db/desktop-schema.sql");
        List<String> statements = new ArrayList<>();
        // This controlled resource uses exactly one complete statement per line.
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("--")) continue;
                if (!line.endsWith(";")) throw new IllegalStateException("Incomplete schema statement");
                statements.add(line.substring(0, line.length() - 1));
            }
        }
        if (statements.isEmpty()) throw new IllegalStateException("Empty desktop schema");
        return statements;
    }
}
