package com.veyrion.wardrobe.database;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * SQLite dengan SATU koneksi dan SATU thread khusus. Semua akses lewat {@link #supply} agar tidak
 * pernah menyentuh main thread dan tidak ada akses koneksi paralel.
 */
public final class Database {

    @FunctionalInterface
    public interface SqlFunction<T, R> {
        R apply(T t) throws SQLException;
    }

    /** Migrasi berurutan. Indeks + 1 = nomor versi skema. Jangan ubah yang sudah dirilis; tambahkan baru. */
    private static final List<List<String>> MIGRATIONS = List.of(
            List.of(
                    "CREATE TABLE mirrors ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                            + "owner_uuid TEXT NOT NULL,"
                            + "world_uuid TEXT NOT NULL,"
                            + "world_name TEXT NOT NULL,"
                            + "x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,"
                            + "entity_uuid TEXT,"
                            + "created_at INTEGER NOT NULL,"
                            + "UNIQUE(world_uuid, x, y, z))",
                    "CREATE TABLE mirror_trusted ("
                            + "mirror_id INTEGER NOT NULL REFERENCES mirrors(id) ON DELETE CASCADE,"
                            + "player_uuid TEXT NOT NULL,"
                            + "player_name TEXT NOT NULL,"
                            + "PRIMARY KEY(mirror_id, player_uuid))",
                    "CREATE TABLE outfits ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                            + "owner_uuid TEXT NOT NULL,"
                            + "name TEXT NOT NULL COLLATE NOCASE,"
                            + "skin_url TEXT NOT NULL,"
                            + "model TEXT NOT NULL,"
                            + "created_at INTEGER NOT NULL,"
                            + "UNIQUE(owner_uuid, name))",
                    "CREATE INDEX idx_outfits_owner ON outfits(owner_uuid)",
                    "CREATE TABLE player_skin ("
                            + "uuid TEXT PRIMARY KEY,"
                            + "skin_url TEXT NOT NULL,"
                            + "model TEXT NOT NULL,"
                            + "texture_value TEXT NOT NULL,"
                            + "texture_signature TEXT NOT NULL,"
                            + "updated_at INTEGER NOT NULL)",
                    "CREATE TABLE skin_cache ("
                            + "cache_key TEXT PRIMARY KEY,"
                            + "texture_value TEXT NOT NULL,"
                            + "texture_signature TEXT NOT NULL,"
                            + "texture_url TEXT,"
                            + "created_at INTEGER NOT NULL)"
            )
    );

    private final JavaPlugin plugin;
    private final ExecutorService executor;
    private volatile Connection connection;

    public Database(JavaPlugin plugin) {
        this.plugin = plugin;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "VeyrionWardrobe-DB");
            t.setDaemon(true);
            return t;
        });
    }

    /** Membuka database dan menjalankan migrasi di thread DB. Operasi lain otomatis antre di belakangnya. */
    public CompletableFuture<Void> openAsync(String fileName) {
        return CompletableFuture.runAsync(() -> {
            try {
                File dir = plugin.getDataFolder();
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new SQLException("Tidak bisa membuat folder plugin");
                }
                try {
                    Class.forName("org.sqlite.JDBC");
                } catch (ClassNotFoundException e) {
                    throw new SQLException("Driver SQLite (org.sqlite.JDBC) tidak ditemukan di server", e);
                }
                File file = new File(dir, fileName);
                Connection c = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
                try (Statement s = c.createStatement()) {
                    s.execute("PRAGMA foreign_keys = ON");
                    s.execute("PRAGMA journal_mode = WAL");
                    s.execute("PRAGMA busy_timeout = 5000");
                }
                migrate(c);
                connection = c;
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        }, executor);
    }

    private void migrate(Connection c) throws SQLException {
        try (Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS schema_version (version INTEGER NOT NULL)");
        }
        int current = 0;
        try (Statement s = c.createStatement();
             var rs = s.executeQuery("SELECT MAX(version) FROM schema_version")) {
            if (rs.next()) {
                current = rs.getInt(1);
            }
        }
        boolean oldAuto = c.getAutoCommit();
        for (int v = current; v < MIGRATIONS.size(); v++) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                for (String sql : MIGRATIONS.get(v)) {
                    s.execute(sql);
                }
                s.execute("DELETE FROM schema_version");
                s.execute("INSERT INTO schema_version(version) VALUES (" + (v + 1) + ")");
                c.commit();
                plugin.getLogger().info("Migrasi database ke versi " + (v + 1));
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(oldAuto);
            }
        }
    }

    public <T> CompletableFuture<T> supply(SqlFunction<Connection, T> fn) {
        return CompletableFuture.supplyAsync(() -> {
            Connection c = connection;
            if (c == null) {
                throw new CompletionException(new SQLException("Database belum siap"));
            }
            try {
                return fn.apply(c);
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        }, executor);
    }

    public CompletableFuture<Void> run(SqlFunction<Connection, Void> fn) {
        return supply(fn);
    }

    public void close() {
        try {
            executor.submit(() -> {
                Connection c = connection;
                connection = null;
                if (c != null) {
                    try {
                        c.close();
                    } catch (SQLException ignored) {
                        // sudah ditutup
                    }
                }
            });
            executor.shutdown();
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }
}
