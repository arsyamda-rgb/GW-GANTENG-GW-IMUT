package com.veyrion.wardrobe.hud;

import java.util.List;

/** Snapshot tampilan wardrobe yang dikirim ke renderer HUD. */
public record HudState(
        String title,
        String page,
        List<String> entries,
        int cursor,
        String selected,
        String statusKind,
        String statusText,
        String model,
        String skin,
        int outfitCount,
        int outfitMax,
        String prompt,
        String characterName,
        String urlShort,
        int outfitPage,
        int outfitPages) {
}
