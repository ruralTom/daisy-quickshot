package com.daisy.quickshot;

import android.graphics.Path;

/**
 * Segment geometry + glyph tables.
 *
 * 11 segments per cell:
 *   A top, G middle, D bottom (horizontals)
 *   F upper-left, B upper-right, E lower-left, C lower-right (verticals)
 *   H upper-left diagonal, I upper-right diagonal,
 *   J lower-right diagonal, K lower-left diagonal
 *
 * Digits use the classic 7. Letters use diagonals where they help.
 * Every glyph is a polygon path, nothing raster, nothing font-based.
 */
public final class SegFont {

    public static final int A = 1;
    public static final int B = 1 << 1;
    public static final int C = 1 << 2;
    public static final int D = 1 << 3;
    public static final int E = 1 << 4;
    public static final int F = 1 << 5;
    public static final int G = 1 << 6;
    public static final int H = 1 << 7;
    public static final int I = 1 << 8;
    public static final int J = 1 << 9;
    public static final int K = 1 << 10;

    public static final int COUNT = 11;

    /**
     * Segment G's *index*, for callers that add one segment directly.
     * {@link #G} is a mask bit (1 &lt;&lt; 6); handing it to addSegment() selects
     * case 64, falls through the switch and silently draws nothing.
     */
    public static final int IDX_G = 6;

    private SegFont() {}

    /** Mask of lit segments for a character, or 0 if the glyph is special-cased. */
    public static int mask(char in) {
        char c = Character.toUpperCase(in);
        switch (c) {
            // digits
            case '0': return A|B|C|D|E|F;
            case '1': return B|C;
            case '2': return A|B|G|E|D;
            case '3': return A|B|G|C|D;
            case '4': return F|G|B|C;
            case '5': return A|F|G|C|D;
            case '6': return A|F|G|E|C|D;
            case '7': return A|B|C;
            case '8': return A|B|C|D|E|F|G;
            case '9': return A|B|C|D|F|G;
            // letters
            case 'A': return A|B|C|E|F|G;
            case 'B': return F|E|D|C|G;
            case 'C': return A|D|E|F;
            case 'D': return B|C|D|E|G;
            case 'E': return A|D|E|F|G;
            case 'F': return A|E|F|G;
            case 'G': return A|C|D|E|F;
            case 'H': return B|C|E|F|G;
            case 'I': return E|F;
            case 'J': return B|C|D|E;
            case 'K': return F|E|I|J|G;
            case 'L': return D|E|F;
            case 'M': return E|F|A|H|I;
            case 'N': return E|F|H|J;
            case 'O': return A|B|C|D|E|F;
            case 'P': return A|B|E|F|G;
            case 'Q': return A|B|C|D|E|F|J;
            case 'R': return A|B|E|F|G|J;
            case 'S': return A|F|G|C|D;
            case 'T': return A|E|F;
            case 'U': return B|C|D|E|F;
            case 'V': return E|F|J|K;
            case 'W': return B|C|H|K;
            case 'X': return H|I|J|K;
            case 'Y': return H|I|J;
            case 'Z': return A|I|K|D;
            default:
                return A|B|C|D|E|F|G|H|I|J|K;
        }
    }

    public static boolean isSpecial(char c) {
        return c == '.' || c == ',' || c == '-' || c == ' ' || c == '\u00B0'
                || c == '/' || c == ':' || c == '\u00B2' || c == '\u00B3'
                || c == '\u00B7' || c == '=' || c == '+' || c == '\'' || c == '"';
    }

    /** How wide, in cell units, this character wants to be. */
    public static float advance(char c) {
        switch (c) {
            case '.': case ',': case ':': return 0.30f;
            case '-': case '\u00B7': return 0.62f;
            case ' ': return 0.40f;
            case '/': return 0.56f;
            case '\'': case '"': return 0.42f;
            case '1': return 0.74f;
            default: return 1.0f;
        }
    }

