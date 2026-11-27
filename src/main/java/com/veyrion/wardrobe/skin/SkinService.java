package com.veyrion.wardrobe.skin;

import com.veyrion.wardrobe.config.PluginSettings;
import com.veyrion.wardrobe.database.SkinCacheRepository;
import com.veyrion.wardrobe.util.WardrobeException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Alur: validasi URL -> cache -> unduh (async, batas ukuran/waktu) -> validasi tekstur ->
 * tandatangani via MineSkin -> simpan cache. Jumlah proses paralel dibatasi oleh ukuran thread pool.
 */
public final class SkinService {

    /** Hasil pemrosesan: tekstur siap pakai dan peringatan opsional. */
    public record Processed(SkinTexture texture, String warningKey) {
    }

    private final PluginSettings settings;
    private final SkinCacheRepository cacheRepo;
    private final Logger log;
    private final SkinUrlValidator validator;
    private final SkinDownloader downloader;
    private final MineSkinClient mineSkin;
    private final ThreadPoolExecutor pool;
    private final Map<String, SkinTexture> memory = new ConcurrentHashMap<>();

    public SkinService(PluginSettings settings, SkinCacheRepository cacheRepo, Logger log) {
        this.settings = settings;
        this.cacheRepo = cacheRepo;
        this.log = log;
        this.validator = new SkinUrlValidator(settings);
        this.downloader = new SkinDownloader(settings, validator);
        this.mineSkin = new MineSkinClient(settings, log);
        int n = settings.maxConcurrent();
        // Antrean dibatasi agar tidak menumpuk tanpa batas.
        this.pool = new ThreadPoolExecutor(n, n, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(32), r -> {
            Thread t = new Thread(r, "VeyrionWardrobe-Skin");
            t.setDaemon(true);
            return t;
        });
        this.pool.allowCoreThreadTimeOut(true);
    }

    public static String cacheKey(String url, SkinModel model) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest((url.trim() + "|" + model.id()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean fresh(SkinTexture t) {
        return t != null && System.currentTimeMillis() - t.createdAt() < settings.cacheTtlHours() * 3_600_000L;
    }

    /** true jika hasil sudah ada di cache memori (tidak akan memanggil MineSkin). */
    public boolean isCachedInMemory(String url, SkinModel model) {
        return fresh(memory.get(cacheKey(url, model)));
    }

    public CompletableFuture<Processed> process(String url, SkinModel model) {
        CompletableFuture<Processed> f = new CompletableFuture<>();
        try {
            pool.execute(() -> {
                try {
                    f.complete(processBlocking(url, model));
                } catch (WardrobeException e) {
                    f.completeExceptionally(e);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    f.completeExceptionally(new WardrobeException("skin.timeout"));
                } catch (Throwable t) {
                    log.log(Level.SEVERE, "Error tak terduga saat memproses skin", t);
                    f.completeExceptionally(new WardrobeException("error.internal"));
                }
            });
        } catch (RejectedExecutionException e) {
            f.completeExceptionally(new WardrobeException("skin.busy"));
        }
        return f;
    }

    /** Hanya memvalidasi URL + gambar (tanpa MineSkin). Hasil: kunci peringatan atau null. */
    public CompletableFuture<String> validate(String url, SkinModel model) {
        CompletableFuture<String> f = new CompletableFuture<>();
        try {
            pool.execute(() -> {
                try {
                    URI uri = validator.validate(url);
                    byte[] png = downloader.download(uri);
                    SkinImageValidator.Result r = SkinImageValidator.validate(png, model);
                    f.complete((r.slimLooking() && model == SkinModel.CLASSIC) ? "skin.warn-model" : null);
                } catch (WardrobeException e) {
                    f.completeExceptionally(e);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    f.completeExceptionally(new WardrobeException("skin.timeout"));
                } catch (Throwable t) {
                    log.log(Level.SEVERE, "Error tak terduga saat validasi skin", t);
                    f.completeExceptionally(new WardrobeException("error.internal"));
                }
            });
        } catch (RejectedExecutionException e) {
            f.completeExceptionally(new WardrobeException("skin.busy"));
        }
        return f;
    }

    private Processed processBlocking(String url, SkinModel model) throws InterruptedException {
        URI uri = validator.validate(url);
        String normalized = uri.toString();
        String key = cacheKey(normalized, model);

        SkinTexture cached = memory.get(key);
        if (!fresh(cached)) {
            cached = null;
            try {
                SkinTexture db = cacheRepo.get(key).join();
                if (fresh(db)) {
                    cached = db;
                }
            } catch (CompletionException e) {
                log.log(Level.WARNING, "Gagal membaca cache skin dari database", e);
            }
        }
        if (cached != null) {
            remember(key, cached);
            return new Processed(cached, null);
        }

        byte[] png = downloader.download(uri);
        SkinImageValidator.Result check = SkinImageValidator.validate(png, model);
        String warning = (check.slimLooking() && model == SkinModel.CLASSIC) ? "skin.warn-model" : null;

        SkinTexture texture = mineSkin.generate(normalized, model);
        remember(key, texture);
        cacheRepo.put(key, texture).exceptionally(t -> {
            log.log(Level.WARNING, "Gagal menyimpan cache skin", t);
            return null;
        });
        return new Processed(texture, warning);
    }

    private void remember(String key, SkinTexture t) {
        if (memory.size() >= settings.cacheMaxMemory()) {
            memory.clear();
        }
        memory.put(key, t);
    }

    public void purgeExpiredAsync() {
        long cutoff = System.currentTimeMillis() - settings.cacheTtlHours() * 3_600_000L;
        cacheRepo.purgeOlderThan(cutoff).exceptionally(t -> null);
    }

    public void shutdown() {
        pool.shutdownNow();
    }

}
