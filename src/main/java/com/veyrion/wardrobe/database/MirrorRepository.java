package com.veyrion.wardrobe.database;

import com.veyrion.wardrobe.mirror.Mirror;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class MirrorRepository {

    private final Database db;

    public MirrorRepository(Database db) {
        this.db = db;
    }

    public CompletableFuture<List<Mirror>> loadAll() {
        return db.supply(c -> {
            Map<Integer, Mirror> byId = new HashMap<>();
            List<Mirror> list = new ArrayList<>();
            try (Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery(
                         "SELECT id, owner_uuid, world_uuid, world_name, x, y, z, entity_uuid FROM mirrors ORDER BY id")) {
                while (rs.next()) {
                    String ent = rs.getString("entity_uuid");
                    Mirror m = new Mirror(rs.getInt("id"), UUID.fromString(rs.getString("owner_uuid")),
                            UUID.fromString(rs.getString("world_uuid")), rs.getString("world_name"),
                            rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                            ent == null ? null : UUID.fromString(ent));
                    byId.put(m.id(), m);
                    list.add(m);
                }
            }
            try (Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT mirror_id, player_uuid, player_name FROM mirror_trusted")) {
                while (rs.next()) {
                    Mirror m = byId.get(rs.getInt("mirror_id"));
                    if (m != null) {
                        m.trusted().put(UUID.fromString(rs.getString("player_uuid")), rs.getString("player_name"));
                    }
                }
            }
            return list;
        });
    }

    /** Menyisipkan mirror. Jika lokasi sudah terdaftar, mengembalikan baris yang sudah ada. */
    public CompletableFuture<Mirror> insert(UUID owner, UUID worldId, String worldName, int x, int y, int z, UUID entity) {
        return db.supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT OR IGNORE INTO mirrors(owner_uuid, world_uuid, world_name, x, y, z, entity_uuid, created_at) "
                            + "VALUES (?,?,?,?,?,?,?,?)")) {
                ps.setString(1, owner.toString());
                ps.setString(2, worldId.toString());
                ps.setString(3, worldName);
                ps.setInt(4, x);
                ps.setInt(5, y);
                ps.setInt(6, z);
                ps.setString(7, entity == null ? null : entity.toString());
                ps.setLong(8, System.currentTimeMillis());
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, owner_uuid, entity_uuid FROM mirrors WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
                ps.setString(1, worldId.toString());
                ps.setInt(2, x);
                ps.setInt(3, y);
                ps.setInt(4, z);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new java.sql.SQLException("Insert mirror gagal");
                    }
                    String ent = rs.getString("entity_uuid");
                    return new Mirror(rs.getInt("id"), UUID.fromString(rs.getString("owner_uuid")), worldId,
                            worldName, x, y, z, ent == null ? null : UUID.fromString(ent));
                }
            }
        });
    }

    public CompletableFuture<Void> updateEntity(int id, UUID entity) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE mirrors SET entity_uuid=? WHERE id=?")) {
                ps.setString(1, entity == null ? null : entity.toString());
                ps.setInt(2, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Void> delete(int id) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM mirrors WHERE id=?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Void> addTrusted(int mirrorId, UUID player, String name) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT OR REPLACE INTO mirror_trusted(mirror_id, player_uuid, player_name) VALUES (?,?,?)")) {
                ps.setInt(1, mirrorId);
                ps.setString(2, player.toString());
                ps.setString(3, name);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Void> removeTrusted(int mirrorId, UUID player) {
        return db.run(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM mirror_trusted WHERE mirror_id=? AND player_uuid=?")) {
                ps.setInt(1, mirrorId);
                ps.setString(2, player.toString());
                ps.executeUpdate();
            }
            return null;
        });
    }
}
