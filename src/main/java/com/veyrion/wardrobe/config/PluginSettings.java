package com.veyrion.wardrobe.config;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Pembungkus bertipe untuk config.yml. Nilai dimuat ulang oleh {@link #reload()}. */
public final class PluginSettings {

    private final JavaPlugin plugin;

    private volatile boolean debug;
    private volatile String databaseFile;

    private volatile String mirrorItemId;
    private volatile double nearestRange;
    private volatile double standDistance;
    private volatile double maxSessionDistance;
    private volatile boolean autoRegisterExisting;
    private volatile double frontYawOffset;
    private volatile boolean reflectionEnabled;
    private volatile double reflectionScale;
    private volatile double reflectionHeight;
    private volatile double reflectionForward;
    private volatile double reflectionYawOffset;
    private volatile boolean reflectionFlip;
    private volatile String reflectionType;
    private volatile double reflectionBodyScale;
    private volatile double reflectionFeetOffset;
    private volatile String reflectionScaleKey;

    private volatile int maxDownloadBytes;
    private volatile int requestTimeoutSeconds;
    private volatile int maxRedirects;
    private volatile boolean allowHttp;
    private volatile List<String> allowedHosts;
    private volatile List<String> blockedHosts;
    private volatile int maxConcurrent;
    private volatile String mineSkinKey;
    private volatile String mineSkinEndpoint;
    private volatile int mineSkinPollMillis;

    private volatile int cacheTtlHours;
    private volatile int cacheMaxMemory;
    private volatile int uploadCooldownSeconds;
    private volatile int maxOutfits;
    private volatile int maxOutfitNameLength;

    private volatile boolean hudEnabled;
    private volatile String hudPopup;
    private volatile String hudVariablePrefix;

    private volatile boolean actionBarFallback;
    private volatile int inputTimeoutSeconds;
    private volatile int statusSeconds;

    public PluginSettings(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration c = plugin.getConfig();
        debug = c.getBoolean("general.debug", false);
        databaseFile = c.getString("database.file", "veyrionwardrobe.db");

        mirrorItemId = c.getString("mirror.item-id", "aether_mirror:aether_mirror");
        nearestRange = Math.max(1.0, c.getDouble("mirror.nearest-range", 6.0));
        standDistance = Math.max(0.8, c.getDouble("mirror.stand-distance", 1.7));
        maxSessionDistance = Math.max(2.0, c.getDouble("mirror.max-session-distance", 5.0));
        autoRegisterExisting = c.getBoolean("mirror.auto-register-existing", true);
        frontYawOffset = c.getDouble("mirror.front-yaw-offset", 0.0);
        reflectionEnabled = c.getBoolean("mirror.reflection.enabled", true);
        reflectionScale = Math.max(0.1, c.getDouble("mirror.reflection.scale", 0.55));
        reflectionHeight = c.getDouble("mirror.reflection.height-offset", 1.1);
        reflectionForward = c.getDouble("mirror.reflection.forward-offset", 0.32);
        reflectionYawOffset = c.getDouble("mirror.reflection.yaw-offset", 0.0);
        reflectionFlip = c.getBoolean("mirror.reflection.flip", true);
        String type = c.getString("mirror.reflection.type", "full-body-front").toLowerCase(java.util.Locale.ROOT);
        reflectionType = List.of("full-body-front", "full-body-behind", "head").contains(type) ? type : "full-body-front";
        reflectionBodyScale = Math.max(0.1, Math.min(1.0, c.getDouble("mirror.reflection.body-scale", 0.55)));
        reflectionFeetOffset = c.getDouble("mirror.reflection.feet-offset", 0.2);
        reflectionScaleKey = c.getString("mirror.reflection.scale-attribute-key", "generic.scale");

        maxDownloadBytes = Math.max(1024, c.getInt("skin.max-download-bytes", 262144));
        requestTimeoutSeconds = Math.max(3, c.getInt("skin.request-timeout-seconds", 40));
        maxRedirects = Math.max(0, c.getInt("skin.max-redirects", 3));
        allowHttp = c.getBoolean("skin.allow-http", false);
        allowedHosts = lower(c.getStringList("skin.allowed-hosts"));
        blockedHosts = lower(c.getStringList("skin.blocked-hosts"));
        maxConcurrent = Math.max(1, c.getInt("skin.max-concurrent", 2));
        mineSkinKey = c.getString("skin.mineskin.api-key", "").trim();
        mineSkinEndpoint = stripSlash(c.getString("skin.mineskin.endpoint", "https://api.mineskin.org"));
        mineSkinPollMillis = Math.max(500, c.getInt("skin.mineskin.poll-interval-millis", 2000));

        cacheTtlHours = Math.max(1, c.getInt("cache.ttl-hours", 168));
        cacheMaxMemory = Math.max(16, c.getInt("cache.max-memory-entries", 256));
        uploadCooldownSeconds = Math.max(0, c.getInt("cooldown.skin-upload-seconds", 20));
        maxOutfits = Math.max(1, c.getInt("outfit.max-per-player", 10));
        maxOutfitNameLength = Math.max(3, c.getInt("outfit.max-name-length", 24));

        hudEnabled = c.getBoolean("betterhud.enabled", true);
        hudPopup = c.getString("betterhud.popup-name", "veyrion_wardrobe");
        hudVariablePrefix = c.getString("betterhud.variable-prefix", "wardrobe_");

        actionBarFallback = c.getBoolean("ui.actionbar-fallback", true);
        inputTimeoutSeconds = Math.max(10, c.getInt("ui.input-timeout-seconds", 60));
        statusSeconds = Math.max(1, c.getInt("ui.status-seconds", 4));
    }

    private static List<String> lower(List<String> in) {
        return in.stream().map(s -> s.toLowerCase(Locale.ROOT).trim()).filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableList());
    }

    private static String stripSlash(String s) {
        String t = s == null ? "" : s.trim();
        while (t.endsWith("/")) {
            t = t.substring(0, t.length() - 1);
        }
        return t;
    }

    public boolean debug() { return debug; }
    public String databaseFile() { return databaseFile; }
    public String mirrorItemId() { return mirrorItemId; }
    public double nearestRange() { return nearestRange; }
    public double standDistance() { return standDistance; }
    public double maxSessionDistance() { return maxSessionDistance; }
    public boolean autoRegisterExisting() { return autoRegisterExisting; }
    public double frontYawOffset() { return frontYawOffset; }
    public boolean reflectionEnabled() { return reflectionEnabled; }
    public double reflectionScale() { return reflectionScale; }
    public double reflectionHeight() { return reflectionHeight; }
    public double reflectionForward() { return reflectionForward; }
    public double reflectionYawOffset() { return reflectionYawOffset; }
    public boolean reflectionFlip() { return reflectionFlip; }
    public String reflectionType() { return reflectionType; }
    public double reflectionBodyScale() { return reflectionBodyScale; }
    public double reflectionFeetOffset() { return reflectionFeetOffset; }
    public String reflectionScaleKey() { return reflectionScaleKey; }
    public int maxDownloadBytes() { return maxDownloadBytes; }
    public int requestTimeoutSeconds() { return requestTimeoutSeconds; }
    public int maxRedirects() { return maxRedirects; }
    public boolean allowHttp() { return allowHttp; }
    public List<String> allowedHosts() { return allowedHosts; }
    public List<String> blockedHosts() { return blockedHosts; }
    public int maxConcurrent() { return maxConcurrent; }
    public String mineSkinKey() { return mineSkinKey; }
    public String mineSkinEndpoint() { return mineSkinEndpoint; }
    public int mineSkinPollMillis() { return mineSkinPollMillis; }
    public int cacheTtlHours() { return cacheTtlHours; }
    public int cacheMaxMemory() { return cacheMaxMemory; }
    public int uploadCooldownSeconds() { return uploadCooldownSeconds; }
    public int maxOutfits() { return maxOutfits; }
    public int maxOutfitNameLength() { return maxOutfitNameLength; }
    public boolean hudEnabled() { return hudEnabled; }
    public String hudPopup() { return hudPopup; }
    public String hudVariablePrefix() { return hudVariablePrefix; }
    public boolean actionBarFallback() { return actionBarFallback; }
    public int inputTimeoutSeconds() { return inputTimeoutSeconds; }
    public int statusSeconds() { return statusSeconds; }
}
