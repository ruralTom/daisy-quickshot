package com.daisy.quickshot;

import android.content.Context;
import android.content.SharedPreferences;

/** Tiny preference store. No AndroidX, no DataStore. */
public final class Prefs {
    public static final int STYLE_PINK_VFD = 0;
    public static final int STYLE_CYAN_VFD = 1;
    public static final int STYLE_RED_LCD  = 2;
    public static final int STYLE_GREEN_LCD= 3;
    public static final int STYLE_PLAIN    = 4;
    public static final int STYLE_CUSTOM   = 5;

    private static final String FILE = "quickshot";
    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public int style()        { return sp.getInt("style", STYLE_PINK_VFD); }
    public void style(int v)  { sp.edit().putInt("style", v).apply(); }

    /** Colour for the custom VFD palette. */
    public int vfdColor()        { return sp.getInt("vfdColor", 0xFFFF4E9E); }
    public void vfdColor(int v)  { sp.edit().putInt("vfdColor", v).apply(); }

    // ---- update check -----------------------------------------------------
    public long updateCheckedAt()          { return sp.getLong("upd_at", 0L); }
    public void updateCheckedAt(long v)    { sp.edit().putLong("upd_at", v).apply(); }

    /** Last version GitHub told us about, so the banner can show without a refetch. */
    public String updateLatest()           { return sp.getString("upd_name", ""); }
    public String updateApk()              { return sp.getString("upd_apk", ""); }
    public String updatePage()             { return sp.getString("upd_page", ""); }

    public void updateLatest(String name, String apk, String page) {
        sp.edit().putString("upd_name", name)
                .putString("upd_apk", apk)
                .putString("upd_page", page).apply();
    }

    /** Version the user said "later" to; the banner stays quiet until a newer one ships. */
    public String updateSkipped()          { return sp.getString("upd_skip", ""); }
    public void updateSkipped(String v)    { sp.edit().putString("upd_skip", v).apply(); }

    public int sigDigits()      { return sp.getInt("sig", 10); }
    public void sigDigits(int v) { sp.edit().putInt("sig", v).apply(); }

    /** Decimal places on conversion output. The calculator keeps its own budget. */
    public int convDecimals()      { return sp.getInt("convdec", 4); }
    public void convDecimals(int v) { sp.edit().putInt("convdec", v).apply(); }

    public boolean eng()        { return sp.getBoolean("eng", false); }
    public void eng(boolean v)  { sp.edit().putBoolean("eng", v).apply(); }

    /** Pinned = stays on screen across app switches. */
    public boolean pinned()       { return sp.getBoolean("pinned", true); }
    public void pinned(boolean v) { sp.edit().putBoolean("pinned", v).apply(); }

    public boolean dotEnabled()       { return sp.getBoolean("dot", true); }
    public void dotEnabled(boolean v) { sp.edit().putBoolean("dot", v).apply(); }

    public boolean showTape()       { return sp.getBoolean("tape", true); }
    public void showTape(boolean v) { sp.edit().putBoolean("tape", v).apply(); }

    /** Show the on-screen keypad. Off = use the system keyboard instead. */
    public boolean keypad()       { return sp.getBoolean("keypad", true); }
    public void keypad(boolean v) { sp.edit().putBoolean("keypad", v).apply(); }

    /** What the Quick Settings tile opens: true = floating panel, false = full app. */
    public boolean tileFloat()       { return sp.getBoolean("tilefloat", true); }
    public void tileFloat(boolean v) { sp.edit().putBoolean("tilefloat", v).apply(); }

    /**
     * Fractional inches on length results: 0 = decimal as usual, otherwise
     * the denominator to round to (2, 4, 8, 16, 32, 64).
     */
    public int fracInches()      { return sp.getInt("fracin", 16); }
    public void fracInches(int v) { sp.edit().putInt("fracin", v).apply(); }

