package com.veyrion.wardrobe.mirror;

import com.veyrion.wardrobe.database.MirrorRepository;
import com.veyrion.wardrobe.util.Scheduling;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Registri mirror di memori (diakses dari main thread), disinkronkan ke SQLite secara async. */
public final class MirrorManager {

    public enum Access { ADMIN, OWNER, TRUSTED, NONE }

    private final JavaPlugin plugin;
    private final MirrorRepository repo;
    private final Map<Integer, Mirror> byId = new ConcurrentHashMap<>();
    private final Map<String, Mirror> byLocation = new ConcurrentHashMap<>();
    private final Map<UUID, Mirror> byEntity = new ConcurrentHashMap<>();
    private volatile boolean ready;

    public MirrorManager(JavaPlugin plugin, MirrorRepository repo) {
        this.plugin = plugin;
        this.repo = repo;
    }

    public boolean ready() {
        return ready;
    }

    public void loadAsync() {
        repo.loadAll().whenComplete((list, err) -> Scheduling.main(plugin, () -> {
            if (err != null) {
                plugin.getLogger().log(Level.SEVERE, "Gagal memuat mirror dari database", err);
                return;
            }
            byId.clear();
            byLocation.clear();
            byEntity.clear();
            for (Mirror m : list) {
                index(m);
            }
            ready = true;
            plugin.getLogger().info("Memuat " + list.size() + " mirror.");
        }));
    }

    private void index(Mirror m) {
        byId.put(m.id(), m);
        byLocation.put(m.key(), m);
        if (m.entityId() != null) {
            byEntity.put(m.entityId(), m);
        }
    }

    private void unindex(Mirror m) {
        byId.remove(m.id());
        byLocation.remove(m.key());
        if (m.entityId() != null) {
            byEntity.remove(m.entityId());
        }
    }

    public Mirror byId(int id) {
        return byId.get(id);
    }

    /** Mencari mirror dari entity furniture: UUID dulu, lalu koordinat blok. */
    public Mirror find(Entity furnitureEntity) {
        Mirror m = byEntity.get(furnitureEntity.getUniqueId());
        if (m != null) {
            return m;
        }
        Location l = furnitureEntity.getLocation();
        m = byLocation.get(Mirror.key(l.getWorld().getUID(), l.getBlockX(), l.getBlockY(), l.getBlockZ()));
        if (m != null && !furnitureEntity.getUniqueId().equals(m.entityId())) {
            // Entity berganti (mis. ItemsAdder respawn furniture). Perbarui referensi.
            if (m.entityId() != null) {
                byEntity.remove(m.entityId());
            }
            m.entityId(furnitureEntity.getUniqueId());
            byEntity.put(furnitureEntity.getUniqueId(), m);
            repo.updateEntity(m.id(), m.entityId()).exceptionally(t -> {
                plugin.getLogger().log(Level.WARNING, "Gagal memperbarui entity mirror", t);
                return null;
            });
        }
        return m;
    }

    public CompletableFuture<Mirror> register(UUID owner, Entity furnitureEntity) {
        Location l = furnitureEntity.getLocation();
        UUID worldId = l.getWorld().getUID();
        String worldName = l.getWorld().getName();
        UUID entityId = furnitureEntity.getUniqueId();
        CompletableFuture<Mirror> result = new CompletableFuture<>();
        repo.insert(owner, worldId, worldName, l.getBlockX(), l.getBlockY(), l.getBlockZ(), entityId)
                .whenComplete((m, err) -> Scheduling.main(plugin, () -> {
                    if (err != null) {
                        plugin.getLogger().log(Level.SEVERE, "Gagal menyimpan mirror", err);
                        result.completeExceptionally(err);
                        return;
                    }
                    Mirror existing = byId.get(m.id());
                    if (existing != null) {
                        result.complete(existing);
                        return;
                    }
                    // Pastikan data trusted ikut dimuat jika baris sudah ada di DB (jarang terjadi).
                    index(m);
                    result.complete(m);
                }));
        return result;
    }

    public void unregister(Mirror m) {
        unindex(m);
        repo.delete(m.id()).exceptionally(t -> {
            plugin.getLogger().log(Level.SEVERE, "Gagal menghapus mirror #" + m.id(), t);
            return null;
        });
    }

    public boolean addTrusted(Mirror m, UUID id, String name) {
        if (m.trusted().putIfAbsent(id, name) != null) {
            return false;
        }
        repo.addTrusted(m.id(), id, name).exceptionally(t -> {
            plugin.getLogger().log(Level.SEVERE, "Gagal menyimpan trusted player", t);
            return null;
        });
        return true;
    }

    public boolean removeTrusted(Mirror m, UUID id) {
        if (m.trusted().remove(id) == null) {
            return false;
        }
        repo.removeTrusted(m.id(), id).exceptionally(t -> {
            plugin.getLogger().log(Level.SEVERE, "Gagal menghapus trusted player", t);
            return null;
        });
        return true;
    }

    /** Level akses diperiksa di backend untuk setiap aksi. */
    public Access access(Player p, Mirror m) {
        if (p.hasPermission("veyrionwardrobe.admin")) {
            return Access.ADMIN;
        }
        if (m.owner().equals(p.getUniqueId())) {
            return Access.OWNER;
        }
        if (m.trusted().containsKey(p.getUniqueId())) {
            return Access.TRUSTED;
        }
        return Access.NONE;
    }

    public Mirror nearest(Location from, double range) {
        Mirror best = null;
        double bestSq = range * range;
        for (Mirror m : byId.values()) {
            Location l = m.location();
            if (l == null || !l.getWorld().equals(from.getWorld())) {
                continue;
            }
            double d = l.distanceSquared(from);
            if (d <= bestSq) {
                bestSq = d;
                best = m;
            }
        }
        return best;
    }

    public List<Mirror> all() {
        List<Mirror> l = new ArrayList<>(byId.values());
        l.sort(Comparator.comparingInt(Mirror::id));
        return l;
    }

    public int count() {
        return byId.size();
    }
}
