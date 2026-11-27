package com.veyrion.wardrobe.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/** Helper untuk kembali ke main thread dari thread async. */
public final class Scheduling {

    private Scheduling() {
    }

    public static void main(Plugin plugin, Runnable task) {
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }
}
