package com.veyrion.wardrobe.session;

import com.veyrion.wardrobe.mirror.Mirror;
import com.veyrion.wardrobe.skin.SkinModel;
import com.veyrion.wardrobe.skin.SkinTexture;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * State satu sesi wardrobe. Hanya dibaca/ditulis dari main thread. Sengaja berupa "state bag"
 * sederhana; logika ada di {@link WardrobeController} dan {@link SessionManager}.
 */
public final class WardrobeSession {

    public enum Page { MAIN, SKIN, OUTFITS, OUTFIT_ACTIONS }

    public enum Input { NONE, URL, SAVE_NAME, RENAME }

    public enum StatusKind {
        IDLE, LOADING, SUCCESS, ERROR;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public final UUID playerId;
    public final Mirror mirror;
    public final UUID furnitureEntityId;
    public final Location original;
    public final Location stand;
    public final Vector front;
    public final boolean wasInvulnerable;

    public Page page = Page.MAIN;
    public int cursor;
    public int selectedOutfit = -1;
    public int outfitPage;

    public Input input = Input.NONE;
    public long inputUntil;

    public String pendingUrl;
    public SkinModel pendingModel = SkinModel.CLASSIC;
    public SkinTexture pendingTexture;
    public String pendingLabel = "-";

    public boolean processing;
    public boolean applyAfter;
    public int token;

    public StatusKind status = StatusKind.IDLE;
    public String statusText = "";
    public long statusUntil = Long.MAX_VALUE;

    public long deleteConfirmUntil;
    public long lastSelectMillis;
    public boolean dirty = true;

    public Reflection display;
    public BukkitTask task;

    public WardrobeSession(UUID playerId, Mirror mirror, UUID furnitureEntityId, Location original,
                           Location stand, Vector front, boolean wasInvulnerable) {
        this.playerId = playerId;
        this.mirror = mirror;
        this.furnitureEntityId = furnitureEntityId;
        this.original = original;
        this.stand = stand;
        this.front = front;
        this.wasInvulnerable = wasInvulnerable;
    }
}
