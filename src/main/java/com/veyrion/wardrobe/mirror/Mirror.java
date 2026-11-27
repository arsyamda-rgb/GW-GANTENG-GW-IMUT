package com.veyrion.wardrobe.mirror;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Satu Aether Mirror terdaftar. Kepemilikan tidak pernah berpindah (tidak ada setter owner). */
public final class Mirror {

    private final int id;
    private final UUID owner;
    private final UUID worldId;
    private final String worldName;
    private final int x;
    private final int y;
    private final int z;
    private volatile UUID entityId;
    private final Map<UUID, String> trusted = new ConcurrentHashMap<>();

    public Mirror(int id, UUID owner, UUID worldId, String worldName, int x, int y, int z, UUID entityId) {
        this.id = id;
        this.owner = owner;
        this.worldId = worldId;
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.entityId = entityId;
    }

    public int id() { return id; }
    public UUID owner() { return owner; }
    public UUID worldId() { return worldId; }
    public String worldName() { return worldName; }
    public int x() { return x; }
    public int y() { return y; }
    public int z() { return z; }
    public UUID entityId() { return entityId; }
    public void entityId(UUID v) { this.entityId = v; }
    public Map<UUID, String> trusted() { return trusted; }

    public static String key(UUID worldId, int x, int y, int z) {
        return worldId + ":" + x + ":" + y + ":" + z;
    }

    public String key() {
        return key(worldId, x, y, z);
    }

    /** Lokasi blok mirror, atau null jika dunia tidak dimuat. */
    public Location location() {
        World w = Bukkit.getWorld(worldId);
        return w == null ? null : new Location(w, x + 0.5, y, z + 0.5);
    }
}
