package com.veyrion.wardrobe.database;

import com.veyrion.wardrobe.outfit.Outfit;
import com.veyrion.wardrobe.skin.SkinModel;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class OutfitRepository {

    private final Database db;

    public OutfitRepository(Database db) {
        this.db = db;
    }

    public CompletableFuture<List<Outfit>> list(UUID owner) {
        return db.supply(c -> {
            List<Outfit> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, name, skin_url, model, created_at FROM outfits WHERE owner_uuid=? ORDER BY id")) {
                ps.setString(1, owner.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new Outfit(rs.getInt("id"), owner, rs.getString("name"), rs.getString("skin_url"),
                                SkinModel.parseOrDefault(rs.getString("model")), rs.getLong("created_at")));
                    }
                }
            }
            return out;
        });
    }

    /** @throws SQLException jika nama sudah dipakai (UNIQUE). */
    public CompletableFuture<Outfit> insert(UUID owner, String name, String url, SkinModel model) {
        return db.supply(c -> {
            long now = System.currentTimeMillis();
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO outfits(owner_uuid, name, skin_url, model, created_at) VALUES (?,?,?,?,?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, owner.toString());
                ps.setString(2, name);
                ps.setString(3, url);
                ps.setString(4, model.id());
                ps.setLong(5, now);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Tidak ada ID outfit");
                    }
                    return new Outfit(keys.getInt(1), owner, name, url, model, now);
                }
            }
        });
    }

    public CompletableFuture<Void> delete(int id, UUID owner) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM outfits WHERE id=? AND owner_uuid=?")) {
                ps.setInt(1, id);
                ps.setString(2, owner.toString());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Void> rename(int id, UUID owner, String newName) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE outfits SET name=? WHERE id=? AND owner_uuid=?")) {
                ps.setString(1, newName);
                ps.setInt(2, id);
                ps.setString(3, owner.toString());
                ps.executeUpdate();
            }
            return null;
        });
    }
}
