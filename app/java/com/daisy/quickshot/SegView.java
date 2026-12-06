package com.daisy.quickshot;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * Vector segment readout.
 *
 * Everything is Path geometry. Lit segments get a cached blur halo (one bitmap,
 * rebuilt only when the text changes) plus a sharp vector pass on top.
 * Unlit segments are drawn at low alpha — that's the ghosting real VFDs have.
 */
public class SegView extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ghost = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private String main = "0";
    private String unit = "";
    private Themes theme = Themes.PINK_VFD;

    private final Path litPath = new Path();
    private final Path ghostPath = new Path();
    private final Path smallLit = new Path();
    private final Path smallGhost = new Path();

    private Bitmap glowCache;
    private boolean dirty = true;
    private float lastW, lastH;

    public SegView(Context c) { this(c, null); }

    public SegView(Context c, AttributeSet a) {
        super(c, a);
        fill.setStyle(Paint.Style.FILL);
        ghost.setStyle(Paint.Style.FILL);
        halo.setStyle(Paint.Style.FILL);
        textPaint.setTypeface(Typeface.MONOSPACE);
        setWillNotDraw(false);
    }

    public void setTheme(Themes t) {
        if (t == null) return;
        theme = t;
        dirty = true;
        rebuildGeometry();
        rebuildGlow();
        invalidate();
    }

    public void setValue(String main, String unit) {
        String m = main == null ? "" : main;
        String u = unit == null ? "" : unit;
        if (m.equals(this.main) && u.equals(this.unit)) return;
        this.main = m;
        this.unit = u;
        // Everything in the well is drawn, not set as text, so TalkBack and
        // uiautomator see an empty view. Publish the reading itself.
        setContentDescription(displayText());
        rebuildGeometry();
        rebuildGlow();
        invalidate();
    }

    public String displayText() {
        return unit.isEmpty() ? main : main + " " + unit;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w != lastW || h != lastH) {
            lastW = w; lastH = h;
            dirty = true;
            rebuildGeometry();
            rebuildGlow();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!theme.segments) {
            drawPlain(canvas);
            return;
        }
        if (dirty) {
            rebuildGeometry();
            rebuildGlow();
        }

        if (theme.vfd && glowCache != null && !glowCache.isRecycled()) {
            canvas.drawBitmap(glowCache, 0, 0, null);
        }

        ghost.setColor(theme.segOff);
        canvas.drawPath(ghostPath, ghost);

        fill.setColor(theme.segOn);
        canvas.drawPath(litPath, fill);
        canvas.drawPath(smallLit, fill);
    }

    private void drawPlain(Canvas canvas) {
        float h = getHeight();
        // The unit already has its own label beside the well, so the plain style
        // draws the number only. displayText() still carries it for copy/talkback.
        String s = main;
        float size = Math.min(h * 0.52f, (getWidth() * 0.92f) / Math.max(1, s.length()) * 1.55f);
        textPaint.setTextSize(Math.max(12f, size));
        textPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        textPaint.setColor(theme.plainText);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = getHeight() * 0.5f - (fm.ascent + fm.descent) * 0.5f;
        // A stroke widens the glyph box by roughly one rim, so the right inset
        // carries that extra or the last glyph's rim clips at the edge.
        float right = getWidth() - h * 0.115f;

        // Contrast rim: the fill stays exactly the colour picked, and legibility
        // comes from the outline rather than from a lifted fill.
        outlinePaint.set(textPaint);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(Math.max(2f, size * 0.07f));
        outlinePaint.setStrokeJoin(Paint.Join.ROUND);
        outlinePaint.setStrokeCap(Paint.Cap.ROUND);
        outlinePaint.setColor(rimColor(theme.plainText));
        canvas.drawText(s, right, baseline, outlinePaint);

        textPaint.setStyle(Paint.Style.FILL);
        canvas.drawText(s, right, baseline, textPaint);
    }

    /** Light rim behind a dark fill, dark rim behind a light one. */
    private static int rimColor(int fillColor) {
        float luma = (Color.red(fillColor) * 0.299f + Color.green(fillColor) * 0.587f
                + Color.blue(fillColor) * 0.114f) / 255f;
        return luma < 0.30f ? 0xD9FFFFFF : 0xD90B0609;
    }

    /**
     * Fixed-slot layout, the way a real calculator display works.
     *
     * The view is divided into a whole number of equal digit cells. Every cell
     * has its unlit segments drawn permanently, so nothing ever moves or
     * reflows: typing only changes which segments are lit, digits grow in from
     * the right, and overflow drops off the left edge.
     */
    /** Distance between one cell's right edge and the next cell's left edge. */
    private float gridGap;

    private void rebuildGeometry() {
        dirty = false;
        litPath.reset();
        ghostPath.reset();
        smallLit.reset();
        smallGhost.reset();

        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Digit height answers to the readout height, full stop. Width decides
        // how many cells fit: dragging the corner wider has to add cells, not
        // stretch the segments. Mixing the two is what made the verticals grow
        // as the panel got bigger.
        float availW = w * 0.96f;
        // A decimal point rides in the gutter of the digit before it, so it
        // must not inflate the cell count and shrink the digits.
        int need = Math.min(14, Math.max(1, main.replace(".", "").replace(",", "").length()));
        float digitH = Math.min(h * 0.62f, availW / (need * 0.700f));
        float cellW = digitH * 0.56f;
        float track = SegFont.track(cellW);

        int slots = (int) Math.floor((availW + track) / (cellW + track));
        if (slots < need) slots = need;
        if (slots < 3) slots = 3;
        if (slots > 14) slots = 14;

        // Spread the cells across the whole width so the ghost grid fills the
        // outline instead of clustering in the middle with dead margins.
        float pitch = availW / slots;
        float gap = pitch - cellW;
        float x0 = (w - availW) * 0.5f;
        float inset = Math.max(0f, (pitch - cellW - track) * 0.5f);
        float y = (h - digitH) * 0.5f;
        float t = Math.max(2.0f, cellW * 0.17f);

        // permanent unlit segments in every cell, plus the decimal dot, so the
        // background reads as a full 8.8.8.8 display before anything is typed
        // Background = the seven classic digit segments only. The letter
        // diagonals (H..K) used to be ghosted in every cell too, which drew
        // strokes across the verticals and made them read as uneven lengths.
        // Decimal dots: bottom edge level with the digit baseline, right in
        // the gutter. Lit and unlit use the same numbers so a typed decimal
        // lands exactly on the ghost one.
        gridGap = gap;
        float dotR = SegFont.dotRadius(t, cellW, gap);
        for (int i = 0; i < slots; i++) {
            float cx = x0 + i * pitch + inset;
            for (int s = 0; s < 7; s++) {
                SegFont.addSegment(ghostPath, s, cx, y, cellW, digitH, t);
            }
            ghostPath.addCircle(SegFont.dotX(cx, cellW, gap), y + digitH - dotR, dotR,
                    Path.Direction.CW);
        }

        if (PanelView.DBG) android.util.Log.i("QS", "seg " + (int) w + "x" + (int) h
                + " digitH=" + (int) digitH + " slots=" + slots + " pitch=" + (int) pitch);

        // lit segments, right-aligned into the fixed grid.
        //
        // Dots and commas do not get a cell of their own. They ride in the
        // right-hand gutter of the digit before them, which is where the ghost
        // dot already sits, so a lit decimal lands exactly on the unlit one.
        String s = main;
        int cells = 0;
        StringBuilder keep = new StringBuilder();
        for (int i = s.length() - 1; i >= 0; i--) {
            char c = s.charAt(i);
            boolean rider = (c == '.' || c == ',');
            if (!rider) {
                if (cells == slots) break;
                cells++;
            }
            keep.append(c);
        }
        s = keep.reverse().toString();

        int first = slots - cells;
        int ci = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ') continue;
            boolean rider = (c == '.' || c == ',');
            int cell = first + (rider && ci > 0 ? ci - 1 : ci);
            float cx = x0 + cell * pitch + inset;
            glyph(litPath, ghostPath, c, cx, y, cellW, digitH, t);
            if (!rider) ci++;
        }
    }

    private void glyph(Path lit, Path gh, char c, float x, float y, float w, float h, float t) {
        if (c == '\u00B2' || c == '\u00B3') {
            // superscript: small raised copy of 2 or 3
            char d = c == '\u00B2' ? '2' : '3';
            float sw = w * 0.55f, sh = h * 0.55f;
            glyph(lit, gh, d, x, y - h * 0.30f, sw, sh, t * 0.62f);
            return;
        }
        if (c == '\u00B0') {
            SegFont.ring(lit, x + w * 0.42f, y + h * 0.16f, h * 0.13f, Math.max(1.6f, t * 0.62f));
            SegFont.ring(gh, x + w * 0.42f, y + h * 0.16f, h * 0.13f, Math.max(1.6f, t * 0.62f));
            return;
        }
        if (c == '.' || c == ',') {
            // A round point sitting on the baseline, matching the ghost dot in
            // every cell. This used to be a horizontal bar across the bottom of
            // the cell, which read as "no decimal" next to the bottom segment.
            float r = SegFont.dotRadius(t, w, gridGap);
            float dx = SegFont.dotX(x, w, gridGap);
            float dy = y + h - r;
            lit.addCircle(dx, dy, r, Path.Direction.CW);
            if (c == ',') {
                lit.moveTo(dx - r * 0.55f, dy + r * 0.30f);
                lit.lineTo(dx + r * 0.75f, dy + r * 0.30f);
                lit.lineTo(dx + r * 0.15f, dy + r * 2.0f);
                lit.close();
            }
            return;
        }
        if (c == ':') {
            seg(lit, gh, SegFont.IDX_G, x, y + h * 0.34f, Math.max(w, t), t, t);
            seg(lit, gh, SegFont.IDX_G, x, y + h * 0.66f, Math.max(w, t), t, t);
            return;
        }
        if (c == '-' || c == '\u2212') {
            // Hyphen separator between feet and inches, and the typographic
            // minus on a negative result. Both are one middle bar.
            seg(lit, gh, SegFont.IDX_G, x, y + h * 0.5f - t * 0.5f, w, t, t);
            return;
        }
        if (c == '\u00B7') {
            seg(lit, gh, SegFont.IDX_G, x, y + h * 0.5f, Math.max(t, w * 0.5f), t, t);
            return;
        }
        if (c == '/') {
            SegFont.bar(lit, x, y + h, x + w, y, t);
            SegFont.bar(gh, x, y + h, x + w, y, t);
            return;
        }
        if (c == '\'' || c == '"') {
            // Feet/inches marks: short ticks hanging from the top of the cell,
            // one for feet and two for inches. Kept thin so 3' 4 1/2" still
            // fits inside the same 14-cell grid as a plain number.
            float tw = Math.max(1.6f, t * 0.62f);
            float top = y + h * 0.06f, bot = y + h * 0.30f;
            if (c == '\'') {
                SegFont.bar(lit, x + w * 0.5f, bot, x + w * 0.5f, top, tw);
            } else {
                SegFont.bar(lit, x + w * 0.40f, bot, x + w * 0.40f, top, tw);
                SegFont.bar(lit, x + w * 0.62f, bot, x + w * 0.62f, top, tw);
            }
            return;
        }
        if (c == '=') {
            seg(lit, gh, SegFont.IDX_G, x, y + h * 0.38f, w, t, t);
            seg(lit, gh, SegFont.IDX_G, x, y + h * 0.62f, w, t, t);
            return;
        }
        if (c == '+') {
            seg(lit, gh, SegFont.IDX_G, x, y + h * 0.5f - t * 0.5f, w, t, t);
            SegFont.bar(lit, x + w * 0.5f, y + h * 0.2f, x + w * 0.5f, y + h * 0.8f, t);
            SegFont.bar(gh, x + w * 0.5f, y + h * 0.2f, x + w * 0.5f, y + h * 0.8f, t);
            return;
        }
        if (c == ' ') return;

        int mask = SegFont.mask(c);
        for (int s = 0; s < SegFont.COUNT; s++) {
            if ((mask & (1 << s)) != 0) {
                SegFont.addSegment(lit, s, x, y, w, h, t);
            }
            SegFont.addSegment(gh, s, x, y, w, h, t);
        }
    }

    private void seg(Path lit, Path gh, int idx, float x, float y, float w, float h, float t) {
        SegFont.addSegment(lit, idx, x, y, w, h, t);
        SegFont.addSegment(gh, idx, x, y, w, h, t);
    }

    /** Blur the lit path into a cached bitmap. Only VFD styles use this. */
    private void rebuildGlow() {
        if (glowCache != null) {
            glowCache.recycle();
            glowCache = null;
        }
        if (!theme.vfd || !theme.segments) return;
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        try {
            glowCache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError e) {
            glowCache = null;
            return;
        }

        Canvas c = new Canvas(glowCache);
        float strokeish = Math.max(3f, h * 0.018f);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Themes.alpha(theme.segGlow, 0.95f));
        p.setMaskFilter(new BlurMaskFilter(strokeish * 2.4f, BlurMaskFilter.Blur.NORMAL));
        c.drawPath(litPath, p);
        c.drawPath(smallLit, p);

        p.setMaskFilter(new BlurMaskFilter(strokeish * 1.1f, BlurMaskFilter.Blur.NORMAL));
        p.setColor(Themes.alpha(theme.segGlow, 0.75f));
        c.drawPath(litPath, p);
        c.drawPath(smallLit, p);
    }
}
