package com.veyrion.wardrobe.session;

import com.veyrion.wardrobe.skin.SkinTexture;

/** Representasi "refleksi" pemain di cermin, hanya terlihat oleh satu pemain. */
public interface Reflection {

    /** Mengganti skin yang ditampilkan. null = skin pemain saat ini. */
    void setSkin(SkinTexture texture);

    /** Dipanggil berkala (tiap 2 tick) untuk mengikuti arah pandang pemain. */
    void update();

    void remove();
}
