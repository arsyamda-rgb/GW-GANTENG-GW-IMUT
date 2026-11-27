package com.veyrion.wardrobe.listener;

import com.veyrion.wardrobe.config.Messages;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.itemsadder.ItemsAdderBridge;
import com.veyrion.wardrobe.itemsadder.ItemsAdderBridge.FurnitureCall;
import com.veyrion.wardrobe.itemsadder.ItemsAdderBridge.Kind;
import com.veyrion.wardrobe.mirror.Mirror;
import com.veyrion.wardrobe.mirror.MirrorManager;
import com.veyrion.wardrobe.mirror.MirrorManager.Access;
import com.veyrion.wardrobe.session.SessionManager;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.plugin.java.JavaPlugin;

/** Menghubungkan event furniture ItemsAdder (Aether Mirror) ke registri mirror dan sesi wardrobe. */
public final class FurnitureHandler {

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private final Messages messages;
    private final MirrorManager mirrors;
    private final SessionManager sessions;

    public FurnitureHandler(JavaPlugin plugin, PluginSettings settings, Messages messages, MirrorManager mirrors,
                            SessionManager sessions) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.mirrors = mirrors;
        this.sessions = sessions;
    }

    public void register(ItemsAdderBridge bridge) {
        bridge.listen(Kind.PLACED, EventPriority.MONITOR, true, this::onPlaced);
        bridge.listen(Kind.INTERACT, EventPriority.HIGH, true, this::onInteract);
        bridge.listen(Kind.BREAK, EventPriority.HIGH, true, this::onBreakCheck);
        bridge.listen(Kind.BREAK, EventPriority.MONITOR, true, this::onBreakDone);
    }

    private void onPlaced(FurnitureCall c) {
        Player p = c.player();
        registerMirror(p, c.entity());
    }

    private void registerMirror(Player owner, Entity entity) {
        mirrors.register(owner.getUniqueId(), entity).whenComplete((m, err) -> {
            if (err != null) {
                messages.send(owner, "mirror.register-failed");
                return;
            }
            messages.send(owner, "mirror.registered", "id", String.valueOf(m.id()), "owner",
                    nameOf(m.owner()));
        });
    }

    private void onInteract(FurnitureCall c) {
        if (c.action() != Action.RIGHT_CLICK_AIR && c.action() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player p = c.player();
        ((Cancellable) c.event()).setCancelled(true);
        boolean admin = p.hasPermission("veyrionwardrobe.admin");
        if (!admin && !p.hasPermission("veyrionwardrobe.use")) {
            messages.send(p, "error.no-permission");
            return;
        }
        if (sessions.get(p) != null) {
            return;
        }
        if (!mirrors.ready()) {
            messages.send(p, "error.not-ready");
            return;
        }
        Mirror m = mirrors.find(c.entity());
        if (m == null) {
            if (admin && settings.autoRegisterExisting()) {
                mirrors.register(p.getUniqueId(), c.entity()).whenComplete((created, err) -> {
                    if (err != null) {
                        messages.send(p, "mirror.register-failed");
                        return;
                    }
                    messages.send(p, "mirror.registered", "id", String.valueOf(created.id()), "owner",
                            nameOf(created.owner()));
                    // whenComplete berjalan di main thread (MirrorManager.register).
                    if (c.entity().isValid() && p.isOnline()) {
                        sessions.open(p, created, c.entity());
                    }
                });
            } else {
                messages.send(p, "mirror.not-registered");
            }
            return;
        }
        if (mirrors.access(p, m) == Access.NONE) {
            messages.send(p, "mirror.no-access");
            return;
        }
        sessions.open(p, m, c.entity());
    }

    private void onBreakCheck(FurnitureCall c) {
        Mirror m = mirrors.find(c.entity());
        if (m == null) {
            return;
        }
        Player p = c.player();
        if (sessions.mirrorInUse(m)) {
            ((Cancellable) c.event()).setCancelled(true);
            messages.send(p, "mirror.break-in-use");
            return;
        }
        Access a = mirrors.access(p, m);
        if (a != Access.ADMIN && a != Access.OWNER) {
            ((Cancellable) c.event()).setCancelled(true);
            messages.send(p, "mirror.break-denied");
        }
    }

    private void onBreakDone(FurnitureCall c) {
        Mirror m = mirrors.find(c.entity());
        if (m != null) {
            mirrors.unregister(m);
        }
    }

    private String nameOf(java.util.UUID id) {
        try {
            String n = Bukkit.getOfflinePlayer(id).getName();
            return n != null ? n : id.toString();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.FINE, "Gagal mencari nama pemain", e);
            return id.toString();
        }
    }
}
