package com.veyrion.wardrobe.hud;

import java.util.List;
import org.bukkit.entity.Player;

public final class NoopHudAdapter implements HudAdapter {

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public void show(Player player) {
        // tidak ada HUD
    }

    @Override
    public void update(Player player, HudState state) {
        // tidak ada HUD
    }

    @Override
    public void hide(Player player) {
        // tidak ada HUD
    }

    @Override
    public List<String> probe() {
        return List.of("BetterHud dinonaktifkan di config.yml (betterhud.enabled: false). Hanya action bar yang dipakai.");
    }
}
