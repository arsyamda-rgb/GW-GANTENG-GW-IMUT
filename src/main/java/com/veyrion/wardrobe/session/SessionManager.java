package com.veyrion.wardrobe.session;

import com.veyrion.wardrobe.config.Messages;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.hud.HudAdapter;
import com.veyrion.wardrobe.mirror.Mirror;
import com.veyrion.wardrobe.mirror.MirrorManager;
import com.veyrion.wardrobe.outfit.OutfitManager;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

/** Siklus hidup sesi wardrobe: membuka (posisi, HUD, refleksi), tick pengawasan, dan menutup + memulihkan kondisi. */
public final class SessionManager {

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private final Messages messages;
    private final MirrorManager mirrors;
    private final OutfitManager outfits;
    private final HudAdapter hud;
    private final Map<UUID, WardrobeSession> byPlayer = new ConcurrentHashMap<>();
    private final Map<Integer, UUID> mirrorUsers = new ConcurrentHashMap<>();
    private WardrobeController controller;

    public SessionManager(JavaPlugin plugin, PluginSettings settings, Messages messages, MirrorManager mirrors,
                          OutfitManager outfits, HudAdapter hud) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.mirrors = mirrors;
        this.outfits = outfits;
        this.hud = hud;
    }

    public void controller(WardrobeController controller) {
        this.controller = controller;
    }

    public WardrobeSession get(Player p) {
        return byPlayer.get(p.getUniqueId());
    }

    public WardrobeSession get(UUID id) {
        return byPlayer.get(id);
    }

    public boolean mirrorInUse(Mirror m) {
        return mirrorUsers.containsKey(m.id());
    }

    // ------------------------------------------------------------------ open

    public void open(Player p, Mirror m, Entity furniture) {
        if (byPlayer.containsKey(p.getUniqueId())) {
            return;
        }
        if (mirrorUsers.containsKey(m.id())) {
            messages.send(p, "mirror.in-use");
            return;
        }
        World world = furniture.getWorld();
        double yawRad = Math.toRadians(furniture.getLocation().getYaw() + settings.frontYawOffset());
        // Asumsi (perlu kalibrasi): sisi depan model = utara (-Z) saat yaw 0.
        Vector front = new Vector(Math.sin(yawRad), 0, -Math.cos(yawRad)).normalize();

        double cx = m.x() + 0.5;
        double cz = m.z() + 0.5;
        double dist = settings.standDistance();
        Location stand = new Location(world, cx + front.getX() * dist, m.y(), cz + front.getZ() * dist);
        Vector toMirror = front.clone().multiply(-1);
        stand.setYaw((float) Math.toDegrees(Math.atan2(-toMirror.getX(), toMirror.getZ())));
        stand.setPitch(5f);

        if (!stand.getBlock().isPassable() || !stand.clone().add(0, 1, 0).getBlock().isPassable()) {
            messages.send(p, "mirror.no-space");
            return;
        }

        WardrobeSession s = new WardrobeSession(p.getUniqueId(), m, furniture.getUniqueId(), p.getLocation().clone(),
                stand, front, p.isInvulnerable());
        byPlayer.put(p.getUniqueId(), s);
        mirrorUsers.put(m.id(), p.getUniqueId());

        p.setInvulnerable(true);
        p.teleport(stand, PlayerTeleportEvent.TeleportCause.PLUGIN);

        if (settings.reflectionEnabled()) {
            s.display = createReflection(p, front, new Location(world, cx, m.y(), cz));
        }

        hud.show(p);
        messages.send(p, "session.opened");
        outfits.load(p.getUniqueId()).whenComplete((l, err) -> {
            s.dirty = true;
            if (err != null) {
                plugin.getLogger().log(Level.WARNING, "Gagal memuat outfit " + p.getUniqueId(), err);
            }
        });

        s.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(s), 2L, 2L);
        controller.render(s);
    }

    /** Tubuh penuh via ProtocolLib; jika gagal/dinonaktifkan, jatuh ke kepala 3D. */
    private Reflection createReflection(Player p, Vector front, Location base) {
        if (!settings.reflectionType().equals("head") && Bukkit.getPluginManager().isPluginEnabled("ProtocolLib")) {
            try {
                return new PacketReflection(plugin, settings, p, front, base);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING,
                        "Refleksi tubuh penuh (ProtocolLib) gagal; memakai kepala 3D.", t);
            }
        }
        try {
            ReflectionDisplay head = new ReflectionDisplay(plugin, settings, p, front);
            head.spawn(base, ReflectionDisplay.headOf(p, null));
            return head;
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Gagal membuat refleksi", e);
            return null;
        }
    }

    // ------------------------------------------------------------------ tick

    private void tick(WardrobeSession s) {
        Player p = Bukkit.getPlayer(s.playerId);
        if (p == null || !p.isOnline()) {
            close(s.playerId, null, false);
            return;
        }
        if (!p.getWorld().equals(s.stand.getWorld()) || p.getLocation().distance(s.stand) > settings.maxSessionDistance()) {
            close(s.playerId, "session.cancelled-distance", true);
            return;
        }
        if (mirrors.byId(s.mirror.id()) != s.mirror) {
            close(s.playerId, "session.cancelled-mirror", true);
            return;
        }
        if (s.display != null) {
            s.display.update();
        }
        long now = System.currentTimeMillis();
        if (s.input != WardrobeSession.Input.NONE && now > s.inputUntil) {
            s.input = WardrobeSession.Input.NONE;
            messages.send(p, "session.input-timeout");
            s.dirty = true;
        }
        if (s.status != WardrobeSession.StatusKind.IDLE && s.status != WardrobeSession.StatusKind.LOADING
                && now > s.statusUntil) {
            s.status = WardrobeSession.StatusKind.IDLE;
            s.statusText = "";
            s.dirty = true;
        }
        if (s.dirty) {
            controller.render(s);
        }
    }

    // ----------------------------------------------------------------- close

    /**
     * @param messageKey kunci pesan untuk pemain (null = tanpa pesan)
     * @param teleportBack true = kembalikan pemain ke lokasi sebelum membuka wardrobe
     */
    public void close(UUID id, String messageKey, boolean teleportBack) {
        WardrobeSession s = byPlayer.remove(id);
        if (s == null) {
            return;
        }
        mirrorUsers.remove(s.mirror.id(), id);
        s.token++; // membatalkan hasil async yang masih berjalan
        if (s.task != null) {
            s.task.cancel();
        }
        if (s.display != null) {
            s.display.remove();
        }
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            p.setInvulnerable(s.wasInvulnerable);
            hud.hide(p);
            if (teleportBack && p.isOnline()) {
                p.teleport(s.original, PlayerTeleportEvent.TeleportCause.PLUGIN);
            }
            if (messageKey != null) {
                messages.send(p, messageKey);
            }
        }
    }

    public void closeAll() {
        for (UUID id : new ArrayList<>(byPlayer.keySet())) {
            close(id, "session.closed", true);
        }
    }
}
