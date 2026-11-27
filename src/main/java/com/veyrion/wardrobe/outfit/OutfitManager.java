package com.veyrion.wardrobe.outfit;

import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.database.OutfitRepository;
import com.veyrion.wardrobe.skin.SkinModel;
import com.veyrion.wardrobe.util.Scheduling;
import com.veyrion.wardrobe.util.WardrobeException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Koleksi outfit per pemain. Cache hanya diubah di main thread; setiap future yang dikembalikan
 * selesai di main thread, sehingga aman dipakai langsung oleh UI.
 */
public final class OutfitManager {

    private static final Pattern NAME = Pattern.compile("^[\\p{L}\\p{N} _\\-]+$");

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private final OutfitRepository repo;
    private final Map<UUID, List<Outfit>> cache = new ConcurrentHashMap<>();

    public OutfitManager(JavaPlugin plugin, PluginSettings settings, OutfitRepository repo) {
        this.plugin = plugin;
        this.settings = settings;
        this.repo = repo;
    }

    public CompletableFuture<List<Outfit>> load(UUID owner) {
        List<Outfit> c = cache.get(owner);
        if (c != null) {
            return CompletableFuture.completedFuture(c);
        }
        CompletableFuture<List<Outfit>> out = new CompletableFuture<>();
        repo.list(owner).whenComplete((list, err) -> Scheduling.main(plugin, () -> {
            if (err != null) {
                out.completeExceptionally(err);
                return;
            }
            List<Outfit> mutable = new ArrayList<>(list);
            List<Outfit> prev = cache.putIfAbsent(owner, mutable);
            out.complete(prev != null ? prev : mutable);
        }));
        return out;
    }

    /** Daftar saat ini (kosong jika belum dimuat). Jangan dimodifikasi. */
    public List<Outfit> cached(UUID owner) {
        List<Outfit> c = cache.get(owner);
        return c == null ? List.of() : c;
    }

    public void unload(UUID owner) {
        cache.remove(owner);
    }

    public String validateName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.isEmpty() || name.length() > settings.maxOutfitNameLength() || !NAME.matcher(name).matches()) {
            throw new WardrobeException("outfit.bad-name", "max", String.valueOf(settings.maxOutfitNameLength()));
        }
        return name;
    }

    public CompletableFuture<Outfit> save(UUID owner, String rawName, String url, SkinModel model) {
        final String name;
        try {
            name = validateName(rawName);
        } catch (WardrobeException e) {
            return CompletableFuture.failedFuture(e);
        }
        return load(owner).thenCompose(list -> {
            if (list.size() >= settings.maxOutfits()) {
                throw new WardrobeException("outfit.limit", "max", String.valueOf(settings.maxOutfits()));
            }
            if (list.stream().anyMatch(o -> o.name().equalsIgnoreCase(name))) {
                throw new WardrobeException("outfit.duplicate");
            }
            CompletableFuture<Outfit> out = new CompletableFuture<>();
            repo.insert(owner, name, url, model).whenComplete((o, err) -> Scheduling.main(plugin, () -> {
                if (err != null) {
                    out.completeExceptionally(translate(err));
                    return;
                }
                cache.computeIfAbsent(owner, k -> new ArrayList<>()).add(o);
                out.complete(o);
            }));
            return out;
        });
    }

    public CompletableFuture<Void> delete(Outfit o) {
        CompletableFuture<Void> out = new CompletableFuture<>();
        repo.delete(o.id(), o.owner()).whenComplete((v, err) -> Scheduling.main(plugin, () -> {
            if (err != null) {
                out.completeExceptionally(err);
                return;
            }
            List<Outfit> l = cache.get(o.owner());
            if (l != null) {
                l.removeIf(x -> x.id() == o.id());
            }
            out.complete(null);
        }));
        return out;
    }

    public CompletableFuture<Outfit> rename(Outfit o, String rawName) {
        final String name;
        try {
            name = validateName(rawName);
        } catch (WardrobeException e) {
            return CompletableFuture.failedFuture(e);
        }
        List<Outfit> l = cached(o.owner());
        if (l.stream().anyMatch(x -> x.id() != o.id() && x.name().equalsIgnoreCase(name))) {
            return CompletableFuture.failedFuture(new WardrobeException("outfit.duplicate"));
        }
        CompletableFuture<Outfit> out = new CompletableFuture<>();
        repo.rename(o.id(), o.owner(), name).whenComplete((v, err) -> Scheduling.main(plugin, () -> {
            if (err != null) {
                out.completeExceptionally(translate(err));
                return;
            }
            Outfit renamed = o.withName(name);
            List<Outfit> cur = cache.get(o.owner());
            if (cur != null) {
                for (int i = 0; i < cur.size(); i++) {
                    if (cur.get(i).id() == o.id()) {
                        cur.set(i, renamed);
                    }
                }
            }
            out.complete(renamed);
        }));
        return out;
    }

    private static Throwable translate(Throwable err) {
        Throwable t = err;
        while (t != null) {
            if (t instanceof java.sql.SQLException sql && sql.getMessage() != null
                    && sql.getMessage().toUpperCase().contains("UNIQUE")) {
                return new WardrobeException("outfit.duplicate");
            }
            t = t.getCause();
        }
        return err;
    }
}
