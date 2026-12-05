package com.daisy.quickshot;

import android.graphics.Color;

/** Readout palettes. All colours hand-picked; no theming engine, no Material. */
public final class Themes {

    public final int id;
    public final String name;

    public final int card;        // panel background
    public final int cardEdge;    // 1px hairline
    public final int text;        // primary text
    public final int textDim;     // secondary text
    public final int keyBg;       // number key
    public final int keyBgOp;     // operator key
    public final int keyBgEq;     // equals key
    public final int keyText;
    public final int accent;      // gold-ish trim / active tab

    /** Segment display */
    public final int segOn;       // lit segment fill
    public final int segHot;      // inner highlight
    public final int segGlow;     // halo colour
    public final int segOff;      // unlit segment
    public final int displayBg;   // well behind the segments
    public final boolean vfd;     // does it glow + ghost?
    public final boolean segments; // false = plain text readout
    public final int plainText;   // colour for the plain style

    private Themes(int id, String name, int card, int cardEdge, int text, int textDim,
                   int keyBg, int keyBgOp, int keyBgEq, int keyText, int accent,
                   int segOn, int segHot, int segGlow, int segOff, int displayBg,
                   boolean vfd, boolean segments, int plainText) {
        this.id = id; this.name = name;
        this.card = card; this.cardEdge = cardEdge; this.text = text; this.textDim = textDim;
        this.keyBg = keyBg; this.keyBgOp = keyBgOp; this.keyBgEq = keyBgEq;
        this.keyText = keyText; this.accent = accent;
        this.segOn = segOn; this.segHot = segHot; this.segGlow = segGlow; this.segOff = segOff;
        this.displayBg = displayBg; this.vfd = vfd; this.segments = segments; this.plainText = plainText;
    }

    public static final Themes PINK_VFD = new Themes(
            Prefs.STYLE_PINK_VFD, "Pink VFD",
            0xFF170A12, 0x33FF7FB8, 0xFFF6E9F1, 0xB3C9A8BC,
            0xFF26121F, 0xFF33182A, 0xFFFF2E86, 0xFFFFE9F4, 0xFFFF4E9E,
            0xFFFF4E9E, 0xFFFFD9EC, 0xFFFF2E86, 0x14FF6FB0,
            0xFF0C0509, true, true, 0xFFFF6FB8);

    public static final Themes CYAN_VFD = new Themes(
            Prefs.STYLE_CYAN_VFD, "Cyan VFD",
            0xFF060F14, 0x3337E7FF, 0xFFE6FBFF, 0xA888BFCB,
            0xFF0D1B22, 0xFF11262F, 0xFF18C8E8, 0xFFEAFFFF, 0xFF3BE9FF,
            0xFF3BE9FF, 0xFFD9FBFF, 0xFF17C9EE, 0x1418C8E8,
            0xFF030A0D, true, true, 0xFF5FE4FF);

    public static final Themes RED_LCD = new Themes(
            Prefs.STYLE_RED_LCD, "Red LCD",
            0xFF160A08, 0x33FF5A3C, 0xFFF3E3DE, 0xB3BCA198,
            0xFF22110D, 0xFF2C1712, 0xFFE8361F, 0xFFFFEDE8, 0xFFFF3B22,
            0xFFFF3B22, 0xFFFF8A72, 0x00FF3B22, 0x1AFF3B22,
            0xFF120604, false, true, 0xFFFF5A44);

    public static final Themes GREEN_LCD = new Themes(
            Prefs.STYLE_GREEN_LCD, "Green LCD",
            0xFF0A130C, 0x334CFF6B, 0xFFE4F4E6, 0xA8A5BFA9,
            0xFF12200F, 0xFF172A18, 0xFF3FBF57, 0xFFEDFFEE, 0xFF6BFF8F,
            0xFF6BFF8F, 0xFFCFFFDB, 0x006BFF8F, 0x1A6BFF8F,
            0xFF071008, false, true, 0xFF7CFF9A);

    public static final Themes PLAIN = new Themes(
            Prefs.STYLE_PLAIN, "Plain text",
            0xFF141118, 0x33FFFFFF, 0xFFF2EEF6, 0xB3A9A2B4,
            0xFF201C25, 0xFF2A2531, 0xFFFF2E86, 0xFFFFFFFF, 0xFFE9C46A,
            0xFFFF2E86, 0xFFFFD9EC, 0x00000000, 0x00FFFFFF,
            0xFF141118, false, false, 0xFFFFD9EC);


    public static final int CUSTOM_ID = 5;

    /**
     * Build a full palette from one colour. Same shape as the hand-picked ones,
     * but the hue drives the card tint, the keys, the trim and the segments, so
     * a user-picked colour never looks bolted on.
     */
    public static Themes custom(int rgb) {
        float[] hsv = new float[3];
        Color.colorToHSV(rgb & 0x00FFFFFF, hsv);
        float h = hsv[0];
        float sat = hsv[1];
        float val = hsv[2];
        // Chrome (sliders, thumbs, switches, chips, headers) has no glow and no
        // outline, so it needs a value floor to stay visible on the near-black
        // card. Same hue and saturation, so it still reads as the picked colour.
        int chrome = Color.HSVToColor(new float[] { h, Math.max(0.30f, Math.min(1f, sat)),
                Math.max(val, 0.72f) });
        int card = Color.HSVToColor(new float[] { h, Math.min(1f, sat * 0.55f + 0.18f), 0.055f });
        int key = Color.HSVToColor(new float[] { h, Math.min(1f, sat * 0.55f + 0.18f), 0.105f });
        int keyOp = Color.HSVToColor(new float[] { h, Math.min(1f, sat * 0.55f + 0.18f), 0.15f });
        int well = Color.HSVToColor(new float[] { h, Math.min(1f, sat * 0.55f + 0.18f), 0.025f });
        int text = Color.HSVToColor(new float[] { h, 0.05f, 0.97f });
        return new Themes(CUSTOM_ID, "Custom",
                card, alpha(rgb, 0.20f), text, alpha(text, 0.70f),
                key, keyOp, rgb, 0xFFFFFFFF, chrome,
                rgb, rgb, rgb, alpha(rgb, 0.09f),
                well, true, true, rgb);
    }

    /** Whichever palette the preferences currently point at. */
    public static Themes resolve(Prefs p) {
        return p.style() == Prefs.STYLE_CUSTOM ? custom(p.vfdColor()) : byId(p.style());
    }

    private static final Themes[] ALL = { PINK_VFD, CYAN_VFD, RED_LCD, GREEN_LCD, PLAIN };

    public static Themes byId(int id) {
        for (Themes t : ALL) if (t.id == id) return t;
        return PINK_VFD;
    }

    public static Themes[] all() { return ALL; }

    public static int alpha(int color, float a) {
        int al = Math.round(Color.alpha(color) * a);
        return (color & 0x00FFFFFF) | (al << 24);
    }
}
