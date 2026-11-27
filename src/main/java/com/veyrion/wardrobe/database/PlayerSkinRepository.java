package com.veyrion.wardrobe.database;

import com.veyrion.wardrobe.skin.SkinModel;
import com.veyrion.wardrobe.skin.SkinTexture;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Skin yang sedang diterapkan per pemain (agar tetap terpasang setelah relog/restart). */
public final class PlayerSkinRepository {

    public record Applied(UUID uuid, String url, SkinModel model, SkinTexture texture) {
    }

    private final Database db;

    public PlayerSkinRepository(Database db) {
        this.db = db;
    }

    /** Hasil null jika pemain belum pernah menerapkan skin. */
    public CompletableFuture<Applied> get(UUID uuid) {
        return db.supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT skin_url, model, texture_value, texture_signature, updated_at FROM player_skin WHERE uuid=?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return null;
                    }
                    return new Applied(uuid, rs.getString("skin_url"), SkinModel.parseOrDefault(rs.getString("model")),
                            new SkinTexture(rs.getString("texture_value"), rs.getString("texture_signature"), null,
                                    rs.getLong("updated_at")));
                }
            }
        });
    }

    public CompletableFuture<Void> upsert(Applied a) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT OR REPLACE INTO player_skin(uuid, skin_url, model, texture_value, texture_signature, updated_at) "
                            + "VALUES (?,?,?,?,?,?)")) {
                ps.setString(1, a.uuid().toString());
                ps.setString(2, a.url());
                ps.setString(3, a.model().id());
                ps.setString(4, a.texture().value());
                ps.setString(5, a.texture().signature());
                ps.setLong(6, System.currentTimeMillis());
                ps.executeUpdate();
            }
            return null;
        });
    }
}
