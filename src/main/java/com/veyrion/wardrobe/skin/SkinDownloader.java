package com.veyrion.wardrobe.skin;

import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.util.WardrobeException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Locale;

/** Mengunduh gambar dengan timeout, batas ukuran, dan validasi ulang di setiap redirect. Blocking: panggil dari thread async. */
public final class SkinDownloader {

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    private final PluginSettings settings;
    private final SkinUrlValidator validator;
    private final HttpClient client;

    public SkinDownloader(PluginSettings settings, SkinUrlValidator validator) {
        this.settings = settings;
        this.validator = validator;
        this.client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public byte[] download(URI start) throws InterruptedException {
        URI current = validator.validate(start);
        int redirects = 0;
        Duration timeout = Duration.ofSeconds(settings.requestTimeoutSeconds());
        while (true) {
            HttpRequest req = HttpRequest.newBuilder(current)
                    .timeout(timeout)
                    .header("User-Agent", "VeyrionWardrobe/1.0")
                    .header("Accept", "image/png,image/*;q=0.8")
                    .GET()
                    .build();
            HttpResponse<InputStream> resp;
            try {
                resp = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
            } catch (HttpTimeoutException e) {
                throw new WardrobeException("skin.timeout");
            } catch (IOException e) {
                throw new WardrobeException("skin.download-failed");
            }
            try (InputStream body = resp.body()) {
                int status = resp.statusCode();
                if (status >= 300 && status < 400) {
                    String loc = resp.headers().firstValue("Location").orElse(null);
                    if (loc == null || ++redirects > settings.maxRedirects()) {
                        throw new WardrobeException(loc == null ? "skin.redirect-invalid" : "skin.too-many-redirects");
                    }
                    URI next;
                    try {
                        next = current.resolve(loc);
                    } catch (IllegalArgumentException e) {
                        throw new WardrobeException("skin.redirect-invalid");
                    }
                    current = validator.validate(next);
                    continue;
                }
                if (status != 200) {
                    throw new WardrobeException("skin.http-status", "status", String.valueOf(status));
                }
                String type = resp.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
                if (type.startsWith("text/") || type.contains("html") || type.contains("json")) {
                    throw new WardrobeException("skin.not-image");
                }
                int max = settings.maxDownloadBytes();
                long declared = resp.headers().firstValueAsLong("Content-Length").orElse(-1);
                if (declared > max) {
                    throw new WardrobeException("skin.too-large", "max", String.valueOf(max));
                }
                byte[] data = readLimited(body, max);
                if (data.length < PNG_MAGIC.length) {
                    throw new WardrobeException("skin.not-png");
                }
                for (int i = 0; i < PNG_MAGIC.length; i++) {
                    if (data[i] != PNG_MAGIC[i]) {
                        // HTML/JPEG/dll yang menyamar sebagai gambar
                        throw new WardrobeException(looksLikeText(data) ? "skin.not-image" : "skin.not-png");
                    }
                }
                return data;
            } catch (IOException e) {
                throw new WardrobeException("skin.download-failed");
            }
        }
    }

    private static boolean looksLikeText(byte[] d) {
        int n = Math.min(d.length, 64);
        for (int i = 0; i < n; i++) {
            int c = d[i] & 0xFF;
            if (c == '<') {
                return true;
            }
            if (c > 0x7E || (c < 0x20 && c != '\n' && c != '\r' && c != '\t')) {
                return false;
            }
        }
        return true;
    }

    private byte[] readLimited(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(max, 16384));
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = in.read(buf)) != -1) {
            total += n;
            if (total > max) {
                throw new WardrobeException("skin.too-large", "max", String.valueOf(max));
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
