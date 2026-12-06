package com.daisy.quickshot;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Expression evaluator. Recursive descent, double precision internally,
 * BigDecimal only for tidy output.
 *
 * Accepts the display glyphs the keypad inserts: × ÷ − √ and normal ASCII.
 */
public final class CalcEngine {

    private String expr = "";

    public String expr() { return expr; }
    public void clear() { expr = ""; }
    public void set(String s) { expr = s == null ? "" : s; }

    public void back() {
        if (expr.isEmpty()) return;
        // delete a trailing function/operator as one unit
        String[] tokens = { "\u221A", "+", "\u2212", "\u00D7", "\u00F7", "^", "%" };
        for (String t : tokens) {
            if (expr.endsWith(t) && expr.length() > 1) {
                expr = expr.substring(0, expr.length() - t.length());
                return;
            }
        }
        expr = expr.substring(0, expr.length() - 1);
    }

    public void append(String s) { expr += s; }

    public void negate() {
        if (expr.isEmpty()) { expr = "\u2212"; return; }
        // if the whole expression is a plain number, flip its sign
        if (isPlainNumber(expr)) {
            if (expr.startsWith("\u2212")) expr = expr.substring(1);
            else if (expr.startsWith("-")) expr = expr.substring(1);
            else expr = "\u2212" + expr;
            return;
        }
        int cut = lastOperandStart(expr);
        String head = expr.substring(0, cut);
        String tail = expr.substring(cut);
        if (tail.startsWith("\u2212")) tail = tail.substring(1);
        else tail = "\u2212" + tail;
        expr = head + tail;
    }

    private static int lastOperandStart(String s) {
        int cut = 0;
        for (int i = s.length() - 1; i >= 0; i--) {
            char c = s.charAt(i);
            if (c == '+' || c == '\u2212' || c == '-' || c == '\u00D7' || c == '\u00F7'
                    || c == '(' || c == ')') {
                cut = i + 1;
                break;
            }
        }
        return cut;
    }

