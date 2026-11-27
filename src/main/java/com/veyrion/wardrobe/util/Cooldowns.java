package com.veyrion.wardrobe.util;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Cooldown sederhana per pemain. */
public final class Cooldowns {

    private final Map<UUID, Long> until = new ConcurrentHashMap<>();

    /** Sisa detik (dibulatkan ke atas); 0 jika tidak sedang cooldown. */
    public long remainingSeconds(UUID id) {
        Long t = until.get(id);
        if (t == null) {
            return 0;
        }
        long left = t - System.currentTimeMillis();
        if (left <= 0) {
            until.remove(id);
            return 0;
        }
        return (left + 999) / 1000;
    }

    public void start(UUID id, long seconds) {
        if (seconds > 0) {
            until.put(id, System.currentTimeMillis() + seconds * 1000L);
        }
    }

    public void clear(UUID id) {
        until.remove(id);
    }
}