    /**
     * Append the polygon for segment {@code idx} inside the box (x,y,w,h).
     *
     * The seven digit segments are mitred: every end is a 45-degree point, and
     * each one stops {@code g} short of the junction it would otherwise share.
     * Flat ends were the reason the verticals read as a different length from
     * the horizontals, and why the top of a lower vertical did not line up
     * with the middle bar's point.
     */
    public static void addSegment(Path p, int idx, float x, float y, float w, float h, float t) {
        // Trim a little off every edge: the stroke loses a touch of weight
        // (bold -> regular) and each end pulls back past the crossing stroke
        // by a hairline, so a horizontal meeting a vertical reads as two
        // pieces with air between them instead of one seamless mitre.
        t -= t * 0.08f;
        float half = t * 0.5f;
        float trim = Math.max(1.1f, t * 0.11f);
        float e = Math.min(w * 0.16f, h * 0.10f);
        float xL = x + half, xR = x + w - half;
        float yT = y + half, yM = y + h * 0.5f, yB = y + h - half;
        // Two different joints, deliberately:
        //   outer ends stop a hairline short of the crossing stroke, so a
        //   corner reads as two separate pieces rather than a welded mitre.
        //   the middle junctions stop short by g - a wider gap, because that
        //   is the seam that makes a tall vertical read as two segments.
        float ix = half + trim;
        float iy = half + trim;
        // A vertical sits centred in the space between the two horizontals it
        // bridges: the same air above it as below it, so the top of a lower
        // vertical doesn't crowd the middle bar while floating off the bottom.
        float yP = half + trim;   // vertical ends, measured from the centreline
        switch (idx) {
            case 0:  pointed(p, xL + ix, yT, xR - ix, yT, t); break;                 // A
            case 1:  pointed(p, xR, yT + iy, xR, yM - yP, t); break;                  // B
            case 2:  pointed(p, xR, yM + yP, xR, yB - iy, t); break;                  // C
            case 3:  pointed(p, xL + ix, yB, xR - ix, yB, t); break;                 // D
            case 4:  pointed(p, xL, yM + yP, xL, yB - iy, t); break;                  // E
            case 5:  pointed(p, xL, yT + iy, xL, yM - yP, t); break;                  // F
            case 6:  pointed(p, xL + ix, yM, xR - ix, yM, t); break;                 // G
            case 7:  bar(p, x + e * 0.6f, y + h * 0.5f - e * 0.6f, x + w * 0.5f, y + e * 0.6f, t * 0.86f); break;  // H
            case 8:  bar(p, x + w - e * 0.6f, y + h * 0.5f - e * 0.6f, x + w * 0.5f, y + e * 0.6f, t * 0.86f); break;  // I
            case 9:  bar(p, x + w - e * 0.6f, y + h * 0.5f + e * 0.6f, x + w * 0.5f, y + h - e * 0.6f, t * 0.86f); break;  // J
            case 10: bar(p, x + e * 0.6f, y + h * 0.5f + e * 0.6f, x + w * 0.5f, y + h - e * 0.6f, t * 0.86f); break;  // K
            default: break;
        }
    }

    /** Axis-aligned bar with 45-degree mitred points at both ends. */
    public static void pointed(Path p, float x1, float y1, float x2, float y2, float t) {
        float h = t * 0.5f;
        if (Math.abs(y1 - y2) < 0.01f) {                  // horizontal
            p.moveTo(x1, y1);
            p.lineTo(x1 + h, y1 - h);
            p.lineTo(x2 - h, y2 - h);
            p.lineTo(x2, y2);
            p.lineTo(x2 - h, y2 + h);
            p.lineTo(x1 + h, y1 + h);
            p.close();
        } else {                                          // vertical
            p.moveTo(x1, y1);
            p.lineTo(x1 + h, y1 + h);
            p.lineTo(x2 + h, y2 - h);
            p.lineTo(x2, y2);
            p.lineTo(x2 - h, y2 - h);
            p.lineTo(x1 - h, y1 + h);
            p.close();
        }
    }

    /** Classic beveled-bar polygon between two points. */
    public static void bar(Path p, float x1, float y1, float x2, float y2, float t) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.001f) len = 0.001f;
        float ux = dx / len, uy = dy / len;
        float nx = -uy, ny = ux;
        float half = t * 0.5f;
        float bevel = Math.min(t * 0.5f, len * 0.45f);

        float ax = x1 + ux * bevel, ay = y1 + uy * bevel;
        float bx = x2 - ux * bevel, by = y2 - uy * bevel;

        p.moveTo(x1, y1);
        p.lineTo(ax + nx * half, ay + ny * half);
        p.lineTo(bx + nx * half, by + ny * half);
        p.lineTo(x2, y2);
        p.lineTo(bx - nx * half, by - ny * half);
        p.lineTo(ax - nx * half, ay - ny * half);
        p.close();
    }

    /**
     * Radius of the decimal point that lives in every cell's right-hand
     * gutter. Its bottom edge is placed on the digit baseline, so it reads
     * level with the bottom segment rather than floating under the row.
     */
    /**
     * Decimal point radius.
     *
     * The point lives in the gutter between cells, which is only
     * cellW * 0.15 wide, so the radius answers to that width rather than to
     * the stroke: anything fatter than about half the gutter merges into the
     * neighbouring digits and reads as a connecting bar instead of a point.
     */
    public static float dotRadius(float t, float cellW, float gap) {
        return Math.max(2.2f, Math.min(gap * 0.31f, t * 0.62f));
    }

    /** Horizontal centre of the decimal point for a cell starting at x. */
    public static float dotX(float x, float cellW, float gap) {
        return x + cellW + gap * 0.56f;
    }

    /**
     * Gap between digit cells, as a fraction of cell width.
     *
     * The decimal point lives in this gap, so the gap has to be wide enough to
     * hold a point you can actually see: at 0.15 the point had to shrink to
     * 0.76 of the stroke width to avoid touching its neighbours. 0.21 gives a
     * point roughly the same weight as a segment, which is how a real display
     * reads.
     */
    public static float track(float cellW) {
        return cellW * 0.21f;
    }

    /** Small ring for the degree symbol. */
    public static void ring(Path p, float cx, float cy, float r, float t) {
        p.addCircle(cx, cy, r, Path.Direction.CW);
        Path inner = new Path();
        inner.addCircle(cx, cy, r - t, Path.Direction.CCW);
        p.op(inner, Path.Op.DIFFERENCE);
    }
}
