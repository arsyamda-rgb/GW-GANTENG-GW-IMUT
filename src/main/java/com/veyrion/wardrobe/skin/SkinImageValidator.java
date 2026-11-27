package com.veyrion.wardrobe.skin;

import com.veyrion.wardrobe.util.WardrobeException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Memvalidasi bahwa PNG benar-benar tekstur skin Minecraft, bukan sekadar PNG berukuran 64x64.
 * Dimensi dibaca dari header SEBELUM dekode penuh (mencegah decompression bomb).
 */
public final class SkinImageValidator {

    public record Result(int width, int height, boolean slimLooking) {
    }

    private SkinImageValidator() {
    }

    public static Result validate(byte[] png, SkinModel chosen) {
        BufferedImage img;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
            Iterator<ImageReader> it = ImageIO.getImageReadersByFormatName("png");
            if (in == null || !it.hasNext()) {
                throw new WardrobeException("skin.not-png");
            }
            ImageReader reader = it.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                boolean ok = (w == 64 && h == 64) || (w == 64 && h == 32);
                if (!ok) {
                    throw new WardrobeException("skin.bad-dimensions", "size", w + "x" + h);
                }
                img = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof WardrobeException we) {
                throw we;
            }
            throw new WardrobeException("skin.not-png");
        }

        // Bagian dasar yang harus terlihat pada skin sungguhan (koordinat tekstur standar Minecraft).
        requireOpaque(img, 8, 8, 8, 8, "kepala");       // wajah
        requireOpaque(img, 20, 20, 8, 12, "badan");     // dada
        requireOpaque(img, 4, 20, 4, 12, "kaki");       // kaki depan

        boolean slim = false;
        if (img.getHeight() == 64) {
            // Lengan Classic 4px lebar: kolom x=47 pada sisi depan lengan kanan terisi. Slim: kosong.
            slim = opaqueRatio(img, 47, 20, 1, 12) < 0.1;
        }
        return new Result(img.getWidth(), img.getHeight(), slim);
    }

    private static void requireOpaque(BufferedImage img, int x, int y, int w, int h, String part) {
        if (opaqueRatio(img, x, y, w, h) < 0.5) {
            throw new WardrobeException("skin.invalid-texture", "part", part);
        }
    }

    private static double opaqueRatio(BufferedImage img, int x, int y, int w, int h) {
        int opaque = 0;
        for (int yy = y; yy < y + h; yy++) {
            for (int xx = x; xx < x + w; xx++) {
                int alpha = (img.getRGB(xx, yy) >>> 24) & 0xFF;
                if (alpha >= 128) {
                    opaque++;
                }
            }
        }
        return opaque / (double) (w * h);
    }
}
