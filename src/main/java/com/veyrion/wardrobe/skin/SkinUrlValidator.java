package com.veyrion.wardrobe.skin;

import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.util.WardrobeException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Validasi URL: skema HTTPS, tanpa kredensial, host diizinkan, dan SEMUA alamat hasil DNS harus publik
 * (menolak localhost, private network, link-local, CGNAT, multicast, dan IPv6 unique-local).
 * Dipanggil ulang untuk setiap redirect.
 *
 * Batasan: DNS dapat berubah di antara validasi dan koneksi (DNS rebinding). Risiko ini diperkecil
 * karena unduhan hanya dibaca sebagai PNG berukuran kecil dan tidak pernah dikembalikan ke pemain.
 */
public final class SkinUrlValidator {

    private final PluginSettings settings;

    public SkinUrlValidator(PluginSettings settings) {
        this.settings = settings;
    }

    public URI validate(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 2048) {
            throw new WardrobeException("skin.invalid-url");
        }
        URI uri;
        try {
            uri = new URI(raw.trim());
        } catch (Exception e) {
            throw new WardrobeException("skin.invalid-url");
        }
        return validate(uri);
    }

    public URI validate(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        boolean ok = scheme.equals("https") || (scheme.equals("http") && settings.allowHttp());
        if (!ok) {
            throw new WardrobeException(scheme.equals("http") ? "skin.not-https" : "skin.invalid-url");
        }
        if (uri.getUserInfo() != null || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new WardrobeException("skin.invalid-url");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal")) {
            throw new WardrobeException("skin.private-network");
        }
        if (settings.blockedHosts().stream().anyMatch(b -> hostMatches(host, b))) {
            throw new WardrobeException("skin.host-blocked");
        }
        if (!settings.allowedHosts().isEmpty()
                && settings.allowedHosts().stream().noneMatch(a -> hostMatches(host, a))) {
            throw new WardrobeException("skin.host-blocked");
        }
        InetAddress[] addrs;
        try {
            addrs = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new WardrobeException("skin.invalid-url");
        }
        for (InetAddress a : addrs) {
            if (!isPublic(a)) {
                throw new WardrobeException("skin.private-network");
            }
        }
        return uri;
    }

    private static boolean hostMatches(String host, String rule) {
        return host.equals(rule) || host.endsWith("." + rule);
    }

    static boolean isPublic(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
                || a.isMulticastAddress()) {
            return false;
        }
        byte[] b = a.getAddress();
        if (b.length == 4) {
            int b0 = b[0] & 0xFF;
            int b1 = b[1] & 0xFF;
            if (b0 == 0) return false;                         // 0.0.0.0/8
            if (b0 == 100 && b1 >= 64 && b1 <= 127) return false; // 100.64.0.0/10 CGNAT
            if (b0 == 169 && b1 == 254) return false;          // link-local
            if (b0 == 192 && b1 == 0 && (b[2] & 0xFF) == 0) return false; // 192.0.0.0/24
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return false; // benchmark
            if (b0 >= 240) return false;                       // reserved/broadcast
            return true;
        }
        if (b.length == 16) {
            if ((b[0] & 0xFE) == 0xFC) return false;           // fc00::/7 unique local
            // IPv4-mapped (::ffff:a.b.c.d) -> periksa bagian IPv4
            boolean mapped = true;
            for (int i = 0; i < 10; i++) {
                if (b[i] != 0) { mapped = false; break; }
            }
            if (mapped && (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF) {
                try {
                    return isPublic(InetAddress.getByAddress(new byte[]{b[12], b[13], b[14], b[15]}));
                } catch (UnknownHostException e) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }
}