    private static boolean isPlainNumber(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!(Character.isDigit(c) || c == '.' || c == '\u2212' || c == '-')) return false;
        }
        return true;
    }

    /** Evaluate and return null on failure. */
    public Double evalOrNull() {
        String s = expr;
        if (s.isEmpty()) return null;
        try {
            return eval(s);
        } catch (Exception e) {
            return null;
        }
    }

    // ---- parser ----

    public static double eval(String display) {
        String s = display
                .replace('\u00D7', '*')
                .replace('\u00F7', '/')
                .replace('\u2212', '-');
        P p = new P(s);
        double v = p.expr();
        p.ws();
        if (!p.done()) throw new IllegalArgumentException("trailing input");
        return v;
    }

    private static final class P {
        final String s;
        int i;
        P(String s) { this.s = s; }

        void ws() { while (i < s.length() && s.charAt(i) == ' ') i++; }
        boolean done() { return i >= s.length(); }
        char peek() { return i < s.length() ? s.charAt(i) : '\0'; }

        double expr() {
            double v = term();
            while (true) {
                ws();
                char c = peek();
                if (c == '+') { i++; v += term(); }
                else if (c == '-') { i++; v -= term(); }
                else return v;
            }
        }

        double term() {
            double v = power();
            while (true) {
                ws();
                char c = peek();
                if (c == '*') { i++; v *= power(); }
                else if (c == '/') { i++; v /= power(); }
                else return v;
            }
        }

        double power() {
            double base = unary();
            ws();
            if (peek() == '^') {
                i++;
                double e = power();          // right associative
                return Math.pow(base, e);
            }
            return base;
        }

        double unary() {
            ws();
            char c = peek();
            if (c == '-') { i++; return -unary(); }
            if (c == '+') { i++; return unary(); }
            if (c == '\u221A') { i++; return Math.sqrt(unary()); }
            return postfix();
        }

        double postfix() {
            double v = primary();
            while (true) {
                ws();
                if (peek() == '%') { i++; v = v / 100.0; }
                else if (peek() == '!') { i++; v = fact(v); }
                else return v;
            }
        }

        double primary() {
            ws();
            char c = peek();
            if (c == '(') {
                i++;
                double v = expr();
                ws();
                if (peek() == ')') i++;
                return v;
            }
            if (c == '\u03C0') { i++; return Math.PI; }
            if (c == 'e' && (i + 1 >= s.length() || !Character.isDigit(s.charAt(i + 1)))) {
                i++; return Math.E;
            }
            int start = i;
            while (i < s.length()) {
                char d = s.charAt(i);
                if (Character.isDigit(d) || d == '.') i++;
                else break;
            }
            if (start == i) throw new IllegalArgumentException("digit expected at " + i);
            return Double.parseDouble(s.substring(start, i));
        }

        double fact(double v) {
            if (v < 0 || v > 170 || v != Math.floor(v)) throw new IllegalArgumentException("bad factorial");
            double r = 1;
            for (int k = 2; k <= (int) v; k++) r *= k;
            return r;
        }
    }

    // ---- output ----

    /** Format with a fixed significant-digit budget and optional engineering exponents. */
    public static String fmt(double v, int sig, boolean eng) {
        if (Double.isNaN(v)) return "Error";
        if (Double.isInfinite(v)) return v > 0 ? "\u221E" : "-\u221E";
        if (v == 0) return "0";

        if (!Double.isFinite(v)) return "Error";

        double av = Math.abs(v);

        if (eng) {
            int exp = (int) Math.floor(Math.log10(av));
            int e3 = (int) Math.floor(exp / 3.0) * 3;
            double mant = v / Math.pow(10, e3);
            String m = trim(new BigDecimal(mant).round(new MathContext(sig, RoundingMode.HALF_UP)));
            if (m.endsWith(".0")) m = m.substring(0, m.length() - 2);
            if (e3 == 0) return m;
            return m + "e" + e3;
        }

        // Plain decimal first: a unit conversion that lands on 0.000001 should
        // read as 0.000001, not 1e-6. Only very long values fall back to an
        // exponent, so the engineering toggle is the thing that decides whether
        // you see exponents at all for everyday numbers.
        BigDecimal plainBd = new BigDecimal(v).round(new MathContext(sig, RoundingMode.HALF_UP))
                .stripTrailingZeros();
        String plain = trim(plainBd);
        if (av >= 1e12 || plain.length() > 14) {
            // scientific
            String sci = String.format(java.util.Locale.US, "%." + (sig - 1) + "e", v);
            int ePos = sci.indexOf('e');
            String mant = sci.substring(0, ePos);
            String ex = sci.substring(ePos + 1);
            while (mant.contains(".") && mant.endsWith("0")) mant = mant.substring(0, mant.length() - 1);
            if (mant.endsWith(".")) mant = mant.substring(0, mant.length() - 1);
            try {
                int ev = Integer.parseInt(ex);
                return mant + "e" + ev;
            } catch (NumberFormatException ignored) {
                return sci;
            }
        }

        return plain;
    }

    /**
     * Conversion output: a fixed number of decimal places, trailing zeros dropped.
     * The calculator keeps fmt()'s significant-digit budget; this is only for unit
     * conversion, where "1 in = 2.54 cm" should not read as 2.540000000.
     */
    public static String fmtConv(double v, int decimals, boolean eng) {
        if (Double.isNaN(v)) return "Error";
        if (!Double.isFinite(v)) return v > 0 ? "\u221E" : "-\u221E";
        if (v == 0) return "0";
        int dec = Math.max(0, Math.min(9, decimals));
        if (eng) return fmt(v, dec + 2, true);
        double av = Math.abs(v);
        // At or below the requested scale a rounded value would read as 0, which
        // is a lie about a small quantity. Fall back to significant digits.
        if (av < Math.pow(10, -dec)) return fmt(v, dec + 2, false);
        String plain = trim(BigDecimal.valueOf(v).setScale(dec, RoundingMode.HALF_UP));
        if (av >= 1e12 || plain.length() > 14) return fmt(v, dec + 2, false);
        return plain;
    }

    private static String trim(BigDecimal bd) {
        String s = bd.stripTrailingZeros().toPlainString();
        if (s.equals("-0")) return "0";
        return s;
    }

    /**
     * Inches as a carpenter reads them. 10.4 in at 16ths -> {@code 10 3/8"},
     * 38.2 in to feet -> {@code 3' 2 3/16"}. Returns null when the unit or the
     * setting does not apply, so the caller can fall back to decimals.
     *
     * @param inches  the value in inches (feet arrive as inches x 12)
     * @param unit    "in" or "ft"
     * @param denom   denominator to round to: 2, 4, 8, 16, 32, 64, or 0 for off
     */
    public static String frac(double inches, String unit, int denom) {
        if (denom < 2 || (!"in".equals(unit) && !"ft".equals(unit))) return null;
        if (Double.isNaN(inches) || Double.isInfinite(inches)) return null;
        if (Math.abs(inches) >= 1e9) return null;

        String sign = inches < 0 ? "\u2212" : "";
        double a = Math.abs(inches);
        long whole, num, den;
        int feet = 0;

        if ("ft".equals(unit)) {
            double totalIn = a;
            feet = (int) Math.floor(totalIn / 12.0);
            double rem = totalIn - feet * 12.0;
            long ticks = Math.round(rem * denom);
            // 11 63/64 rounds up to a whole foot, not to 12 0/64.
            if (ticks >= 12L * denom) { feet++; ticks -= 12L * denom; }
            whole = ticks / denom;
            num = ticks % denom;
            den = denom;
        } else {
            long ticks = Math.round(a * denom);
            whole = ticks / denom;
            num = ticks % denom;
            den = denom;
            if (whole == 0 && num == 0) { whole = 0; num = 0; }
        }

        // 12/16 -> 3/4. A zero numerator drops the fraction entirely.
        if (num > 0) {
            long g = gcd(num, den);
            num /= g;
            den /= g;
        }

        StringBuilder sb = new StringBuilder(sign);
        // Under a foot the feet mark adds nothing: 10 3/8" is how anyone says
        // it, and 0' 10 3/8" reads like a mistake. Feet only appear once there
        // is at least one of them.
        if ("ft".equals(unit) && feet > 0) {
            // 3'-2 3/16" is how it is written on a drawing and how anyone
            // reading a tape aloud says it. The hyphen is the standard
            // separator, not a space.
            sb.append(feet).append('\'');
            if (whole > 0 || num > 0) {
                sb.append('-');
                if (whole > 0) {
                    sb.append(whole);
                    if (num > 0) sb.append(' ');
                }
                if (num > 0) sb.append(num).append('/').append(den);
                sb.append('"');
            }
        } else {
            if (whole > 0) {
                sb.append(whole);
                if (num > 0) sb.append(' ').append(num).append('/').append(den);
            } else if (num > 0) {
                sb.append(num).append('/').append(den);
            } else {
                sb.append('0');
            }
            sb.append('"');
        }
        return sb.toString();
    }

    /**
     * Cooking amounts. Cups and spoons are spoken in halves, thirds and
     * quarters, never in hundredths. Returns null when the value is nowhere
     * near a fraction anyone would say out loud, so the caller keeps decimals.
     */
    public static String cookFrac(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return null;
        if (Math.abs(v) >= 1e6) return null;
        String sign = v < 0 ? "\u2212" : "";
        double a = Math.abs(v);
        long whole = (long) Math.floor(a + 1e-9);
        double r = a - whole;
        int[][] cand = {{0, 1}, {1, 8}, {1, 4}, {1, 3}, {3, 8},
                        {1, 2}, {5, 8}, {2, 3}, {3, 4}, {7, 8}, {1, 1}};
        double best = 9;
        int bn = 0, bd = 1;
        for (int[] f : cand) {
            double diff = Math.abs(r - (double) f[0] / f[1]);
            if (diff < best) { best = diff; bn = f[0]; bd = f[1]; }
        }
        if (best > 0.02 + 1e-9) return null;
        if (bn == bd) { whole++; bn = 0; }
        StringBuilder sb = new StringBuilder(sign);
        if (whole > 0) sb.append(whole);
        if (bn > 0) {
            if (whole > 0) sb.append(' ');
            sb.append(bn).append('/').append(bd);
        } else if (whole == 0) {
            sb.append('0');
        }
        return sb.toString();
    }

    private static long gcd(long a, long b) {
        while (b != 0) { long t = a % b; a = b; b = t; }
        return a == 0 ? 1 : a;
    }
}
