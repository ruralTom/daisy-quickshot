package com.daisy.quickshot;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Set;
import java.util.LinkedHashSet;

/** Everything adjustable lives here. Applies live; the panel rebuilds itself. */
public class SettingsActivity extends Activity {

    /** Deep-link target: section label, e.g. "UNITS" or "FLOATING". */
    public static final String EXTRA_FOCUS = "focus";

    private Prefs prefs;
    private Themes theme;
    private LinearLayout content;
    private ScrollView scroller;
    /** Header bits that need repainting when the accent changes. */
    private TextView headTitle, headDone;
    /** Section id from EXTRA_FOCUS, scrolled to once the layout lands. */
    private String focusWant;
    private View focusTarget;
    /** Units list container: rebuilt on its own so the page never jumps to top. */
    private LinearLayout unitsBox;
    /** Which category sections are expanded. Collapsed keeps the menu short. */
    private final Set<String> openCats = new LinkedHashSet<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        theme = Themes.resolve(prefs);
        focusWant = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_FOCUS);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0609);

        // targetSdk 36 hands every window an edge-to-edge canvas, so without
        // this the header - and the DONE button in it - sat under the status
        // bar. Same rule as MainActivity: keep the chrome inside the real safe
        // area instead of hiding the bar.
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets sb = ins.getInsets(
                    android.view.WindowInsets.Type.statusBars()
                            | android.view.WindowInsets.Type.displayCutout());
            android.graphics.Insets nb = ins.getInsets(
                    android.view.WindowInsets.Type.navigationBars());
            v.setPadding(sb.left, sb.top, sb.right, nb.bottom);
            return ins;
        });

        LinearLayout col = Ui.col(this);

        // header
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Ui.pad(head, this, 16, 14, 16, 8);

        TextView title = Ui.label(this, "SETTINGS", 15f, theme.accent);
        headTitle = title;
        title.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        title.setLetterSpacing(0.18f);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        head.addView(title, Ui.weighted(0, 34, 1f, this, 0, 0, 0, 0));

        TextView done = Ui.label(this, "DONE", 11f, theme.accent);
        headDone = done;
        done.setBackground(Ui.ripple(this, accent(0.13f), Ui.dp(this, 8), accent(0.27f)));
        done.setPadding((int) Ui.dp(this, 14), 0, (int) Ui.dp(this, 14), 0);
        done.setOnClickListener(v -> finish());
        head.addView(done, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(this, 34)));
        col.addView(head);

        scroller = new ScrollView(this);
        content = Ui.col(this);
        Ui.pad(content, this, 12, 4, 12, 24);
        scroller.addView(content);
        col.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        buildSections();

        if (focusWant != null && focusTarget != null) {
            final View target = focusTarget;
            scroller.post(() -> scroller.smoothScrollTo(0, Math.max(0,
                    target.getTop() - (int) Ui.dp(this, 10))));
        }
    }

    private void buildSections() {
        content.removeAllViews();

        section("READOUT");

        for (final Themes t : Themes.all()) {
            row(t.name, prefs.style() == t.id, () -> {
                prefs.style(t.id);
                theme = t;
                applyTheme();
                broadcastRefresh();
                rebuild();
            });
        }

        row("Custom colour  " + hex(prefs.vfdColor()), prefs.style() == Prefs.STYLE_CUSTOM,
                this::showColorPicker);

        section("DISPLAY");

        chips("Calculator significant digits", new String[] { "6", "8", "10" },
                new int[] { 6, 8, 10 }, prefs.sigDigits(),
                value -> { prefs.sigDigits(value); broadcastRefresh(); rebuildSoft(); });

        chips("Conversion decimal places", new String[] { "2", "3", "4", "5", "6" },
                new int[] { 2, 3, 4, 5, 6 }, prefs.convDecimals(),
                value -> { prefs.convDecimals(value); broadcastRefresh(); rebuildSoft(); });

        TextView decNote = Ui.label(this,
                "Conversions only \u2014 the calculator keeps its own precision. "
                        + "Trailing zeros are dropped and the last digit is rounded.",
                11f, 0xFF8A7C90);
        decNote.setGravity(Gravity.START);
        Ui.pad(decNote, this, 12, 0, 12, 8);
        content.addView(decNote);

        toggleRow("Engineering notation", "Forces exponents in 3s (1.5e6, 2.2e-3)",
                prefs.eng(), on -> { prefs.eng(on); broadcastRefresh(); });

        chips("Fraction denominator", new String[] { "OFF", "1/8", "1/16", "1/32", "1/64" },
                new int[] { 0, 8, 16, 32, 64 }, prefs.fracInches(),
                value -> { prefs.fracInches(value); broadcastRefresh(); rebuildSoft(); });

        TextView fracNote = Ui.label(this,
                "Used by the fractional inches and feet entries in the unit list: "
                        + "10 3/8\", 3' 2 3/16\". Pick the decimal entries there for plain numbers.",
                11f, 0xFF8A7C90);
        fracNote.setGravity(Gravity.START);
        Ui.pad(fracNote, this, 12, 0, 12, 8);
        content.addView(fracNote);

        section("ENTRY");

        toggleRow("Show the number pad",
                "Off = the system keyboard types into the display instead",
                prefs.keypad(), on -> { prefs.keypad(on); broadcastRefresh(); rebuild(); });

        chips("Live formula", new String[] { "HIDE", "ABOVE", "BELOW" },
                new int[] { 0, 1, 2 }, prefs.formula(),
                value -> { prefs.formula(value); broadcastRefresh(); });

        section("FLOATING");

        toggleRow("Pinned by default", "Panel stays put when you switch apps",
                prefs.pinned(), on -> { prefs.pinned(on); broadcastRefresh(); });

        toggleRow("Show the dot", "Draggable launcher; throw it to the bottom to dismiss",
                prefs.dotEnabled(), on -> { prefs.dotEnabled(on); broadcastRefresh(); });

        toggleRow("Show the tape", "Last three results under the display",
                prefs.showTape(), on -> { prefs.showTape(on); broadcastRefresh(); });

        seekRow();

        section("ACCESS");

        actionRow("Allow display over other apps",
                Settings.canDrawOverlays(this) ? "Granted" : "Not granted \u2014 tap to fix",
                () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));

        actionRow("Quick Settings tile",
                "Add \"Quick Shot\" in the pull-down edit menu",
                () -> toast("Open the shade, tap edit, drag Quick Shot in"));

        chips("Tile opens", new String[] { "FLOATING", "FULL SCREEN" },
                new int[] { 1, 0 }, prefs.tileFloat() ? 1 : 0,
                value -> { prefs.tileFloat(value == 1); rebuildSoft(); });

        TextView tileNote = Ui.label(this,
                "The app icon always opens the full window. This only changes the tile.",
                11f, 0xFF8A7C90);
        tileNote.setGravity(Gravity.START);
        Ui.pad(tileNote, this, 12, 0, 12, 8);
        content.addView(tileNote);

        section("UNITS");

        TextView note = Ui.label(this,
                "Tap a category to open it. The tick hides it from the converter, "
                        + "the arrows reorder it \u2014 both stay on the folded row.",
                11f, 0xFF8A7C90);
        note.setGravity(Gravity.START);
        Ui.pad(note, this, 4, 0, 4, 8);
        content.addView(note);

        unitsBox = Ui.col(this);
        content.addView(unitsBox);
        fillUnits();

        section("UPDATES");

        final String checked = prefs.updateCheckedAt() <= 0 ? "never"
                : android.text.format.DateFormat.getMediumDateFormat(this)
                        .format(new java.util.Date(prefs.updateCheckedAt()));
        String latest = prefs.updateLatest();
        String state = "This build is " + BuildInfo.NAME + ". Last checked " + checked + ".";
        if (!latest.isEmpty() && Update.compare(latest, BuildInfo.NAME) > 0) {
            state = "This build is " + BuildInfo.NAME + " \u2014 " + latest + " is available.";
        }
        actionRow("Check for updates now", state, () -> {
            actionRowBusy(true);
            Update.check(this, info -> {
                actionRowBusy(false);
                if (info == null) {
                    toast("Couldn't reach GitHub \u2014 will try again tomorrow");
                } else if (info.newer()) {
                    toast(info.name + " is available");
                } else {
                    toast("Up to date (" + BuildInfo.NAME + ")");
                }
                rebuild();
            });
        });

        section("RESET");

        actionRow("Restore default unit list", "Puts every category back to factory picks", () -> {
            for (Units.Cat c : Units.CATS) prefs.enabledUnits(c.id, null);
            broadcastRefresh();
            rebuild();
            toast("Units restored");
        });
    }

    private static String hex(int c) {
        return String.format("#%06X", c & 0x00FFFFFF);
    }

    /** Hue / saturation / brightness, because "whatever wild ass colour" is the spec. */
    private void showColorPicker() {
        final float[] hsv = new float[3];
        Color.colorToHSV(prefs.vfdColor(), hsv);

        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.round(0xFF140D13, Ui.dp(this, 18), accent(0.20f), Ui.dp(this, 1)));
        Ui.pad(card, this, 14, 14, 14, 10);

        TextView head = Ui.label(this, "VFD COLOUR", 10f, theme.accent);
        head.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        head.setLetterSpacing(0.12f);
        head.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        card.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(this, 22)));

        final View swatch = new View(this);
        final TextView hexLabel = Ui.label(this, "", 12f, 0xFFC9BCCF);
        hexLabel.setTypeface(Typeface.MONOSPACE);
        hexLabel.setGravity(Gravity.CENTER);

        final Runnable paint = new Runnable() {
            @Override public void run() {
                int c = Color.HSVToColor(hsv);
                GradientDrawable g = Ui.round(c, Ui.dp(SettingsActivity.this, 12), 0x44FFFFFF,
                        Ui.dp(SettingsActivity.this, 1));
                swatch.setBackground(g);
                hexLabel.setText(hex(c));
            }
        };

        LinearLayout swRow = Ui.row(this);
        swRow.addView(swatch, new LinearLayout.LayoutParams(0, (int) Ui.dp(this, 54), 1f));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                (int) Ui.dp(this, 92), (int) Ui.dp(this, 54));
        hlp.setMargins((int) Ui.dp(this, 10), 0, 0, 0);
        swRow.addView(hexLabel, hlp);
        card.addView(swRow);

        card.addView(hsvBar("HUE", 0, 360, Math.round(hsv[0]),
                v -> { hsv[0] = v; paint.run(); }));
        card.addView(hsvBar("SATURATION", 0, 100, Math.round(hsv[1] * 100),
                v -> { hsv[1] = v / 100f; paint.run(); }));
        card.addView(hsvBar("BRIGHTNESS", 0, 100, Math.round(hsv[2] * 100),
                v -> { hsv[2] = v / 100f; paint.run(); }));

        paint.run();

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(card);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        LinearLayout btns = Ui.row(this);
        TextView cancel = Ui.label(this, "CANCEL", 11f, 0xFF8A7C90);
        cancel.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        cancel.setBackground(Ui.ripple(this, 0x00000000, Ui.dp(this, 9), 0x33FFFFFF));
        cancel.setOnClickListener(v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, (int) Ui.dp(this, 40), 1f);
        clp.setMargins(0, (int) Ui.dp(this, 8), (int) Ui.dp(this, 4), 0);
        btns.addView(cancel, clp);

        TextView use = Ui.label(this, "USE COLOUR", 11f, 0xFFFFFFFF);
        use.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        use.setBackground(Ui.ripple(this, theme.accent, Ui.dp(this, 9),
                Themes.alpha(0xFFFFFFFF, 0.40f)));
        use.setOnClickListener(v -> {
            prefs.vfdColor(Color.HSVToColor(hsv));
            prefs.style(Prefs.STYLE_CUSTOM);
            theme = Themes.resolve(prefs);
            applyTheme();
            broadcastRefresh();
            dlg.dismiss();
            rebuild();
        });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, (int) Ui.dp(this, 40), 1f);
        ulp.setMargins((int) Ui.dp(this, 4), (int) Ui.dp(this, 8), 0, 0);
        btns.addView(use, ulp);
        card.addView(btns);

        dlg.show();
    }

    interface FloatAction { void run(float v); }

    private LinearLayout hsvBar(String name, final int min, int max, int value,
                                final FloatAction a) {
        LinearLayout r = Ui.col(this);
        Ui.pad(r, this, 0, 8, 0, 0);

        TextView t = Ui.label(this, name, 10f, 0xFF8A7C90);
        t.setGravity(Gravity.START);
        t.setLetterSpacing(0.10f);
        r.addView(t);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, value - min));
        sb.setProgressTintList(ColorStateList.valueOf(accent()));
        sb.setThumbTintList(ColorStateList.valueOf(accent()));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                a.run(min + progress);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        r.addView(sb, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(this, 34)));
        return r;
    }

    private void rebuildSoft() { /* nothing: prefs are read on next panel draw */ }

    /** The live accent for this page — everything pink below was hardcoded. */
    private int accent() { return theme.accent; }
    private int accent(float alpha) { return Themes.alpha(theme.accent, alpha); }

    /** Repaint the chrome that is built before/independently of the sections. */
    private void applyTheme() {
        if (headTitle != null) headTitle.setTextColor(theme.accent);
        if (headDone != null) {
            headDone.setTextColor(theme.accent);
            headDone.setBackground(Ui.ripple(this, accent(0.13f), Ui.dp(this, 8), accent(0.27f)));
        }
    }

    // ------------------------------------------------------------- widgets

    private void section(String label) {
        TextView t = Ui.label(this, label, 10f, theme.accent);
        t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        t.setLetterSpacing(0.20f);
        t.setGravity(Gravity.START);
        Ui.pad(t, this, 4, 18, 4, 6);
        content.addView(t);
        if (label.equals(focusWant)
                || ("SECTIONS".equals(focusWant) && "UNITS".equals(label))) focusTarget = t;
    }

    private void headerRow(String label) {
        TextView t = Ui.label(this, label.toUpperCase(), 9.5f, 0xFF7F6E86);
        t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        t.setLetterSpacing(0.12f);
        t.setGravity(Gravity.START);
        Ui.pad(t, this, 10, 10, 10, 2);
        content.addView(t);
    }

    interface Action { void run(); }

    private void row(String label, boolean selected, final Action a) {
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(Ui.ripple(this, 0x00000000, Ui.dp(this, 10), accent(0.20f)));
        Ui.pad(r, this, 12, 0, 12, 0);

        TextView dot = Ui.label(this, selected ? "\u25C9" : "\u25CB", 13f,
                selected ? theme.accent : 0xFF5A4B60);
        r.addView(dot, new LinearLayout.LayoutParams(
                (int) Ui.dp(this, 24), ViewGroup.LayoutParams.MATCH_PARENT));

        TextView t = Ui.label(this, label, 14f, selected ? 0xFFFFFFFF : 0xFFC9BCCF);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        r.addView(t, Ui.weighted(0, -1, 1f, this, 0, 0, 0, 0));

        r.setOnClickListener(v -> a.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(this, 42));
        lp.setMargins(0, 2, 0, 2);
        content.addView(r, lp);
    }

    private void toggleRow(String label, String sub, boolean value, final BoolAction a) {
        LinearLayout r = Ui.col(this);
        r.setBackground(Ui.ripple(this, 0x00000000, Ui.dp(this, 10), accent(0.20f)));
        Ui.pad(r, this, 12, 8, 12, 8);

        LinearLayout top = Ui.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.label(this, label, 14f, 0xFFFFFFFF);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        top.addView(t, Ui.weighted(0, -1, 1f, this, 0, 0, 0, 0));

        Switch sw = new Switch(this);
        sw.setChecked(value);
        sw.setThumbTintList(ColorStateList.valueOf(value ? accent() : 0xFF6B5A70));
        sw.setTrackTintList(ColorStateList.valueOf(accent(0.20f)));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            // Light up on the way on, go grey on the way off — otherwise the
            // thumb keeps whatever tint it was built with.
            sw.setThumbTintList(ColorStateList.valueOf(isChecked ? accent() : 0xFF6B5A70));
            sw.setTrackTintList(ColorStateList.valueOf(
                    isChecked ? accent(0.33f) : 0x226B5A70));
            a.run(isChecked);
        });
        top.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(this, 30)));
        r.addView(top);

        if (sub != null) {
            TextView s = Ui.label(this, sub, 11f, 0xFF8A7C90);
            s.setGravity(Gravity.START);
            Ui.pad(s, this, 0, 2, 0, 0);
            r.addView(s);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 2, 0, 2);
        content.addView(r, lp);
    }

    interface BoolAction { void run(boolean v); }

    private void chips(String label, String[] labels, final int[] values, int current,
                       final IntAction a) {
        TextView head = Ui.label(this, label, 12f, 0xFFC9BCCF);
        head.setGravity(Gravity.START);
        Ui.pad(head, this, 12, 10, 12, 4);
        content.addView(head);

        LinearLayout r = Ui.row(this);
        Ui.pad(r, this, 12, 0, 12, 6);
        for (int i = 0; i < labels.length; i++) {
            final int value = values[i];
            boolean sel = current == value;
            TextView t = Ui.label(this, labels[i], 13f, sel ? 0xFFFFFFFF : 0xFFC9BCCF);
            t.setBackground(Ui.round(sel ? accent() : 0xFF1E1420, Ui.dp(this, 8), 0, 0));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) Ui.dp(this, 34), 1f);
            lp.setMargins(0, 0, 6, 0);
            t.setLayoutParams(lp);
            t.setOnClickListener(v -> { a.run(value); rebuild(); });
            r.addView(t);
        }
        content.addView(r);
    }

    interface IntAction { void run(int v); }

    private void seekRow() {
        LinearLayout r = Ui.col(this);
        Ui.pad(r, this, 12, 10, 12, 10);

        TextView t = Ui.label(this, "Panel width \u2014 " + prefs.widthPct() + "%", 13f, 0xFFFFFFFF);
        t.setGravity(Gravity.START);
        r.addView(t);

        SeekBar sb = new SeekBar(this);
        sb.setMax(60);
        sb.setProgress(Math.max(0, prefs.widthPct() - 30));
        sb.setProgressTintList(ColorStateList.valueOf(accent()));
        sb.setThumbTintList(ColorStateList.valueOf(accent()));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int pct = 30 + progress;
                t.setText("Panel width \u2014 " + pct + "%");
                prefs.widthPct(pct);
                prefs.panelSize(0, 0);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { broadcastRefresh(); }
        });
        r.addView(sb, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(this, 40)));
        content.addView(r);
    }

    private void actionRow(String label, String sub, final Action a) {
        LinearLayout r = Ui.col(this);
        r.setBackground(Ui.ripple(this, 0x00000000, Ui.dp(this, 10), accent(0.20f)));
        Ui.pad(r, this, 12, 10, 12, 10);

        TextView t = Ui.label(this, label, 13f, 0xFFFFFFFF);
        t.setGravity(Gravity.START);
        r.addView(t);

        TextView s = Ui.label(this, sub, 11f, 0xFF8A7C90);
        s.setGravity(Gravity.START);
        Ui.pad(s, this, 0, 2, 0, 0);
        r.addView(s);

        r.setOnClickListener(v -> a.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 2, 0, 2);
        content.addView(r, lp);
    }

    /** Rebuild the whole units list in place; scroll position is untouched. */
    private void fillUnits() {
        if (unitsBox == null) return;
        unitsBox.removeAllViews();
        for (final Units.Cat c : Units.allOrdered(prefs)) {
            unitsBox.addView(catHeader(c));
            if (!openCats.contains(c.id)) continue;
            final Set<String> on = Units.enabled(prefs, c);
            for (final Units.U u : c.units) unitsBox.addView(unitRow(c, u, on.contains(u.id)));
        }
    }

    /**
     * Folded category row: caret, name, reorder arrows and the show/hide tick all
     * live here, so every option stays reachable while the units stay folded away.
     */
    private View catHeader(final Units.Cat c) {
        final boolean open = openCats.contains(c.id);
        final boolean hidden = Units.isHidden(prefs, c);

        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        Ui.pad(r, this, 8, 0, 4, 0);
        r.setBackground(Ui.ripple(this, 0x00000000, Ui.dp(this, 8), accent(0.20f)));

        TextView caret = Ui.label(this, open ? "\u25BE" : "\u25B8", 12f, accent());
        caret.setGravity(Gravity.CENTER);
        r.addView(caret, new LinearLayout.LayoutParams((int) Ui.dp(this, 22),
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView name = Ui.label(this, c.name.toUpperCase(), 12.5f,
                hidden ? 0xFF6B5A70 : 0xFFFFFFFF);
        name.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        name.setLetterSpacing(0.08f);
        name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        r.addView(name, Ui.weighted(0, -1, 1f, this, 0, 0, 0, 0));

        r.addView(arrow("\u25B2", () -> { Units.move(prefs, c, -1); afterUnitsChanged(); }));
        r.addView(arrow("\u25BC", () -> { Units.move(prefs, c, 1); afterUnitsChanged(); }));

        CheckBox shown = new CheckBox(this);
        shown.setChecked(!hidden);
        shown.setButtonTintList(new ColorStateList(
                new int[][] { { android.R.attr.state_checked }, {} },
                new int[] { accent(), 0xFF5A4B60 }));
        shown.setOnCheckedChangeListener((buttonView, isChecked) -> {
            boolean wantHidden = !isChecked;
            if (wantHidden == Units.isHidden(prefs, c)) return;
            Units.setHidden(prefs, c, wantHidden);
            if (Units.isHidden(prefs, c) != wantHidden) {
                buttonView.setChecked(true); // refused: last visible category
                toast("Keep at least one category");
                return;
            }
            broadcastRefresh();
            afterUnitsChanged();
        });
        r.addView(shown, new LinearLayout.LayoutParams(
                (int) Ui.dp(this, 34), (int) Ui.dp(this, 34)));

        View.OnClickListener fold = v -> {
            if (openCats.contains(c.id)) openCats.remove(c.id);
            else openCats.add(c.id);
            fillUnits();
        };
        caret.setOnClickListener(fold);
        name.setOnClickListener(fold);
        r.setOnClickListener(fold);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(this, 46));
        r.setLayoutParams(lp);
        return r;
    }

    private void afterUnitsChanged() {
        broadcastRefresh();
        fillUnits();
    }

    private View unitRow(final Units.Cat c, final Units.U u, boolean checked) {
        LinearLayout r = Ui.row(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        Ui.pad(r, this, 34, 0, 12, 0);

        CheckBox cb = new CheckBox(this);
        cb.setChecked(checked);
        cb.setButtonTintList(new ColorStateList(
                new int[][] { { android.R.attr.state_checked }, {} },
                new int[] { accent(), 0xFF5A4B60 }));
        cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Set<String> set = Units.enabled(prefs, c);
            if (isChecked) set.add(u.id); else set.remove(u.id);
            if (set.isEmpty()) {
                // never leave a category empty
                buttonView.setChecked(true);
                toast("Keep at least one unit here");
                return;
            }
            Units.setEnabled(prefs, c, set);
            broadcastRefresh();
        });
        r.addView(cb, new LinearLayout.LayoutParams(
                (int) Ui.dp(this, 38), (int) Ui.dp(this, 38)));

        TextView sym = Ui.label(this, u.sym, 13f, 0xFFFFFFFF);
        sym.setTypeface(Typeface.MONOSPACE);
        sym.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        r.addView(sym, Ui.weighted(70, -1, 0f, this, 0, 0, 0, 0));

        TextView name = Ui.label(this, u.name, 11.5f, 0xFF8A7C90);
        name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        r.addView(name, Ui.weighted(0, -1, 1f, this, 0, 0, 0, 0));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(this, 38));
        r.setLayoutParams(lp);
        return r;
    }

    /** Rebuild the page in place and stay where the user was scrolled. */
    private void rebuild() {
        int y = scroller == null ? 0 : scroller.getScrollY();
        buildSections();
        if (scroller != null) scroller.post(() -> scroller.scrollTo(0, y));
    }

    private TextView arrow(String glyph, final Action a) {
        TextView t = Ui.label(this, glyph, 10f, accent());
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.ripple(this, 0x00000000, Ui.dp(this, 7), accent(0.20f)));
        t.setOnClickListener(v -> a.run());
        t.setLayoutParams(new LinearLayout.LayoutParams(
                (int) Ui.dp(this, 34), (int) Ui.dp(this, 32)));
        return t;
    }

    private void broadcastRefresh() {
        sendBroadcast(new Intent(OverlayService.ACTION_REFRESH)
                .setPackage(getPackageName()));
    }

    private boolean busy;

    private void actionRowBusy(boolean on) {
        busy = on;
        if (on) toast("Checking\u2026");
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
