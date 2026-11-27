package com.veyrion.wardrobe.util;

/** Error yang aman ditampilkan ke pemain: berisi kunci pesan di messages.yml dan placeholder. */
public final class WardrobeException extends RuntimeException {

    private final String key;
    private final String[] placeholders;

    public WardrobeException(String key, String... placeholders) {
        super(key, null, false, false);
        this.key = key;
        this.placeholders = placeholders;
    }

    public String key() {
        return key;
    }

    public String[] placeholders() {
        return placeholders;
    }

    /** Membuka CompletionException/ExecutionException hingga ketemu WardrobeException, jika ada. */
    public static WardrobeException unwrap(Throwable t) {
        Throwable cur = t;
        int guard = 0;
        while (cur != null && guard++ < 10) {
            if (cur instanceof WardrobeException we) {
                return we;
            }
            cur = cur.getCause();
        }
        return null;
    }

}
