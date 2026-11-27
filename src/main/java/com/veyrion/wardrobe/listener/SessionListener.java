package com.veyrion.wardrobe.listener;

import com.veyrion.wardrobe.session.SessionManager;
import com.veyrion.wardrobe.session.WardrobeController;
import com.veyrion.wardrobe.skin.SkinApplier;
import com.veyrion.wardrobe.util.Scheduling;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Interaksi wardrobe tanpa mod client:
 * scroll mouse (ganti slot hotbar) = pindah pilihan; ayun tangan/klik kiri = pilih; tombol F = kembali.
 * (Klik kanan dengan tangan kosong di udara tidak mengirim packet ke server, jadi tidak dipakai.)
 */
public final class SessionListener implements Listener {

    private final JavaPlugin plugin;
    private final SessionManager sessions;
    private final WardrobeController controller;
    private final SkinApplier applier;

    public SessionListener(JavaPlugin plugin, SessionManager sessions, WardrobeController controller,
                           SkinApplier applier) {
        this.plugin = plugin;
        this.sessions = sessions;
        this.controller = controller;
        this.applier = applier;
    }

    private boolean in(Player p) {
        return sessions.get(p) != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        if (!in(p)) {
            return;
        }
        e.setCancelled(true);
        int d = Math.floorMod(e.getNewSlot() - e.getPreviousSlot(), 9);
        controller.scroll(p, d <= 4 ? d : d - 9);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() == PlayerAnimationType.ARM_SWING && in(e.getPlayer())) {
            controller.select(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (in(e.getPlayer())) {
            e.setCancelled(true);
            controller.back(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        if (in(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (in(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p && in(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreak(BlockBreakEvent e) {
        if (in(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent e) {
        if (in(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent e) {
        if (in(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    /** Pemain dibekukan di tempat; kepala tetap boleh digerakkan. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!in(e.getPlayer())) {
            return;
        }
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to != null && (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ())) {
            Location fixed = from.clone();
            fixed.setYaw(to.getYaw());
            fixed.setPitch(to.getPitch());
            e.setTo(fixed);
        }
    }

    /** Teleport dari sumber lain (bukan plugin ini) menutup sesi tanpa memindahkan balik pemain. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN || !in(e.getPlayer())) {
            return;
        }
        sessions.close(e.getPlayer().getUniqueId(), "session.closed", false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        sessions.close(e.getPlayer().getUniqueId(), null, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        var s = sessions.get(p);
        if (s == null || s.input == com.veyrion.wardrobe.session.WardrobeSession.Input.NONE) {
            return;
        }
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        Scheduling.main(plugin, () -> controller.chat(p, text));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // Tunda sedikit agar profil pemain sudah lengkap sebelum diganti.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                applier.restore(p);
            }
        }, 20L);
    }
}
