package com.veyrion.wardrobe.hud;

import org.bukkit.entity.Player;

/** Renderer HUD. BetterHud hanya menggambar; interaksi ditangani terpisah oleh controller. */
public interface HudAdapter {

    boolean isAvailable();

    void show(Player player);

    void update(Player player, HudState state);

    void hide(Player player);

    /** Ringkasan diagnosis, satu baris per elemen. */
    java.util.List<String> probe();
}
