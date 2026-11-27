package com.veyrion.wardrobe.session;

import com.veyrion.wardrobe.config.Messages;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.hud.HudAdapter;
import com.veyrion.wardrobe.hud.HudState;
import com.veyrion.wardrobe.outfit.Outfit;
import com.veyrion.wardrobe.outfit.OutfitManager;
import com.veyrion.wardrobe.session.WardrobeSession.Input;
import com.veyrion.wardrobe.session.WardrobeSession.Page;
import com.veyrion.wardrobe.session.WardrobeSession.StatusKind;
import com.veyrion.wardrobe.skin.SkinApplier;
import com.veyrion.wardrobe.skin.SkinModel;
import com.veyrion.wardrobe.skin.SkinService;
import com.veyrion.wardrobe.skin.SkinTexture;
import com.veyrion.wardrobe.util.Cooldowns;
import com.veyrion.wardrobe.util.Scheduling;
import com.veyrion.wardrobe.util.WardrobeException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Logika menu wardrobe. Input pemain hanya 3 jenis (karena BetterHud tidak menyediakan klik):
 * scroll mouse = pindah pilihan, klik kiri (ayun tangan) = pilih, tombol F = kembali. Chat dipakai untuk
 * teks (URL/nama), dan semua aksi juga tersedia sebagai perintah /wardrobe.
 */
public final class WardrobeController {

    private static final long SELECT_DEBOUNCE_MS = 150;
    private static final int OUTFITS_PER_PAGE = 4;
    private static final long VALIDATE_COOLDOWN_SECONDS = 3;

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private final Messages messages;
    private final SessionManager sessions;
    private final HudAdapter hud;
    private final OutfitManager outfits;
    private final SkinService skins;
    private final SkinApplier applier;
    private final Cooldowns cooldowns = new Cooldowns();
    private final Cooldowns validateCooldowns = new Cooldowns();

