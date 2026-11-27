package com.veyrion.wardrobe.command;

import com.veyrion.wardrobe.VeyrionWardrobePlugin;
import com.veyrion.wardrobe.config.Messages;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.hud.HudAdapter;
import com.veyrion.wardrobe.itemsadder.ItemsAdderBridge;
import com.veyrion.wardrobe.mirror.Mirror;
import com.veyrion.wardrobe.mirror.MirrorManager;
import com.veyrion.wardrobe.mirror.MirrorManager.Access;
import com.veyrion.wardrobe.outfit.Outfit;
import com.veyrion.wardrobe.outfit.OutfitManager;
import com.veyrion.wardrobe.session.SessionManager;
import com.veyrion.wardrobe.session.WardrobeController;
import com.veyrion.wardrobe.session.WardrobeSession;
import com.veyrion.wardrobe.skin.SkinModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /wardrobe. Setiap subperintah memeriksa izin di sini (backend); tidak ada yang hanya mengandalkan UI. */
public final class WardrobeCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "veyrionwardrobe.admin";
    private static final int PAGE_SIZE = 8;
    private static final List<String> PLAYER_SUBS = List.of("trust", "untrust", "trustlist", "url", "model", "validate", "preview",
            "apply", "save", "outfits", "use", "rename", "delete", "close");
    private static final List<String> ADMIN_SUBS = List.of("give", "remove", "reload", "list", "hudcheck");

    private final VeyrionWardrobePlugin plugin;
    private final PluginSettings settings;
    private final Messages messages;
    private final MirrorManager mirrors;
    private final SessionManager sessions;
    private final WardrobeController controller;
    private final OutfitManager outfits;
    private final ItemsAdderBridge itemsAdder;
    private final HudAdapter hud;

    public WardrobeCommand(VeyrionWardrobePlugin plugin, PluginSettings settings, Messages messages,
                           MirrorManager mirrors, SessionManager sessions, WardrobeController controller,
                           OutfitManager outfits, ItemsAdderBridge itemsAdder, HudAdapter hud) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.mirrors = mirrors;
        this.sessions = sessions;
        this.controller = controller;
        this.outfits = outfits;
        this.itemsAdder = itemsAdder;
        this.hud = hud;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        try {
            if (args.length == 0) {
                help(sender);
                return true;
            }
            String sub = args[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "give" -> give(sender, args);
                case "remove" -> remove(sender, args);
                case "reload" -> reload(sender);
                case "list" -> list(sender, args);
                case "hudcheck" -> hudcheck(sender);
                case "trust" -> trust(sender, args, true);
                case "untrust" -> trust(sender, args, false);
                case "trustlist" -> trustlist(sender, args);
                case "url", "model", "validate", "preview", "apply", "save", "outfits", "use", "rename", "delete", "close" ->
                        playerAction(sender, sub, args);
                default -> messages.send(sender, "error.unknown-subcommand");
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Error pada perintah /wardrobe", e);
            messages.send(sender, "error.internal");
        }
        return true;
    }

    // ----------------------------------------------------------------- admin

    private boolean requireAdmin(CommandSender s) {
        if (!s.hasPermission(ADMIN)) {
            messages.send(s, "error.no-permission");
            return false;
        }
        return true;
    }

    private void help(CommandSender s) {
        messages.sendRaw(s, "help.header");
        messages.sendRaw(s, "help.player");
        if (s.hasPermission(ADMIN)) {
            messages.sendRaw(s, "help.admin");
        }
    }

    private void give(CommandSender s, String[] a) {
        if (!requireAdmin(s)) {
            return;
        }
        if (a.length < 2) {
            messages.send(s, "error.usage", "usage", "/wardrobe give <player> [jumlah]");
            return;
        }
        Player target = Bukkit.getPlayerExact(a[1]);
        if (target == null) {
            messages.send(s, "error.player-not-found", "player", a[1]);
            return;
        }
        int amount = 1;
        if (a.length >= 3) {
            try {
                amount = Integer.parseInt(a[2]);
            } catch (NumberFormatException e) {
                amount = -1;
            }
            if (amount < 1 || amount > 64) {
                messages.send(s, "give.bad-amount");
                return;
            }
        }
        ItemStack item = itemsAdder.createMirrorItem(amount);
        if (item == null) {
            messages.send(s, "give.item-missing", "item", settings.mirrorItemId());
            return;
        }
        for (ItemStack left : target.getInventory().addItem(item).values()) {
            target.getWorld().dropItemNaturally(target.getLocation(), left);
        }
        messages.send(s, "give.success", "player", target.getName());
        if (!target.equals(s)) {
            messages.send(target, "give.received");
        }
    }

    private void remove(CommandSender s, String[] a) {
        if (!requireAdmin(s)) {
            return;
        }
        Mirror m = resolveMirror(s, a.length >= 2 ? a[1] : null);
        if (m == null) {
            return;
        }
        sessions.close(sessions.get(m.owner()) != null && sessions.get(m.owner()).mirror == m ? m.owner() : userOf(m),
                "session.cancelled-mirror", true);
        Entity e = m.entityId() == null ? null : Bukkit.getEntity(m.entityId());
        boolean removed = e != null && itemsAdder.removeFurniture(e, false);
        mirrors.unregister(m);
        messages.send(s, removed ? "mirror.removed" : "mirror.removed-registry-only", "id", String.valueOf(m.id()));
    }

    private UUID userOf(Mirror m) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            WardrobeSession ws = sessions.get(p);
            if (ws != null && ws.mirror == m) {
                return p.getUniqueId();
            }
        }
        return new UUID(0, 0);
    }

    private void reload(CommandSender s) {
        if (!requireAdmin(s)) {
            return;
        }
        plugin.reloadEverything();
        s.sendMessage(messages.component("prefix").append(net.kyori.adventure.text.Component.text(
                "Konfigurasi dimuat ulang.", net.kyori.adventure.text.format.NamedTextColor.GREEN)));
    }

    private void list(CommandSender s, String[] a) {
        if (!requireAdmin(s)) {
            return;
        }
        List<Mirror> all = mirrors.all();
        if (all.isEmpty()) {
            messages.send(s, "mirror.list-empty");
            return;
        }
        int pages = (all.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = 1;
        if (a.length >= 2) {
            try {
                page = Integer.parseInt(a[1]);
            } catch (NumberFormatException e) {
                messages.send(s, "error.invalid-number", "value", a[1]);
                return;
            }
        }
        page = Math.max(1, Math.min(page, pages));
        messages.sendRaw(s, "mirror.list-header", "page", String.valueOf(page), "pages", String.valueOf(pages),
                "total", String.valueOf(all.size()));
        for (Mirror m : all.subList((page - 1) * PAGE_SIZE, Math.min(all.size(), page * PAGE_SIZE))) {
            messages.sendRaw(s, "mirror.list-entry", "id", String.valueOf(m.id()), "owner", nameOf(m.owner()),
                    "world", m.worldName(), "x", String.valueOf(m.x()), "y", String.valueOf(m.y()),
                    "z", String.valueOf(m.z()), "trusted", String.valueOf(m.trusted().size()));
        }
    }

    private void hudcheck(CommandSender s) {
        if (!requireAdmin(s)) {
            return;
        }
        for (String line : hud.probe()) {
            s.sendMessage(net.kyori.adventure.text.Component.text(line));
        }
    }

    // ----------------------------------------------------------------- trust

    private void trust(CommandSender s, String[] a, boolean add) {
        if (!(s instanceof Player p)) {
            messages.send(s, "error.player-only");
            return;
        }
        if (a.length < 2) {
            messages.send(s, "error.usage", "usage", "/wardrobe " + a[0].toLowerCase(Locale.ROOT) + " <player> [idMirror]");
            return;
        }
        Mirror m = resolveMirror(p, a.length >= 3 ? a[2] : null);
        if (m == null) {
            return;
        }
        Access acc = mirrors.access(p, m);
        if (acc != Access.ADMIN && acc != Access.OWNER) {
            messages.send(p, "trust.not-owner");
            return;
        }
        OfflinePlayer target = Bukkit.getPlayerExact(a[1]);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(a[1]);
        }
        if (target == null) {
            messages.send(p, "error.player-not-found", "player", a[1]);
            return;
        }
        String name = target.getName() != null ? target.getName() : a[1];
        if (target.getUniqueId().equals(m.owner())) {
            messages.send(p, "trust.self");
            return;
        }
        String id = String.valueOf(m.id());
        if (add) {
            messages.send(p, mirrors.addTrusted(m, target.getUniqueId(), name) ? "trust.added" : "trust.already",
                    "player", name, "id", id);
        } else {
            messages.send(p, mirrors.removeTrusted(m, target.getUniqueId()) ? "trust.removed" : "trust.not-trusted",
                    "player", name, "id", id);
        }
    }

    private void trustlist(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) {
            messages.send(s, "error.player-only");
            return;
        }
        Mirror m = resolveMirror(p, a.length >= 2 ? a[1] : null);
        if (m == null) {
            return;
        }
        Access acc = mirrors.access(p, m);
        if (acc != Access.ADMIN && acc != Access.OWNER) {
            messages.send(p, "trust.not-owner");
            return;
        }
        messages.sendRaw(p, "trust.list-header", "id", String.valueOf(m.id()), "owner", nameOf(m.owner()));
        if (m.trusted().isEmpty()) {
            messages.sendRaw(p, "trust.list-empty");
            return;
        }
        for (String n : m.trusted().values()) {
            messages.sendRaw(p, "trust.list-entry", "player", n);
        }
    }

    /** Mirror dari ID eksplisit, atau mirror terdekat dalam jangkauan. Mengirim pesan jika tidak ditemukan. */
    private Mirror resolveMirror(CommandSender s, String idArg) {
        if (idArg != null) {
            int id;
            try {
                id = Integer.parseInt(idArg.replace("#", ""));
            } catch (NumberFormatException e) {
                messages.send(s, "error.invalid-number", "value", idArg);
                return null;
            }
            Mirror m = mirrors.byId(id);
            if (m == null) {
                messages.send(s, "mirror.not-found", "id", String.valueOf(id));
            }
            return m;
        }
        if (!(s instanceof Player p)) {
            messages.send(s, "error.usage", "usage", "sertakan ID mirror");
            return null;
        }
        WardrobeSession ws = sessions.get(p);
        if (ws != null) {
            return ws.mirror;
        }
        Location at = p.getLocation();
        Mirror m = mirrors.nearest(at, settings.nearestRange());
        if (m == null) {
            messages.send(s, "mirror.none-near", "range", String.valueOf((int) settings.nearestRange()));
        }
        return m;
    }

    // --------------------------------------------------------- player actions

    private void playerAction(CommandSender s, String sub, String[] a) {
        if (!(s instanceof Player p)) {
            messages.send(s, "error.player-only");
            return;
        }
        if (!p.hasPermission("veyrionwardrobe.use") && !p.hasPermission(ADMIN)) {
            messages.send(p, "error.no-permission");
            return;
        }
        if (sessions.get(p) == null && !sub.equals("outfits")) {
            messages.send(p, "error.not-in-session");
            return;
        }
        switch (sub) {
            case "url" -> {
                if (a.length < 2) {
                    messages.send(p, "error.usage", "usage", "/wardrobe url <https://...png>");
                } else {
                    controller.submitUrl(p, a[1]);
                }
            }
            case "model" -> {
                SkinModel m = a.length >= 2 ? SkinModel.parse(a[1]) : null;
                if (m == null) {
                    messages.send(p, "error.usage", "usage", "/wardrobe model <classic|slim>");
                } else {
                    controller.setModel(p, m);
                }
            }
            case "validate" -> controller.validateUrl(p);
            case "preview" -> controller.preview(p);
            case "apply" -> controller.apply(p);
            case "close" -> controller.close(p);
            case "save" -> {
                if (a.length < 2) {
                    messages.send(p, "error.usage", "usage", "/wardrobe save <nama>");
                } else {
                    controller.saveOutfit(p, String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)));
                }
            }
            case "outfits" -> outfits.load(p.getUniqueId()).whenComplete((list, err) -> {
                if (err != null) {
                    messages.send(p, "error.internal");
                    return;
                }
                if (list.isEmpty()) {
                    messages.sendRaw(p, "outfit.list-empty");
                    return;
                }
                messages.sendRaw(p, "outfit.list-header", "count", String.valueOf(list.size()), "max",
                        String.valueOf(settings.maxOutfits()));
                int i = 1;
                for (Outfit o : list) {
                    messages.sendRaw(p, "outfit.list-entry", "index", String.valueOf(i++), "name", o.name(),
                            "model", o.model().label());
                }
            });
            case "use", "delete", "rename" -> outfitAction(p, sub, a);
            default -> messages.send(p, "error.unknown-subcommand");
        }
    }

    private void outfitAction(Player p, String sub, String[] a) {
        if (a.length < 2 || (sub.equals("rename") && a.length < 3)) {
            messages.send(p, "error.usage", "usage",
                    sub.equals("rename") ? "/wardrobe rename <nomor|nama> <nama baru>" : "/wardrobe " + sub + " <nomor|nama>");
            return;
        }
        List<Outfit> list = outfits.cached(p.getUniqueId());
        Outfit o = null;
        try {
            int idx = Integer.parseInt(a[1]);
            if (idx >= 1 && idx <= list.size()) {
                o = list.get(idx - 1);
            }
        } catch (NumberFormatException e) {
            for (Outfit x : list) {
                if (x.name().equalsIgnoreCase(a[1])) {
                    o = x;
                }
            }
        }
        if (o == null) {
            messages.send(p, "outfit.not-found");
            return;
        }
        switch (sub) {
            case "use" -> controller.useOutfit(p, o);
            case "delete" -> controller.deleteOutfit(p, o);
            default -> controller.renameOutfit(p, o,
                    String.join(" ", java.util.Arrays.copyOfRange(a, 2, a.length)));
        }
    }

    private String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n != null ? n : id.toString();
    }

    // ------------------------------------------------------------- tab complete

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            PLAYER_SUBS.stream().filter(x -> s.hasPermission("veyrionwardrobe.use") || s.hasPermission(ADMIN))
                    .forEach(out::add);
            if (s.hasPermission(ADMIN)) {
                out.addAll(ADMIN_SUBS);
            }
        } else if (a.length == 2) {
            String sub = a[0].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "give", "trust", "untrust" -> Bukkit.getOnlinePlayers().forEach(pl -> out.add(pl.getName()));
                case "model" -> {
                    out.add("classic");
                    out.add("slim");
                }
                case "use", "delete", "rename" -> {
                    if (s instanceof Player p) {
                        outfits.cached(p.getUniqueId()).forEach(o -> out.add(o.name()));
                    }
                }
                default -> { }
            }
        }
        String prefix = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }
}
