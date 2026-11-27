package com.veyrion.wardrobe.hud;

import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.util.Reflect;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Adapter BetterHud lewat reflection.
 *
 * STATUS VERIFIKASI (jujur): nama kelas/method di bawah berasal dari dokumentasi pihak ketiga
 * (mintlify.com/toxicity188/BetterHud) yang dibaca saat pengembangan, BUKAN dari kode sumber atau jar
 * yang dijalankan:
 *   kr.toxicity.hud.api.BetterHudAPI.inst()             -> API
 *   API.getHudPlayer(UUID)                              -> HudPlayer (nullable)
 *   API.getPopupManager().getPopup(String)              -> Popup (nullable)
 *   Popup.show(UpdateEvent, HudPlayer) / Popup.hide(HudPlayer)
 *   kr.toxicity.hud.api.update.UpdateEvent.EMPTY
 *   HudPlayer.getVariableMap() -> Map<String,String>, HudPlayer.update()
 * Karena memakai reflection, jika ada yang tidak cocok dengan BetterHud di server Anda, plugin TIDAK
 * crash: HUD dimatikan dan wardrobe tetap berjalan lewat action bar. Jalankan /wardrobe hudcheck untuk
 * melihat bagian mana yang gagal.
 */
public final class BetterHudAdapter implements HudAdapter {

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private volatile boolean failedOnce;
    private Object api;
    private Class<?> updateEventClass;

    public BetterHudAdapter(JavaPlugin plugin, PluginSettings settings) {
        this.plugin = plugin;
        this.settings = settings;
        try {
            Class<?> apiClass = Class.forName("kr.toxicity.hud.api.BetterHudAPI");
            this.api = Reflect.callStatic(apiClass, "inst");
            this.updateEventClass = Class.forName("kr.toxicity.hud.api.update.UpdateEvent");
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING,
                    "API BetterHud tidak cocok dengan yang diharapkan; HUD dinonaktifkan (action bar tetap jalan). "
                            + "Jalankan /wardrobe hudcheck. Penyebab: " + e);
            this.api = null;
        }
    }

    @Override
    public boolean isAvailable() {
        return api != null && !failedOnce;
    }

    private Object hudPlayer(UUID id) throws ReflectiveOperationException {
        return Reflect.call(api, "getHudPlayer", id);
    }

    private Object popup() throws ReflectiveOperationException {
        Object manager = Reflect.call(api, "getPopupManager");
        return Reflect.call(manager, "getPopup", settings.hudPopup());
    }

    @Override
    public void show(Player player) {
        if (!isAvailable()) {
            return;
        }
        try {
            Object hp = hudPlayer(player.getUniqueId());
            Object popup = popup();
            if (hp == null || popup == null) {
                throw new IllegalStateException(
                        hp == null ? "HudPlayer null" : "Popup '" + settings.hudPopup() + "' tidak ada di BetterHud");
            }
            Object empty = updateEventClass.getField("EMPTY").get(null);
            Reflect.call(popup, "show", empty, hp);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail("show", e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void update(Player player, HudState s) {
        if (!isAvailable()) {
            return;
        }
        try {
            Object hp = hudPlayer(player.getUniqueId());
            if (hp == null) {
                return;
            }
            Map<String, String> vars = (Map<String, String>) Reflect.call(hp, "getVariableMap");
            String p = settings.hudVariablePrefix();
            vars.put(p + "title", s.title());
            vars.put(p + "page", s.page());
            vars.put(p + "cursor", String.valueOf(s.cursor() + 1));
            vars.put(p + "count", String.valueOf(s.entries().size()));
            vars.put(p + "selected", s.selected());
            for (int i = 0; i < 12; i++) {
                vars.put(p + "entry_" + (i + 1), i < s.entries().size() ? s.entries().get(i) : "");
            }
            vars.put(p + "status_kind", s.statusKind());
            vars.put(p + "status_text", s.statusText());
            vars.put(p + "model", s.model());
            vars.put(p + "skin", s.skin());
            vars.put(p + "outfits", String.valueOf(s.outfitCount()));
            vars.put(p + "outfit_max", String.valueOf(s.outfitMax()));
            vars.put(p + "prompt", s.prompt() == null ? "" : s.prompt());
            vars.put(p + "character", s.characterName());
            vars.put(p + "url", s.urlShort());
            vars.put(p + "outfit_page", String.valueOf(s.outfitPage() + 1));
            vars.put(p + "outfit_pages", String.valueOf(s.outfitPages()));
            Reflect.call(hp, "update");
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail("update", e);
        }
    }

    @Override
    public void hide(Player player) {
        if (api == null) {
            return;
        }
        try {
            Object hp = hudPlayer(player.getUniqueId());
            Object popup = popup();
            if (hp != null && popup != null) {
                Reflect.call(popup, "hide", hp);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail("hide", e);
        }
    }

    private void fail(String where, Throwable e) {
        if (!failedOnce) {
            failedOnce = true;
            plugin.getLogger().log(Level.WARNING, "BetterHud gagal pada '" + where
                    + "'; HUD dinonaktifkan sampai /wardrobe reload. Wardrobe tetap bisa dipakai lewat action bar.", e);
        }
    }

    /** Dipanggil saat reload agar HUD dicoba lagi. */
    public void resetFailure() {
        failedOnce = false;
    }

    @Override
    public List<String> probe() {
        List<String> out = new ArrayList<>();
        out.add("BetterHudAPI.inst(): " + (api != null ? "OK" : "GAGAL (kelas/method tidak ditemukan)"));
        out.add("UpdateEvent kelas: " + (updateEventClass != null ? "OK" : "GAGAL"));
        out.add("Status gagal sebelumnya: " + failedOnce);
        if (api == null) {
            return out;
        }
        try {
            Object manager = Reflect.call(api, "getPopupManager");
            out.add("getPopupManager(): OK (" + manager.getClass().getName() + ")");
            Object popup = Reflect.call(manager, "getPopup", settings.hudPopup());
            out.add("getPopup('" + settings.hudPopup() + "'): "
                    + (popup != null ? "OK" : "TIDAK ADA - popup belum dibuat di plugins/BetterHud/popups"));
        } catch (ReflectiveOperationException | RuntimeException e) {
            out.add("getPopupManager/getPopup: GAGAL (" + e + ")");
        }
        return out;
    }
}