    public WardrobeController(JavaPlugin plugin, PluginSettings settings, Messages messages, SessionManager sessions,
                              HudAdapter hud, OutfitManager outfits, SkinService skins, SkinApplier applier) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.sessions = sessions;
        this.hud = hud;
        this.outfits = outfits;
        this.skins = skins;
        this.applier = applier;
    }

    // ===================================================================== input

    public void scroll(Player p, int delta) {
        WardrobeSession s = sessions.get(p);
        if (s == null || delta == 0) {
            return;
        }
        int n = entries(p, s).size();
        s.cursor = Math.floorMod(s.cursor + delta, n);
        s.deleteConfirmUntil = 0;
        s.dirty = true;
    }

    public void select(Player p) {
        WardrobeSession s = sessions.get(p);
        if (s == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - s.lastSelectMillis < SELECT_DEBOUNCE_MS) {
            return;
        }
        s.lastSelectMillis = now;
        if (s.input != Input.NONE) {
            return; // sedang menunggu input chat; gunakan F untuk membatalkan
        }
        switch (s.page) {
            case MAIN -> selectMain(p, s);
            case SKIN -> selectSkin(p, s);
            case OUTFITS -> selectOutfits(p, s);
            case OUTFIT_ACTIONS -> selectOutfitAction(p, s);
        }
        s.dirty = true;
    }

    public void back(Player p) {
        WardrobeSession s = sessions.get(p);
        if (s == null) {
            return;
        }
        if (s.input != Input.NONE) {
            s.input = Input.NONE;
            messages.send(p, "session.input-cancelled");
        } else if (s.page == Page.OUTFIT_ACTIONS) {
            returnToOutfitList(s);
        } else if (s.page == Page.OUTFITS) {
            s.page = Page.MAIN;
            s.cursor = 1;
        } else if (s.page == Page.SKIN) {
            s.page = Page.MAIN;
            s.cursor = 0;
        } else {
            messages.send(p, "session.hint-back");
        }
        s.dirty = true;
    }

    /** Teks chat saat sesi menunggu input. */
    public void chat(Player p, String text) {
        WardrobeSession s = sessions.get(p);
        if (s == null || s.input == Input.NONE) {
            return;
        }
        String t = text.trim();
        Input mode = s.input;
        s.input = Input.NONE;
        s.dirty = true;
        if (t.equalsIgnoreCase("batal") || t.equalsIgnoreCase("cancel")) {
            messages.send(p, "session.input-cancelled");
            return;
        }
        switch (mode) {
            case URL -> submitUrl(p, t);
            case SAVE_NAME -> saveOutfit(p, t);
            case RENAME -> {
                List<Outfit> list = outfits.cached(p.getUniqueId());
                if (s.selectedOutfit >= 0 && s.selectedOutfit < list.size()) {
                    renameOutfit(p, list.get(s.selectedOutfit), t);
                }
            }
            default -> { }
        }
    }

    // ================================================================== menu entries

    private List<String> entries(Player p, WardrobeSession s) {
        List<String> e = new ArrayList<>();
        switch (s.page) {
            case MAIN -> {
                e.add(messages.plain("ui.entry-skin"));
                e.add(messages.plain("ui.entry-outfits"));
                e.add(messages.plain("ui.entry-preview"));
                e.add(messages.plain("ui.entry-apply"));
                e.add(messages.plain("ui.entry-save"));
                e.add(messages.plain("ui.entry-close"));
            }
            case SKIN -> {
                e.add(messages.plain("ui.entry-input-url") + ": " + (s.pendingUrl == null ? "https://i.imgur.com/xxxxx.png"
                        : shortUrl(s.pendingUrl)));
                e.add((s.pendingModel == SkinModel.CLASSIC ? "[x] " : "[ ] ") + messages.plain("ui.entry-classic"));
                e.add((s.pendingModel == SkinModel.SLIM ? "[x] " : "[ ] ") + messages.plain("ui.entry-slim"));
                e.add(messages.plain("ui.entry-validate"));
                e.add(messages.plain("ui.entry-upload"));
                e.add(messages.plain("ui.entry-cancel"));
            }
            case OUTFITS -> {
                List<Outfit> list = outfits.cached(p.getUniqueId());
                int start = s.outfitPage * OUTFITS_PER_PAGE;
                for (int i = start; i < Math.min(list.size(), start + OUTFITS_PER_PAGE); i++) {
                    Outfit o = list.get(i);
                    e.add((i + 1) + ". " + o.name() + " (" + o.model().label() + ")");
                }
                for (String nav : outfitNav(s, list.size())) {
                    e.add(messages.plain("ui.entry-" + nav));
                }
            }
            case OUTFIT_ACTIONS -> {
                e.add(messages.plain("ui.entry-preview-outfit"));
                e.add(messages.plain("ui.entry-use"));
                e.add(messages.plain("ui.entry-rename"));
                e.add(messages.plain("ui.entry-delete"));
                e.add(messages.plain("ui.entry-back"));
            }
        }
        return e;
    }

    /** Tombol navigasi di bawah daftar outfit: prev (jika bukan halaman 1), next (jika masih ada), back. */
    private List<String> outfitNav(WardrobeSession s, int total) {
        List<String> nav = new ArrayList<>();
        if (s.outfitPage > 0) {
            nav.add("prev");
        }
        if ((s.outfitPage + 1) * OUTFITS_PER_PAGE < total) {
            nav.add("next");
        }
        nav.add("back");
        return nav;
    }

    private static int pageCount(int total) {
        return Math.max(1, (total + OUTFITS_PER_PAGE - 1) / OUTFITS_PER_PAGE);
    }

    private void returnToOutfitList(WardrobeSession s) {
        s.page = Page.OUTFITS;
        if (s.selectedOutfit >= 0) {
            s.outfitPage = s.selectedOutfit / OUTFITS_PER_PAGE;
            s.cursor = s.selectedOutfit % OUTFITS_PER_PAGE;
        } else {
            s.cursor = 0;
        }
    }

    /** host + akhir path, agar URL panjang tidak berantakan. */
    static String shortUrl(String url) {
        String u = url.replaceFirst("^https?://", "");
        int slash = u.indexOf('/');
        if (slash < 0 || u.length() <= 28) {
            return u.length() > 28 ? u.substring(0, 27) + "..." : u;
        }
        String host = u.substring(0, slash);
        String tail = u.substring(u.lastIndexOf('/') + 1);
        if (tail.length() > 14) {
            tail = tail.substring(tail.length() - 14);
        }
        String out = host + "/.../" + tail;
        return out.length() > 34 ? out.substring(0, 33) + "..." : out;
    }

    private void selectMain(Player p, WardrobeSession s) {
        switch (s.cursor) {
            case 0 -> {
                s.page = Page.SKIN;
                s.cursor = 0;
            }
            case 1 -> {
                s.page = Page.OUTFITS;
                s.outfitPage = 0;
                s.cursor = 0;
            }
            case 2 -> preview(p);
            case 3 -> apply(p);
            case 4 -> beginSave(p, s);
            case 5 -> sessions.close(p.getUniqueId(), "session.closed", true);
            default -> { }
        }
    }

    private void selectSkin(Player p, WardrobeSession s) {
        switch (s.cursor) {
            case 0 -> beginInput(p, s, Input.URL, "session.input-url");
            case 1 -> setModel(p, SkinModel.CLASSIC);
            case 2 -> setModel(p, SkinModel.SLIM);
            case 3 -> validateUrl(p);
            case 4 -> preview(p);
            case 5 -> {
                s.input = Input.NONE;
                s.page = Page.MAIN;
                s.cursor = 0;
            }
            default -> { }
        }
    }

    private void selectOutfits(Player p, WardrobeSession s) {
        List<Outfit> list = outfits.cached(p.getUniqueId());
        int start = s.outfitPage * OUTFITS_PER_PAGE;
        int onPage = Math.max(0, Math.min(OUTFITS_PER_PAGE, list.size() - start));
        if (s.cursor < onPage) {
            s.selectedOutfit = start + s.cursor;
            s.page = Page.OUTFIT_ACTIONS;
            s.cursor = 0;
            return;
        }
        List<String> nav = outfitNav(s, list.size());
        String pick = nav.get(Math.min(nav.size() - 1, s.cursor - onPage));
        switch (pick) {
            case "prev" -> {
                s.outfitPage--;
                s.cursor = 0;
            }
            case "next" -> {
                s.outfitPage++;
                s.cursor = 0;
            }
            default -> {
                s.page = Page.MAIN;
                s.cursor = 1;
            }
        }
    }

    private void selectOutfitAction(Player p, WardrobeSession s) {
        List<Outfit> list = outfits.cached(p.getUniqueId());
        if (s.selectedOutfit < 0 || s.selectedOutfit >= list.size()) {
            s.page = Page.OUTFITS;
            s.cursor = 0;
            return;
        }
        Outfit o = list.get(s.selectedOutfit);
        switch (s.cursor) {
            case 0 -> previewOutfit(p, o);
            case 1 -> useOutfit(p, o);
            case 2 -> beginInput(p, s, Input.RENAME, "session.input-name");
            case 3 -> {
                long now = System.currentTimeMillis();
                if (now < s.deleteConfirmUntil) {
                    s.deleteConfirmUntil = 0;
                    deleteOutfit(p, o);
                } else {
                    s.deleteConfirmUntil = now + 5000;
                    messages.send(p, "session.delete-confirm");
                }
            }
            default -> returnToOutfitList(s);
        }
    }

    private void beginInput(Player p, WardrobeSession s, Input mode, String promptKey) {
        s.input = mode;
        s.inputUntil = System.currentTimeMillis() + settings.inputTimeoutSeconds() * 1000L;
        messages.send(p, promptKey);
    }

    private void beginSave(Player p, WardrobeSession s) {
        if (s.pendingUrl == null) {
            fail(p, s, "skin.none-pending");
        } else if (s.pendingTexture == null) {
            fail(p, s, "skin.not-processed");
        } else {
            beginInput(p, s, Input.SAVE_NAME, "session.input-name");
        }
    }

    // ================================================================== operations
    // (dipakai menu DAN perintah /wardrobe; semua mengembalikan false bila tidak ada sesi)

    public boolean submitUrl(Player p, String url) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        s.pendingUrl = url.trim();
        s.pendingTexture = null;
        s.pendingLabel = "URL";
        s.page = Page.SKIN;
        s.cursor = 3;
        succeed(s, messages.plain("skin.url-saved"));
        return true;
    }

    /** Tombol VALIDASI: unduh + cek tekstur saja (tanpa MineSkin). */
    public boolean validateUrl(Player p) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        if (s.pendingUrl == null) {
            fail(p, s, "skin.none-pending");
            return true;
        }
        if (s.processing) {
            return true;
        }
        long left = validateCooldowns.remainingSeconds(p.getUniqueId());
        if (left > 0 && !p.hasPermission("veyrionwardrobe.bypass.cooldown")) {
            fail(p, s, "skin.cooldown", "seconds", String.valueOf(left));
            return true;
        }
        validateCooldowns.start(p.getUniqueId(), VALIDATE_COOLDOWN_SECONDS);
        s.processing = true;
        setStatus(s, StatusKind.LOADING, messages.plain("skin.validating"));
        final int token = ++s.token;
        skins.validate(s.pendingUrl, s.pendingModel).whenComplete((warn, err) -> Scheduling.main(plugin, () -> {
            WardrobeSession cur = sessions.get(p);
            if (cur != s || s.token != token) {
                return;
            }
            s.processing = false;
            if (err != null) {
                failFrom(p, s, err);
                return;
            }
            succeed(s, messages.plain(warn != null ? warn : "skin.validated"));
        }));
        return true;
    }

    public boolean setModel(Player p, SkinModel model) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        if (s.pendingModel != model) {
            s.pendingModel = model;
            s.pendingTexture = null; // tekstur ditandatangani per model
        }
        succeed(s, messages.plain(model == SkinModel.SLIM ? "skin.model-slim" : "skin.model-classic"));
        return true;
    }

    public boolean preview(Player p) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        if (s.pendingUrl == null) {
            fail(p, s, "skin.none-pending");
        } else {
            startProcessing(p, s, false);
        }
        return true;
    }

    public boolean apply(Player p) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        if (s.pendingUrl == null) {
            fail(p, s, "skin.none-pending");
        } else if (s.pendingTexture != null) {
            applyNow(p, s);
        } else {
            startProcessing(p, s, true);
        }
        return true;
    }

    public boolean saveOutfit(Player p, String name) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        if (s.pendingUrl == null) {
            fail(p, s, "skin.none-pending");
            return true;
        }
        if (s.pendingTexture == null) {
            fail(p, s, "skin.not-processed");
            return true;
        }
        final String url = s.pendingUrl;
        final SkinModel model = s.pendingModel;
        outfits.save(p.getUniqueId(), name, url, model).whenComplete((o, err) -> Scheduling.main(plugin, () -> {
            WardrobeSession cur = sessions.get(p);
            if (err != null) {
                if (cur != null) {
                    failFrom(p, cur, err);
                }
                return;
            }
            if (cur != null) {
                succeed(cur, messages.plain("outfit.saved", "name", o.name()));
                cur.pendingLabel = o.name();
            }
        }));
        return true;
    }

    public boolean useOutfit(Player p, Outfit o) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        loadOutfit(s, o);
        startProcessing(p, s, true);
        return true;
    }

    public boolean previewOutfit(Player p, Outfit o) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        loadOutfit(s, o);
        startProcessing(p, s, false);
        return true;
    }

    public boolean deleteOutfit(Player p, Outfit o) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        outfits.delete(o).whenComplete((v, err) -> Scheduling.main(plugin, () -> {
            WardrobeSession cur = sessions.get(p);
            if (cur == null) {
                return;
            }
            if (err != null) {
                failFrom(p, cur, err);
                return;
            }
            cur.selectedOutfit = -1;
            cur.page = Page.OUTFITS;
            cur.outfitPage = Math.min(cur.outfitPage, pageCount(outfits.cached(p.getUniqueId()).size()) - 1);
            cur.cursor = 0;
            succeed(cur, messages.plain("outfit.deleted", "name", o.name()));
        }));
        return true;
    }

    public boolean renameOutfit(Player p, Outfit o, String newName) {
        WardrobeSession s = require(p);
        if (s == null) {
            return false;
        }
        outfits.rename(o, newName).whenComplete((r, err) -> Scheduling.main(plugin, () -> {
            WardrobeSession cur = sessions.get(p);
            if (cur == null) {
                return;
            }
            if (err != null) {
                failFrom(p, cur, err);
                return;
            }
            succeed(cur, messages.plain("outfit.renamed", "name", r.name()));
        }));
        return true;
    }

    public boolean close(Player p) {
        if (sessions.get(p) == null) {
            messages.send(p, "error.not-in-session");
            return false;
        }
        sessions.close(p.getUniqueId(), "session.closed", true);
        return true;
    }

    private WardrobeSession require(Player p) {
        WardrobeSession s = sessions.get(p);
        if (s == null) {
            messages.send(p, "error.not-in-session");
        }
        return s;
    }

    private void loadOutfit(WardrobeSession s, Outfit o) {
        s.pendingUrl = o.skinUrl();
        s.pendingModel = o.model();
        s.pendingTexture = null;
        s.pendingLabel = o.name();
    }

    // ================================================================== processing

    private void startProcessing(Player p, WardrobeSession s, boolean applyAfter) {
        if (s.processing) {
            s.applyAfter |= applyAfter;
            return;
        }
        final String url = s.pendingUrl;
        final SkinModel model = s.pendingModel;
        boolean cached = skins.isCachedInMemory(url, model);
        if (!cached && !p.hasPermission("veyrionwardrobe.bypass.cooldown")) {
            long left = cooldowns.remainingSeconds(p.getUniqueId());
            if (left > 0) {
                fail(p, s, "skin.cooldown", "seconds", String.valueOf(left));
                return;
            }
        }
        if (!cached) {
            cooldowns.start(p.getUniqueId(), settings.uploadCooldownSeconds());
        }
        s.processing = true;
        s.applyAfter = applyAfter;
        setStatus(s, StatusKind.LOADING, messages.plain("skin.loading"));
        final int token = ++s.token;

        skins.process(url, model).whenComplete((res, err) -> Scheduling.main(plugin, () -> {
            WardrobeSession cur = sessions.get(p);
            if (cur != s || s.token != token) {
                return; // sesi ditutup atau permintaan sudah digantikan
            }
            s.processing = false;
            if (err != null) {
                s.applyAfter = false;
                failFrom(p, s, err);
                return;
            }
            s.pendingTexture = res.texture();
            if (s.display != null) {
                s.display.setSkin(res.texture());
            }
            succeed(s, res.warningKey() != null ? messages.plain(res.warningKey()) : messages.plain("skin.ready"));
            if (s.applyAfter) {
                s.applyAfter = false;
                applyNow(p, s);
            }
        }));
    }

    private void applyNow(Player p, WardrobeSession s) {
        SkinTexture t = s.pendingTexture;
        if (t == null) {
            return;
        }
        try {
            applier.apply(p, t);
            applier.persist(p.getUniqueId(), s.pendingUrl, s.pendingModel, t);
            succeed(s, messages.plain("skin.applied"));
            p.sendMessage(messages.component("prefix").append(Component.text(messages.plain("skin.applied"),
                    NamedTextColor.GREEN)));
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Gagal menerapkan skin", e);
            fail(p, s, "error.internal");
        }
    }

    // ================================================================== status & render

    private void setStatus(WardrobeSession s, StatusKind kind, String text) {
        s.status = kind;
        s.statusText = text;
        s.statusUntil = (kind == StatusKind.SUCCESS || kind == StatusKind.ERROR)
                ? System.currentTimeMillis() + settings.statusSeconds() * 1000L
                : Long.MAX_VALUE;
        s.dirty = true;
    }

    private void succeed(WardrobeSession s, String text) {
        setStatus(s, StatusKind.SUCCESS, text);
    }

    private void fail(Player p, WardrobeSession s, String key, String... kv) {
        String text = messages.plain(key, kv);
        setStatus(s, StatusKind.ERROR, text);
        p.sendMessage(messages.component("prefix").append(Component.text(text, NamedTextColor.RED)));
    }

    private void failFrom(Player p, WardrobeSession s, Throwable err) {
        WardrobeException we = WardrobeException.unwrap(err);
        if (we != null) {
            fail(p, s, we.key(), we.placeholders());
        } else {
            plugin.getLogger().log(Level.SEVERE, "Operasi wardrobe gagal", err);
            fail(p, s, "error.internal");
        }
    }

    public void render(WardrobeSession s) {
        s.dirty = false;
        Player p = org.bukkit.Bukkit.getPlayer(s.playerId);
        if (p == null) {
            return;
        }
        List<String> entries = entries(p, s);
        s.cursor = Math.max(0, Math.min(s.cursor, entries.size() - 1));
        String selected = entries.get(s.cursor);
        String statusText = s.status == StatusKind.IDLE ? messages.plain("ui.status-idle") : s.statusText;
        String model = s.pendingModel.label();
        String skin = s.pendingUrl == null ? "-" : s.pendingLabel;
        String prompt = switch (s.input) {
            case URL -> messages.plain("session.input-url");
            case SAVE_NAME, RENAME -> messages.plain("session.input-name");
            default -> null;
        };
        HudState state = new HudState(messages.plain("ui.title"), s.page.name().toLowerCase(java.util.Locale.ROOT),
                entries, s.cursor, selected, s.status.id(), statusText, model, skin,
                outfits.cached(p.getUniqueId()).size(), settings.maxOutfits(), prompt, p.getName(),
                s.pendingUrl == null ? "" : shortUrl(s.pendingUrl), s.outfitPage,
                pageCount(outfits.cached(p.getUniqueId()).size()));
        hud.update(p, state);
        if (settings.actionBarFallback()) {
            messages.actionBar(p, "ui.actionbar", "label", selected, "index", String.valueOf(s.cursor + 1),
                    "total", String.valueOf(entries.size()), "status", prompt != null ? prompt : statusText);
        }
    }
}
