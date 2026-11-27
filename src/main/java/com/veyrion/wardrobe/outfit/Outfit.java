package com.veyrion.wardrobe.outfit;

import com.veyrion.wardrobe.skin.SkinModel;
import java.util.UUID;

/** Satu outfit tersimpan milik satu pemain. */
public record Outfit(int id, UUID owner, String name, String skinUrl, SkinModel model, long createdAt) {

    public Outfit withName(String newName) {
        return new Outfit(id, owner, newName, skinUrl, model, createdAt);
    }
}
