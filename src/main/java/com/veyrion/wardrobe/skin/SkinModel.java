package com.veyrion.wardrobe.skin;

import java.util.Locale;

public enum SkinModel {
    CLASSIC("classic", "Classic"),
    SLIM("slim", "Slim");

    private final String id;
    private final String label;

    SkinModel(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** Nilai yang dipakai MineSkin ("classic" / "slim") dan disimpan di database. */
    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public SkinModel toggled() {
        return this == CLASSIC ? SLIM : CLASSIC;
    }

    public static SkinModel parse(String s) {
        if (s == null) {
            return null;
        }
        String t = s.toLowerCase(Locale.ROOT).trim();
        for (SkinModel m : values()) {
            if (m.id.equals(t)) {
                return m;
            }
        }
        return null;
    }

    public static SkinModel parseOrDefault(String s) {
        SkinModel m = parse(s);
        return m == null ? CLASSIC : m;
    }
}
