package com.veyrion.wardrobe.database;

import com.veyrion.wardrobe.skin.SkinTexture;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.concurrent.CompletableFuture;

public final class SkinCacheRepository {

    private final Database db;

    public SkinCacheRepository(Database db) {
        this.db = db;
    }

    /** null jika tidak ada. Pemanggil memeriksa kedaluwarsa dari {@link SkinTexture#createdAt()}. */
    public CompletableFuture<SkinTexture> get(String key) {
        return db.supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT texture_value, texture_signature, texture_url, created_at FROM skin_cache WHERE cache_key=?")) {
                ps.setString(1, key);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return null;
                    }
                    return new SkinTexture(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4));
                }
            }
        });
    }

    public CompletableFuture<Void> put(String key, SkinTexture t) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT OR REPLACE INTO skin_cache(cache_key, texture_value, texture_signature, texture_url, created_at) "
                            + "VALUES (?,?,?,?,?)")) {
                ps.setString(1, key);
                ps.setString(2, t.value());
                ps.setString(3, t.signature());
                ps.setString(4, t.textureUrl());
                ps.setLong(5, t.createdAt());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Void> purgeOlderThan(long cutoffMillis) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM skin_cache WHERE created_at < ?")) {
                ps.setLong(1, cutoffMillis);
                ps.executeUpdate();
            }
            return null;
        });
    }
}
