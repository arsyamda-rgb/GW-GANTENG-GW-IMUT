package com.veyrion.wardrobe.skin;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.veyrion.wardrobe.database.PlayerSkinRepository;
import com.veyrion.wardrobe.util.Scheduling;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Menerapkan tekstur bertanda tangan ke pemain (Paper: Player#setPlayerProfile) dan menyimpannya. */
public final class SkinApplier {

    private final JavaPlugin plugin;
    private final PlayerSkinRepository repo;

    public SkinApplier(JavaPlugin plugin, PlayerSkinRepository repo) {
        this.plugin = plugin;
        this.repo = repo;
    }

    /** Main thread. */
    public void apply(Player player, SkinTexture texture) {
        PlayerProfile profile = player.getPlayerProfile();
        profile.setProperty(new ProfileProperty("textures", texture.value(), texture.signature()));
        player.setPlayerProfile(profile);
    }

    public void persist(UUID uuid, String url, SkinModel model, SkinTexture texture) {
        repo.upsert(new PlayerSkinRepository.Applied(uuid, url, model, texture)).exceptionally(t -> {
            plugin.getLogger().log(Level.SEVERE, "Gagal menyimpan skin pemain " + uuid, t);
            return null;
        });
    }

    /** Dipanggil saat join agar skin terakhir yang diterapkan tetap terpasang setelah relog/restart. */
    public void restore(Player player) {
        UUID id = player.getUniqueId();
        repo.get(id).whenComplete((applied, err) -> Scheduling.main(plugin, () -> {
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "Gagal memuat skin tersimpan " + id, err);
                return;
            }
            Player p = Bukkit.getPlayer(id);
            if (applied != null && p != null && p.isOnline()) {
                apply(p, applied.texture());
            }
        }));
    }
}
