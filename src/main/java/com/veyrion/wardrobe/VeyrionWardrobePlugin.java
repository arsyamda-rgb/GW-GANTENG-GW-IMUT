package com.veyrion.wardrobe;

import com.veyrion.wardrobe.command.WardrobeCommand;
import com.veyrion.wardrobe.config.Messages;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.database.Database;
import com.veyrion.wardrobe.database.MirrorRepository;
import com.veyrion.wardrobe.database.OutfitRepository;
import com.veyrion.wardrobe.database.PlayerSkinRepository;
import com.veyrion.wardrobe.database.SkinCacheRepository;
import com.veyrion.wardrobe.hud.BetterHudAdapter;
import com.veyrion.wardrobe.hud.HudAdapter;
import com.veyrion.wardrobe.hud.NoopHudAdapter;
import com.veyrion.wardrobe.itemsadder.ItemsAdderBridge;
import com.veyrion.wardrobe.listener.FurnitureHandler;
import com.veyrion.wardrobe.listener.SessionListener;
import com.veyrion.wardrobe.mirror.MirrorManager;
import com.veyrion.wardrobe.outfit.OutfitManager;
import com.veyrion.wardrobe.session.SessionManager;
import com.veyrion.wardrobe.session.WardrobeController;
import com.veyrion.wardrobe.skin.SkinApplier;
import com.veyrion.wardrobe.skin.SkinService;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class VeyrionWardrobePlugin extends JavaPlugin {

    private PluginSettings settings;
    private Messages messages;
    private Database database;
    private SkinService skins;
    private SessionManager sessions;
    private HudAdapter hud;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new java.io.File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }
        settings = new PluginSettings(this);
        messages = new Messages(this);

        ItemsAdderBridge itemsAdder = new ItemsAdderBridge(this, settings);
        if (!itemsAdder.init()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new Database(this);
        database.openAsync(settings.databaseFile()).whenComplete((v, err) -> {
            if (err != null) {
                getLogger().log(Level.SEVERE, "Database gagal dibuka; plugin dinonaktifkan.", err);
                getServer().getScheduler().runTask(this, () -> getServer().getPluginManager().disablePlugin(this));
            }
        });

        MirrorRepository mirrorRepo = new MirrorRepository(database);
        OutfitRepository outfitRepo = new OutfitRepository(database);
        PlayerSkinRepository playerSkinRepo = new PlayerSkinRepository(database);
        SkinCacheRepository cacheRepo = new SkinCacheRepository(database);

        MirrorManager mirrors = new MirrorManager(this, mirrorRepo);
        OutfitManager outfits = new OutfitManager(this, settings, outfitRepo);
        skins = new SkinService(settings, cacheRepo, getLogger());
        SkinApplier applier = new SkinApplier(this, playerSkinRepo);

        hud = settings.hudEnabled() ? new BetterHudAdapter(this, settings) : new NoopHudAdapter();

        sessions = new SessionManager(this, settings, messages, mirrors, outfits, hud);
        WardrobeController controller = new WardrobeController(this, settings, messages, sessions, hud, outfits,
                skins, applier);
        sessions.controller(controller);

        new FurnitureHandler(this, settings, messages, mirrors, sessions).register(itemsAdder);
        getServer().getPluginManager().registerEvents(new SessionListener(this, sessions, controller, applier), this);

        WardrobeCommand command = new WardrobeCommand(this, settings, messages, mirrors, sessions, controller,
                outfits, itemsAdder, hud);
        PluginCommand pc = getCommand("wardrobe");
        if (pc != null) {
            pc.setExecutor(command);
            pc.setTabCompleter(command);
        }

        mirrors.loadAsync();
        skins.purgeExpiredAsync();
        getLogger().info("VeyrionWardrobe aktif. Item mirror: " + settings.mirrorItemId()
                + " | HUD BetterHud: " + (hud.isAvailable() ? "tersambung" : "tidak aktif (action bar)")
                + " | MineSkin API key: " + (settings.mineSkinKey().isEmpty() ? "BELUM DIISI" : "terisi"));
        if (settings.mineSkinKey().isEmpty()) {
            getLogger().warning("skin.mineskin.api-key kosong: skin dari URL tidak bisa diterapkan/dipratinjau "
                    + "(klien Minecraft hanya menerima tekstur bertanda tangan). Lihat README.");
        }
    }

    @Override
    public void onDisable() {
        if (sessions != null) {
            sessions.closeAll();
        }
        if (skins != null) {
            skins.shutdown();
        }
        if (database != null) {
            database.close();
        }
    }

    /** /wardrobe reload. Ukuran thread pool skin dan nama file database baru berlaku setelah restart. */
    public void reloadEverything() {
        reloadConfig();
        settings.reload();
        messages.reload();
        if (hud instanceof BetterHudAdapter b) {
            b.resetFailure();
        }
    }
}