    /** Which half of the panel was last in use: "CALC" or "CONV". */
    public String lastMode()       { return sp.getString("mode", "CALC"); }
    public void lastMode(String v) { sp.edit().putString("mode", v).apply(); }

    /** Where the live formula sits: 0 hidden, 1 above the readout, 2 below. */
    public int formula()       { return sp.getInt("formula", 1); }
    public void formula(int v) { sp.edit().putInt("formula", v).apply(); }

    /** Converter category order / visibility. Empty = factory order, nothing hidden. */
    public String catOrder()           { return sp.getString("catOrder", ""); }
    public void catOrder(String v)     { sp.edit().putString("catOrder", v).apply(); }
    public String catHidden()          { return sp.getString("catHidden", ""); }
    public void catHidden(String v)    { sp.edit().putString("catHidden", v).apply(); }

    /** Panel width as a percentage of screen width. */
    public int widthPct()       { return sp.getInt("wpct", 92); }
    public void widthPct(int v) { sp.edit().putInt("wpct", v).apply(); }

    /** Last used converter category + units. */
    public String cat()          { return sp.getString("cat", "LENGTH"); }
    public void cat(String v)    { sp.edit().putString("cat", v).apply(); }
    public String unitA()        { return sp.getString("ua", "m"); }
    public void unitA(String v)  { sp.edit().putString("ua", v).apply(); }
    public String unitB()        { return sp.getString("ub", "ft"); }
    public void unitB(String v)  { sp.edit().putString("ub", v).apply(); }

    /** Numeric tape, newest first, '|' separated. */
    public String tape()          { return sp.getString("tapel", ""); }
    public void tape(String v)    { sp.edit().putString("tapel", v).apply(); }


    /** CSV (unit-separator) list of enabled unit ids for a category. null = defaults. */
    public String enabledUnits(String cat) { return sp.getString("ue_" + cat, null); }
    public void enabledUnits(String cat, String csv) { sp.edit().putString("ue_" + cat, csv).apply(); }

    /**
     * One-shot upgrade flag: lists written before the fractional/decimal split
     * stored bare symbols, so "in" can't tell the two variants apart.
     */
    public boolean unitsMigrated()      { return sp.getBoolean("uev2", false); }
    public void unitsMigrated(boolean v) { sp.edit().putBoolean("uev2", v).apply(); }

    /**
     * One-shot flag for units added after a list was saved. A saved list never
     * held them, so they would otherwise stay invisible forever.
     */
    public boolean spoonsAdded()      { return sp.getBoolean("uev3", false); }
    public void spoonsAdded(boolean v) { sp.edit().putBoolean("uev3", v).apply(); }

    public void pushTape(String display) {
        String[] cur = tape().isEmpty() ? new String[0] : tape().split("\\|");
        StringBuilder sb = new StringBuilder();
        int n = 0;
        sb.append(display);
        n = 1;
        for (String s : cur) {
            if (n >= 3) break;
            if (s.equals(display)) continue;
            sb.append('|').append(s);
            n++;
        }
        tape(sb.toString());
    }

    public String[] tapeItems() {
        String t = tape();
        if (t.isEmpty()) return new String[0];
        return t.split("\\|");
    }

    /** Remember the window geometry of the floating panel. */
    public int panelX()        { return sp.getInt("px", -1); }
    public int panelY()        { return sp.getInt("py", 120); }
    public void panelPos(int x, int y) { sp.edit().putInt("px", x).putInt("py", y).apply(); }
    public int panelW()        { return sp.getInt("pw", 0); }
    public int panelH()        { return sp.getInt("ph", 0); }
    public void panelSize(int w, int h) { sp.edit().putInt("pw", w).putInt("ph", h).apply(); }
    public int dotX()          { return sp.getInt("dx", -1); }
    public int dotY()          { return sp.getInt("dy", 400); }
    public void dotPos(int x, int y) { sp.edit().putInt("dx", x).putInt("dy", y).apply(); }
}
