package com.veyrion.wardrobe.skin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.util.WardrobeException;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.logging.Logger;

/**
 * Klien MineSkin v2. Klien Minecraft hanya menerima tekstur skin dari domain Mojang, jadi skin dari
 * URL bebas harus "ditandatangani" lewat layanan ini.
 *
 * STATUS VERIFIKASI (jujur): dari dokumentasi resmi MineSkin yang bisa dibaca saat pengembangan, yang
 * terkonfirmasi hanya: POST /v2/queue (JSON dengan "url"), polling GET /v2/queue/{jobId} sampai
 * "completed"/"failed", variant "classic"/"slim", visibility "unlisted"/"public", dan hasil di
 * skin.texture.data.value / skin.texture.data.signature. Nama header autentikasi (Bearer) dan lokasi
 * persis job id/status pada respons TIDAK terkonfirmasi, sehingga parsing dibuat toleran. Kode ini
 * BELUM diuji dengan API key sungguhan.
 */
public final class MineSkinClient {

    private final PluginSettings settings;
    private final Logger log;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public MineSkinClient(PluginSettings settings, Logger log) {
        this.settings = settings;
        this.log = log;
    }

    public SkinTexture generate(String imageUrl, SkinModel model) throws InterruptedException {
        String key = settings.mineSkinKey();
        if (key.isEmpty()) {
            throw new WardrobeException("skin.mineskin-missing");
        }
        long deadline = System.nanoTime() + Duration.ofSeconds(settings.requestTimeoutSeconds()).toNanos();

        JsonObject body = new JsonObject();
        body.addProperty("url", imageUrl);
        body.addProperty("variant", model.id());
        body.addProperty("visibility", "unlisted");
        body.addProperty("name", "veyrion-wardrobe");

        JsonObject root = send(HttpRequest.newBuilder(URI.create(settings.mineSkinEndpoint() + "/v2/queue"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())), key, deadline);

        SkinTexture direct = extractTexture(root);
        if (direct != null) {
            return direct;
        }
        String jobId = findJobId(root);
        if (jobId == null) {
            log.warning("MineSkin: respons tanpa job id dan tanpa tekstur: " + abbreviate(root.toString()));
            throw new WardrobeException("skin.mineskin-error");
        }
        while (System.nanoTime() < deadline) {
            Thread.sleep(settings.mineSkinPollMillis());
            JsonObject status = send(HttpRequest.newBuilder(
                    URI.create(settings.mineSkinEndpoint() + "/v2/queue/" + jobId)).GET(), key, deadline);
            SkinTexture t = extractTexture(status);
            if (t != null) {
                return t;
            }
            String st = findString(status, "status");
            if (st != null && st.equalsIgnoreCase("failed")) {
                throw new WardrobeException("skin.mineskin-rejected");
            }
        }
        throw new WardrobeException("skin.mineskin-timeout");
    }

    private JsonObject send(HttpRequest.Builder b, String key, long deadlineNanos) throws InterruptedException {
        long leftMs = Math.max(1000, (deadlineNanos - System.nanoTime()) / 1_000_000L);
        HttpRequest req = b.timeout(Duration.ofMillis(leftMs))
                .header("User-Agent", "VeyrionWardrobe/1.0")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + key)
                .build();
        HttpResponse<String> resp;
        try {
            resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new WardrobeException("skin.mineskin-timeout");
        } catch (IOException e) {
            throw new WardrobeException("skin.mineskin-error");
        }
        int s = resp.statusCode();
        if (s == 401 || s == 403) throw new WardrobeException("skin.mineskin-auth");
        if (s == 429) throw new WardrobeException("skin.mineskin-ratelimit");
        if (s == 400 || s == 422) throw new WardrobeException("skin.mineskin-rejected");
        if (s < 200 || s >= 300) {
            log.warning("MineSkin HTTP " + s + ": " + abbreviate(resp.body()));
            throw new WardrobeException("skin.mineskin-error");
        }
        try {
            JsonElement el = JsonParser.parseString(resp.body());
            if (!el.isJsonObject()) {
                throw new WardrobeException("skin.mineskin-error");
            }
            return el.getAsJsonObject();
        } catch (RuntimeException e) {
            if (e instanceof WardrobeException we) {
                throw we;
            }
            throw new WardrobeException("skin.mineskin-error");
        }
    }

    /** Mencari objek yang memiliki texture.data.value + signature di mana pun pada JSON. */
    static SkinTexture extractTexture(JsonElement el) {
        if (el == null) {
            return null;
        }
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            JsonElement tex = o.get("texture");
            if (tex != null && tex.isJsonObject()) {
                JsonElement data = tex.getAsJsonObject().get("data");
                if (data != null && data.isJsonObject()) {
                    JsonObject d = data.getAsJsonObject();
                    if (d.has("value") && d.has("signature") && d.get("value").isJsonPrimitive()
                            && d.get("signature").isJsonPrimitive()) {
                        String url = null;
                        JsonElement u = tex.getAsJsonObject().get("url");
                        if (u != null && u.isJsonObject() && u.getAsJsonObject().has("skin")) {
                            url = u.getAsJsonObject().get("skin").getAsString();
                        }
                        return new SkinTexture(d.get("value").getAsString(), d.get("signature").getAsString(), url,
                                System.currentTimeMillis());
                    }
                }
            }
            for (var e : o.entrySet()) {
                SkinTexture t = extractTexture(e.getValue());
                if (t != null) {
                    return t;
                }
            }
        } else if (el.isJsonArray()) {
            for (JsonElement c : el.getAsJsonArray()) {
                SkinTexture t = extractTexture(c);
                if (t != null) {
                    return t;
                }
            }
        }
        return null;
    }

    private static String findJobId(JsonObject root) {
        JsonElement job = root.get("job");
        if (job != null && job.isJsonObject() && job.getAsJsonObject().has("id")) {
            return job.getAsJsonObject().get("id").getAsString();
        }
        for (String k : new String[]{"jobId", "id"}) {
            if (root.has(k) && root.get(k).isJsonPrimitive()) {
                return root.get(k).getAsString();
            }
        }
        return null;
    }

    private static String findString(JsonElement el, String name) {
        if (el == null) {
            return null;
        }
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has(name) && o.get(name).isJsonPrimitive()) {
                return o.get(name).getAsString();
            }
            for (var e : o.entrySet()) {
                String s = findString(e.getValue(), name);
                if (s != null) {
                    return s;
                }
            }
        }
        return null;
    }

    private static String abbreviate(String s) {
        return s == null ? "" : (s.length() > 300 ? s.substring(0, 300) + "..." : s);
    }
}
