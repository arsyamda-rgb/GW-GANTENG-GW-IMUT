package com.veyrion.wardrobe.skin;

/** Tekstur yang sudah ditandatangani (dari MineSkin) dan dapat diterima klien Minecraft. */
public record SkinTexture(String value, String signature, String textureUrl, long createdAt) {
}
