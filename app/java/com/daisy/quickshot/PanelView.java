package com.daisy.quickshot;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The whole calculator + converter UI, as one self-contained view.
 * Used identically by the app window and by the floating overlay.
 */
public class PanelView extends FrameLayout {

    public interface Host {
        void onClosePanel();
        void onMinimizePanel();
        /** focus may be null, or a settings section id like "UNITS". */
        void onOpenSettings(String focus);
        void onResizeBy(int dw, int dh);
        void onMovePanel(int dx, int dy);
        /** True = let the panel take input focus and show the keyboard. */
        void onIme(boolean want);
        boolean isFloating();
    }

    private static final String MODE_CALC = "CALC";
    private static final String MODE_CONV = "CONV";

    private final Prefs prefs;
    private Themes theme;
    private final Host host;
    private final CalcEngine engine = new CalcEngine();

    private FrameLayout cardRoot;
    private LinearLayout cardInner;
    private SegView display;
    private TextView formulaText;
    private TextView unitLabel;
    private TextView tapeScroller;
    private TextView modeBtn, catBtn;
    private LinearLayout keypadBox, convBox;
    private TextView fromField, toField, fromChip, toChip;
    private FrameLayout sheetLayer;
    private android.widget.EditText typed;
    private String typedSync = "";
    private boolean typedSyncing = false;
    private View typedRow;
    private LinearLayout dispRow;

    static final boolean DBG = false;
    private String mode = MODE_CALC;
    private boolean justEvaluated = false;
    private String lastAnswer = "";

    private Units.Cat cat;
    private Units.U unitA, unitB;
    private String convInput = "";
    /** convResult() chose the fractional-inch form; the unit label is then redundant. */
    private boolean fracShown = false;

    private final float shadowInset;
    private final float cardRadius;

    public PanelView(Context c, Host host) {
        super(c);
        this.host = host;
        this.prefs = new Prefs(c);
        this.theme = Themes.resolve(prefs);
        this.shadowInset = Ui.dp(c, 13);
        this.cardRadius = Ui.dp(c, 20);
        this.cat = Units.cat(prefs.cat());
        this.unitA = Units.pick(prefs, cat, prefs.unitA());
        this.unitB = Units.pick(prefs, cat, prefs.unitB());
        // Come back on whichever half was last on screen — the dot shouldn't
        // dump you into the calculator when you were converting.
        this.mode = MODE_CONV.equals(prefs.lastMode()) ? MODE_CONV : MODE_CALC;
        setWillNotDraw(false);
        build();
    }

    private int lastRowH = -1;

    /**
     * The readout answers to the panel height, but only a little: 56–88 dp.
     * Anything weight-based turned it into a giant well on tall panels and
     * stretched the digit segments with it.
     */
    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        // From/to digits are monospace in a fixed-height box: scale them with
        // the panel so a wide window doesn't leave tiny numbers in a big frame.
        if (fromField != null && toField != null && w > 0) {
            float size = Math.max(Ui.dp(getContext(), 13),
                    Math.min(w * 0.075f, Ui.dp(getContext(), 26)));
            fromField.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
            toField.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
        }
        if (dispRow == null || h <= 0) return;
        // No small ceiling any more: on a tall panel the readout is allowed to
        // grow with it, and SegView sizes the segments off the row height.
        int target = Math.round(Math.max(Ui.dp(getContext(), 42),
                Math.min(h * 0.105f, Ui.dp(getContext(), 118))));
        if (Math.abs(target - lastRowH) < 3) return;
        lastRowH = target;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) dispRow.getLayoutParams();
        if (lp != null) {
            lp.height = target;
            dispRow.setLayoutParams(lp);
        }
        if (DBG) postDelayed(() -> {
            if (display == null) return;
            android.util.Log.i("QS", "panel " + getWidth() + "x" + getHeight()
                    + " row=" + (dispRow == null ? -1 : dispRow.getHeight())
                    + " disp=" + display.getWidth() + "x" + display.getHeight()
                    + " kp=" + (keypadBox == null ? -1 : keypadBox.getHeight())
                    + " padOn=" + prefs.keypad());
        }, 250);
    }

    // ------------------------------------------------------------------ build

    private void build() {
        removeAllViews();
        Context c = getContext();

        cardRoot = new FrameLayout(c);
        LayoutParams rootLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        int si = (int) shadowInset;
        rootLp.setMargins(si, si, si, si);

        cardInner = Ui.col(c);
        cardInner.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = Ui.round(theme.card, cardRadius, theme.cardEdge, Ui.dp(c, 1));
        cardInner.setBackground(bg);
        Ui.pad(cardInner, c, 12, 8, 12, 12);
        // Tapping dead space re-summons the system keyboard if it was dismissed.
        cardInner.setOnClickListener(v -> openIme());
        cardRoot.addView(cardInner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        addView(cardRoot, rootLp);

        cardInner.addView(headerRow(c));

        // ---- one toolbar: mode toggle | tape | category ----
        cardInner.addView(toolbarRow(c));

        // ---- formula (above the readout) ----
        formulaText = Ui.label(c, "", 11f, theme.textDim);
        formulaText.setTypeface(Typeface.MONOSPACE);
        formulaText.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        formulaText.setSingleLine(true);
        formulaText.setEllipsize(TextUtils.TruncateAt.START);
        Ui.pad(formulaText, c, 4, 0, 4, 0);
        if (prefs.formula() == 1) {
            cardInner.addView(formulaText, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 16)));
        }

        // ---- readout: number in the outline, unit riding outside it ----
        dispRow = Ui.row(c);
        dispRow.setGravity(Gravity.CENTER_VERTICAL);
        // A weighted readout grew into a giant well whenever the panel got tall,
        // which also stretched every digit's vertical segments. Fixed height,
        // nudged with the panel in onSizeChanged between 56 and 88 dp.
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(Ui.dp(c, 76)));
        dlp.setMargins(0, (int) Ui.dp(c, 4), 0, (int) Ui.dp(c, 6));
        cardInner.addView(dispRow, dlp);

        FrameLayout well = new FrameLayout(c);
        GradientDrawable wellBg = Ui.round(theme.displayBg, Ui.dp(c, 12),
                Themes.alpha(theme.segOff == 0 ? theme.cardEdge : theme.segOff, 0.55f),
                Ui.dp(c, 1));
        well.setBackground(wellBg);
        dispRow.addView(well, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        display = new SegView(c);
        display.setTheme(theme);
        well.addView(display, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        unitLabel = Ui.label(c, "", 12f, theme.accent);
        unitLabel.setTypeface(Typeface.MONOSPACE);
        unitLabel.setGravity(Gravity.CENTER);
        unitLabel.setSingleLine(true);
        unitLabel.setMaxWidth((int) Ui.dp(c, 92));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.setMargins((int) Ui.dp(c, 6), 0, 0, 0);
        dispRow.addView(unitLabel, ulp);

        final View.OnClickListener copy = v -> { openIme(); copyDisplay(false); };
        final View.OnLongClickListener copyNum = v -> { copyDisplay(true); return true; };
        display.setOnClickListener(copy);
        display.setOnLongClickListener(copyNum);
        unitLabel.setOnClickListener(copy);

        // ---- formula (below the readout) ----
        if (prefs.formula() == 2) {
            cardInner.addView(formulaText, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 16)));
        }

        // ---- optional keyboard entry ----
        if (!prefs.keypad()) cardInner.addView(typedRow(c));

        // ---- content ----
        FrameLayout content = new FrameLayout(c);
        LinearLayout.LayoutParams clp = prefs.keypad()
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, (int) Ui.dp(c, 6), 0, 0);
        cardInner.addView(content, clp);

        keypadBox = buildKeypad(c);
        convBox = buildConverter(c);
        // Keys were stretching to the full panel width (350 px wide, 107 tall).
        // PadCap keeps them near 2.3:1 and centres the block.
        PadCap padCap = new PadCap(c, 5, 5);
        padCap.addView(keypadBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        klp.gravity = Gravity.CENTER;
        content.addView(padCap, klp);
        content.addView(convBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- resize grip (floating only) ----
        if (host != null && host.isFloating()) {
            View grip = new Grip(c);
            FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                    (int) Ui.dp(c, 26), (int) Ui.dp(c, 26), Gravity.BOTTOM | Gravity.END);
            grip.setLayoutParams(glp);
            grip.setOnTouchListener(new GripDrag());
            cardRoot.addView(grip);
        }

        sheetLayer = new FrameLayout(c);
        sheetLayer.setVisibility(GONE);
        addView(sheetLayer, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        updateConvChips();
        applyMode();
        renderTape();
        refreshDisplay();
        // System-keyboard mode: the pad belongs on screen the moment the panel is.
        if (!prefs.keypad()) post(this::openIme);
    }

    /** Bring the system keyboard up and hand it to the invisible anchor. */
    private void openIme() {
        if (prefs.keypad() || typed == null) return;
        if (host != null) host.onIme(true);
        if (!typed.isFocused()) typed.requestFocus();
        typed.postDelayed(() -> {
            if (typed == null) return;
            android.view.inputmethod.InputMethodManager ime =
                    (android.view.inputmethod.InputMethodManager)
                            getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (ime != null) ime.showSoftInput(typed,
                    android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }, 150);
    }

    private LinearLayout tapeBox;
    private HorizontalScrollView tapeScroll;

    private View headerRow(Context c) {
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 22));
        row.setLayoutParams(lp);

        TextView title = Ui.label(c, "QUICK SHOT", 10f, theme.accent);
        title.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        title.setLetterSpacing(0.18f);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.addView(title, Ui.weighted(0, 22, 1f, c, 2, 0, 0, 0));
        if (host != null && host.isFloating()) {
            title.setOnTouchListener(new DragMove());
        }

        row.addView(miniBtn(c, "PIN", v -> togglePin(), prefs.pinned()));
        if (host != null) {
            row.addView(miniBtn(c, "\u2699", v -> host.onOpenSettings(null), false));
            row.addView(miniBtn(c, "\u2013", v -> {
                if (host != null) host.onMinimizePanel();
            }, false));
            row.addView(miniBtn(c, "\u2715", v -> {
                if (host != null) host.onClosePanel();
            }, false));
        }
        return row;
    }

    /** One row instead of three: mode toggle, tape, category picker. */
    private LinearLayout toolbarRow(Context c) {
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 32)));

        modeBtn = Ui.label(c, "", 10f, 0xFFFFFFFF);
        modeBtn.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        modeBtn.setLetterSpacing(0.08f);
        modeBtn.setBackground(Ui.ripple(c, theme.keyBgEq, Ui.dp(c, 8),
                Themes.alpha(theme.accent, 0.30f)));
        modeBtn.setOnClickListener(v -> {
            mode = MODE_CALC.equals(mode) ? MODE_CONV : MODE_CALC;
            applyMode();
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                (int) Ui.dp(c, 76), ViewGroup.LayoutParams.MATCH_PARENT);
        mlp.setMargins(0, 0, (int) Ui.dp(c, 5), 0);
        row.addView(modeBtn, mlp);

        tapeScroll = new HorizontalScrollView(c);
        tapeScroll.setHorizontalScrollBarEnabled(false);
        tapeScroll.setClipToPadding(false);
        tapeBox = Ui.row(c);
        tapeBox.setGravity(Gravity.CENTER_VERTICAL);
        tapeScroll.addView(tapeBox);
        LinearLayout.LayoutParams tslp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        tslp.setMargins(0, 0, (int) Ui.dp(c, 5), 0);
        row.addView(tapeScroll, tslp);

        catBtn = Ui.label(c, "", 9.5f, theme.accent);
        catBtn.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        catBtn.setLetterSpacing(0.06f);
        catBtn.setSingleLine(true);
        catBtn.setPadding((int) Ui.dp(c, 8), 0, (int) Ui.dp(c, 8), 0);
        catBtn.setBackground(Ui.ripple(c, Themes.alpha(theme.accent, 0.14f), Ui.dp(c, 8),
                Themes.alpha(theme.accent, 0.30f)));
        catBtn.setOnClickListener(v -> showCatSheet());
        row.addView(catBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        return row;
    }

    /**
     * Hidden IME anchor for system-keyboard entry. It is deliberately invisible:
     * whatever you type lands on the VFD readout, so a second text box just
     * shows the same digits twice. The panel focuses this the moment it appears.
     */
    private View typedRow(Context c) {
        typed = new android.widget.EditText(c);
        typed.setBackground(null);
        typed.setTextSize(1f);
        typed.setTextColor(0x00000000);
        typed.setCursorVisible(false);
        typed.setAlpha(0f);
        typed.setIncludeFontPadding(false);
        typed.setPadding(0, 0, 0, 0);
        typed.setSingleLine(true);
        // Keep the numeric keypad, but let operators through: a plain
        // TYPE_CLASS_NUMBER field silently eats + - * / and turns "7+8" into "78".
        typed.setKeyListener(android.text.method.DigitsKeyListener.getInstance(
                "0123456789.,+-*/^()%\u00B2\u221A\u00D7\u00F7\u2212"));
        typed.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        typed.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        typed.setFocusableInTouchMode(true);
        typed.setOnFocusChangeListener((v, has) -> {
            if (host != null) host.onIme(has);
        });
        typed.setOnEditorActionListener((v, actionId, ev) -> {
            if (MODE_CALC.equals(mode)) evaluate();
            else copyField(true);
            typed.clearFocus();
            if (host != null) host.onIme(false);
            return true;
        });
        typed.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int cc) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int cc) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                if (typedSyncing) return;
                String now = e.toString();
                dispatchTyped(typedSync, now);
                typedSync = now;
            }
        });
        typedRow = typed;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        typed.setLayoutParams(lp);
        return typed;
    }

    /** Turn raw text-field edits into the same key presses the keypad sends. */
    private void dispatchTyped(String before, String after) {
        if (after.length() > before.length()) {
            String added = after.substring(before.length());
            for (int i = 0; i < added.length(); i++) {
                String k = String.valueOf(added.charAt(i));
                if ("\u2212".equals(k)) k = "-";
                if (MODE_CALC.equals(mode)) handleKey(k);
                else handleConvKey(k);
            }
        } else if (after.length() < before.length()) {
            int n = before.length() - after.length();
            for (int i = 0; i < n; i++) {
                if (MODE_CALC.equals(mode)) handleKey("\u232B");
                else handleConvKey("\u232B");
            }
        }
    }

    /** Keep the text field in step with the display without re-dispatching keys. */
    private void syncTyped(String value) {
        if (typed == null) return;
        if (value.equals(typedSync)) return;
        typedSyncing = true;
        typed.setText(value);
        typed.setSelection(value.length());
        typedSync = value;
        typedSyncing = false;
    }

    /** Drag the panel by its title bar (floating window only). */
    private class DragMove implements View.OnTouchListener {
        private float lastX, lastY;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int dx = Math.round(e.getRawX() - lastX);
                    int dy = Math.round(e.getRawY() - lastY);
                    if (dx != 0 || dy != 0) {
                        lastX = e.getRawX();
                        lastY = e.getRawY();
                        if (host != null) host.onMovePanel(dx, dy);
                    }
                    return true;
                }
            }
            return false;
        }
    }

    private TextView miniBtn(Context c, String label, View.OnClickListener l, boolean active) {
        TextView t = Ui.label(c, label, 9.5f, active ? theme.accent : theme.textDim);
        t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        t.setPadding((int) Ui.dp(c, 7), 0, (int) Ui.dp(c, 7), 0);
        t.setBackground(Ui.round(active ? Themes.alpha(theme.accent, 0.16f) : 0x00000000,
                Ui.dp(c, 6), 0, 0));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(c, 20));
        lp.setMargins((int) Ui.dp(c, 2), 0, 0, 0);
        t.setLayoutParams(lp);
        return t;
    }

    /** Category picker: the converter's tab strip, folded into a dropdown. */
    private void showCatSheet() {
        Context c = getContext();
        sheetLayer.removeAllViews();
        sheetLayer.setVisibility(VISIBLE);

        View scrim = new View(c);
        scrim.setBackgroundColor(0x99000000);
        scrim.setOnClickListener(v -> hideSheet());
        sheetLayer.addView(scrim, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout card = Ui.col(c);
        card.setBackground(Ui.round(theme.card, Ui.dp(c, 16), theme.cardEdge, Ui.dp(c, 1)));
        Ui.pad(card, c, 10, 10, 10, 10);

        TextView head = Ui.label(c, "CONVERT", 10f, theme.accent);
        head.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        head.setLetterSpacing(0.12f);
        head.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        Ui.pad(head, c, 4, 0, 4, 6);
        card.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 24)));

        ScrollView sv = new ScrollView(c);
        LinearLayout list = Ui.col(c);
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        for (final Units.Cat cc : Units.ordered(prefs)) {
            TextView row = Ui.label(c, cc.name.toUpperCase(), 12f,
                    cc == cat ? theme.accent : theme.text);
            row.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            row.setLetterSpacing(0.08f);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setPadding((int) Ui.dp(c, 10), 0, (int) Ui.dp(c, 10), 0);
            row.setBackground(Ui.ripple(c, cc == cat ? Themes.alpha(theme.accent, 0.12f) : 0,
                    Ui.dp(c, 8), Themes.alpha(theme.accent, 0.22f)));
            row.setOnClickListener(v -> {
                cat = cc;
                prefs.cat(cc.id);
                resetUnits();
                updateConvChips();
                refreshConv();
                hideSheet();
            });
            list.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 38)));
        }

        TextView edit = Ui.label(c, "EDIT CATEGORIES\u2026", 10.5f, theme.accent);
        edit.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        edit.setLetterSpacing(0.10f);
        edit.setBackground(Ui.ripple(c, Themes.alpha(theme.accent, 0.14f),
                Ui.dp(c, 9), Themes.alpha(theme.accent, 0.30f)));
        edit.setOnClickListener(v -> {
            hideSheet();
            if (host != null) host.onOpenSettings("UNITS");
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 34));
        elp.setMargins(0, (int) Ui.dp(c, 6), 0, 0);
        card.addView(edit, elp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        clp.setMargins((int) Ui.dp(c, 8), 0, (int) Ui.dp(c, 8), (int) Ui.dp(c, 8));
        clp.height = Math.min((int) Ui.dp(c, 400), (int) (getHeight() * 0.86f));
        sheetLayer.addView(card, clp);
    }

    // ---------------------------------------------------------------- keypad

    private LinearLayout buildKeypad(Context c) {
        LinearLayout grid = Ui.col(c);
        String[][] rows = {
            { "C", "\u232B", "(", ")", "\u00F7" },
            { "7", "8", "9", "\u00D7", "%" },
            { "4", "5", "6", "\u2212", "\u221A" },
            { "1", "2", "3", "+", "x\u00B2" },
            { "\u00B1", "0", ".", "=", "=" },
        };
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = Ui.row(c);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            rlp.setMargins(0, (int) Ui.dp(c, 2), 0, (int) Ui.dp(c, 2));
            grid.addView(row, rlp);
            for (int i = 0; i < rows[r].length; i++) {
                String k = rows[r][i];
                if (r == 4 && i == 4) continue; // equals spans the last two cells
                float weight = (r == 4 && i == 3) ? 2f : 1f;
                row.addView(keyButton(c, k, weight));
            }
        }
        return grid;
    }

    private TextView keyButton(Context c, String label, float weight) {
        boolean op = "+".equals(label) || "\u2212".equals(label) || "\u00D7".equals(label)
                || "\u00F7".equals(label) || "%".equals(label) || "(".equals(label)
                || ")".equals(label) || "\u221A".equals(label) || "x\u00B2".equals(label);
        boolean eq = "=".equals(label);
        boolean fn = "C".equals(label) || "\u232B".equals(label) || "\u00B1".equals(label);

        int bg = eq ? theme.keyBgEq : (op ? theme.keyBgOp : theme.keyBg);
        int fg = eq ? 0xFFFFFFFF : theme.keyText;

        TextView t = new FitKey(c);
        t.setText(label);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, eq ? 17f : 15f);
        t.setTextColor(fg);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        t.setBackground(Ui.ripple(c, bg, Ui.dp(c, 9), Themes.alpha(theme.accent, 0.30f)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins((int) Ui.dp(c, 3), 0, (int) Ui.dp(c, 3), 0);
        t.setLayoutParams(lp);
        t.setTag(label);
        t.setOnClickListener(v -> handleKey(String.valueOf(v.getTag())));
        if (fn) t.setTextColor(theme.textDim);
        return t;
    }

    /**
     * Keypad cell that keeps its glyph in proportion to the cell it ended up in.
     * Weighted rows mean a tall panel gives you tall keys; without this the
     * number stayed 15 sp in a 60 dp slab and looked lost.
     */
    /**
     * Caps a grid's width so keys stay key-shaped. Full-bleed rows turned a
     * 5x5 pad into long slabs with the digit floating in the middle.
     */
    private static class PadCap extends FrameLayout {
        private final int cols, rows;

        PadCap(Context c, int cols, int rows) {
            super(c);
            this.cols = cols;
            this.rows = rows;
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            int availW = MeasureSpec.getSize(ws), availH = MeasureSpec.getSize(hs);
            if (availW <= 0 || availH <= 0) {
                super.onMeasure(ws, hs);
                return;
            }
            // Two limits: keys no wider than 2.3:1, and no taller than 1.15:1
            // (a tall phone panel otherwise gives 200x360 skyscraper keys).
            float keyH = availH / (float) rows;
            int maxW = Math.round(Math.min(availW, keyH * 2.3f * cols));
            float keyW = maxW / (float) cols;
            int padH = Math.round(Math.min(availH, keyW * 1.15f * rows));
            super.onMeasure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(padH, MeasureSpec.EXACTLY));
        }
    }

    private static class FitKey extends TextView {
        FitKey(Context c) { super(c); }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (w <= 0 || h <= 0) return;
            final float d = getResources().getDisplayMetrics().scaledDensity;
            int chars = getText() == null ? 1 : Math.max(1, getText().length());
            float byH = (h * 0.52f) / d;
            float byW = (w * (chars > 1 ? 0.34f : 0.42f)) / d;
            final float sp = Math.max(12f, Math.min(44f, Math.min(byH, byW)));
            if (Math.abs(sp - getTextSize() / d) <= 0.6f) return;
            post(() -> {
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp);
            });
        }
    }

    // ------------------------------------------------------------- converter

    /** One from/to row, in dp. */
    private static final float CONV_ROW = 34f;
    /** Gap between the two outlined boxes, in dp. */
    private static final float CONV_GAP = 6f;

    private LinearLayout buildConverter(Context c) {
        LinearLayout box = Ui.col(c);

        // FROM and TO share one left rail with the swap button dead centre
        // between them, so the two outlined boxes can sit right next to each
        // other instead of being pushed 24 dp apart by a swap row of its own.
        int blockH = Math.round(Ui.dp(c, CONV_ROW * 2 + CONV_GAP));
        LinearLayout top = Ui.row(c);
        top.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout rail = new FrameLayout(c);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(Ui.dp(c, CONV_ROW)));
        FrameLayout.LayoutParams fflp = new FrameLayout.LayoutParams(flp);
        fflp.gravity = Gravity.TOP;
        rail.addView(railLabel(c, "FROM"), fflp);
        LinearLayout.LayoutParams tllp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(Ui.dp(c, CONV_ROW)));
        FrameLayout.LayoutParams tflp = new FrameLayout.LayoutParams(tllp);
        tflp.gravity = Gravity.BOTTOM;
        rail.addView(railLabel(c, "TO"), tflp);

        TextView swap = Ui.label(c, "\u21C5", 14f, theme.accent);
        swap.setBackground(Ui.ripple(c, 0x00000000, Ui.dp(c, 8),
                Themes.alpha(theme.accent, 0.30f)));
        swap.setOnClickListener(v -> swapUnits());
        rail.addView(swap, new FrameLayout.LayoutParams(
                (int) Ui.dp(c, 32), (int) Ui.dp(c, 26), Gravity.CENTER));
        top.addView(rail, new LinearLayout.LayoutParams((int) Ui.dp(c, 34), blockH));

        LinearLayout stack = Ui.col(c);
        stack.addView(unitWindow(c, true), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(Ui.dp(c, CONV_ROW))));
        stack.addView(new View(c), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(Ui.dp(c, CONV_GAP))));
        stack.addView(unitWindow(c, false), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(Ui.dp(c, CONV_ROW))));
        top.addView(stack, new LinearLayout.LayoutParams(0, blockH, 1f));

        box.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, blockH));

        // No ScrollView: fixed rows meant the converter pad stayed the
        // same size while the calculator pad grew. Same weighted rows as CALC.
        LinearLayout pad = convPad(c);
        pad.setVisibility(prefs.keypad() ? VISIBLE : GONE);
        PadCap cap = new PadCap(c, 4, 4);
        cap.addView(pad, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams plp = weight(c);
        plp.gravity = Gravity.CENTER;
        box.addView(cap, plp);
        return box;
    }

    private TextView railLabel(Context c, String text) {
        TextView l = Ui.label(c, text, 8.5f, theme.textDim);
        l.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        l.setLetterSpacing(0.14f);
        l.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return l;
    }

    private void resetUnits() {
        List<Units.U> vis = Units.visible(prefs, cat);
        unitA = vis.isEmpty() ? cat.units[0] : vis.get(0);
        unitB = vis.size() > 1 ? vis.get(1) : unitA;
        prefs.unitA(unitA.id);
        prefs.unitB(unitB.id);
    }

    private LinearLayout.LayoutParams weight(Context c) { return weight(c, 1f); }

    private LinearLayout.LayoutParams weight(Context c, float w) {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, w);
    }

    private LinearLayout unitWindow(Context c, final boolean isFrom) {
        LinearLayout card = Ui.row(c);
        card.setGravity(Gravity.CENTER_VERTICAL);
        Ui.pad(card, c, 0, 0, 0, 0);

        int rowH = Math.round(Ui.dp(c, CONV_ROW - 4));

        // number box: outline only, no fat padding
        FrameLayout box = new FrameLayout(c);
        int fill = theme.vfd ? Themes.alpha(theme.segOn, 0.04f) : theme.keyBg;
        box.setBackground(Ui.round(fill, Ui.dp(c, 8),
                Themes.alpha(theme.accent, 0.28f), Ui.dp(c, 1)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, rowH, 1f);
        card.addView(box, blp);

        TextView field = Ui.label(c, isFrom ? "0" : "", 16f,
                isFrom ? theme.text : theme.plainText);
        field.setTypeface(Typeface.MONOSPACE);
        field.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        field.setSingleLine(true);
        field.setEllipsize(TextUtils.TruncateAt.START);
        // 8 dp of side padding inside a 34 dp box was eating the digits; the
        // outline is the frame, it doesn't need a second one.
        Ui.pad(field, c, 5, 0, 5, 0);
        box.addView(field, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (isFrom) fromField = field; else toField = field;

        // unit chip rides outside the outline, same height: the outline reads as
        // continuing into it
        TextView chip = Ui.label(c, "--", 11f, 0xFFFFFFFF);
        chip.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setShape(GradientDrawable.RECTANGLE);
        chipBg.setColor(Themes.alpha(theme.accent, 0.26f));
        chipBg.setCornerRadii(new float[] {
                0, 0, Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8), 0, 0 });
        chip.setBackground(chipBg);
        chip.setPadding((int) Ui.dp(c, 9), 0, (int) Ui.dp(c, 9), 0);
        chip.setTag(isFrom ? "FROM" : "TO");
        chip.setOnClickListener(v -> showUnitSheet("FROM".equals(v.getTag())));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, rowH);
        clp.setMargins((int) Ui.dp(c, 2), 0, 0, 0);
        card.addView(chip, clp);
        if (isFrom) fromChip = chip; else toChip = chip;

        final View.OnClickListener cp = v -> copyField(isFrom);
        field.setOnClickListener(cp);
        field.setOnLongClickListener(v -> { copyField(isFrom); return true; });
        chip.setOnLongClickListener(v -> { copyField(isFrom); return true; });

        return card;
    }

    private LinearLayout convPad(Context c) {
        LinearLayout grid = Ui.col(c);
        String[][] rows = {
            { "7", "8", "9", "\u232B" },
            { "4", "5", "6", "C" },
            { "1", "2", "3", "." },
            { "\u00B1", "0", "00", "\u2713" },
        };
        for (String[] r : rows) {
            LinearLayout row = Ui.row(c);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            rlp.setMargins(0, (int) Ui.dp(c, 2), 0, (int) Ui.dp(c, 2));
            grid.addView(row, rlp);
            for (String k : r) {
                TextView t = new FitKey(c);
                t.setText(k);
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f);
                t.setTextColor(theme.keyText);
                t.setIncludeFontPadding(false);
                t.setGravity(Gravity.CENTER);
                int bg = "\u2713".equals(k) ? theme.keyBgEq : theme.keyBg;
                if ("\u232B".equals(k) || "C".equals(k) || "\u00B1".equals(k))
                    bg = theme.keyBgOp;
                if ("\u2713".equals(k)) t.setTextColor(0xFFFFFFFF);
                t.setBackground(Ui.ripple(c, bg, Ui.dp(c, 9), Themes.alpha(theme.accent, 0.30f)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins((int) Ui.dp(c, 3), 0, (int) Ui.dp(c, 3), 0);
                t.setLayoutParams(lp);
                t.setTag("conv:" + k);
                t.setOnClickListener(v -> handleConvKey(String.valueOf(v.getTag()).substring(5)));
                row.addView(t);
            }
        }
        return grid;
    }

    // ------------------------------------------------------------ unit sheet

    private void showUnitSheet(final boolean forFrom) {
        Context c = getContext();
        sheetLayer.removeAllViews();
        sheetLayer.setVisibility(VISIBLE);

        View scrim = new View(c);
        scrim.setBackgroundColor(0x99000000);
        scrim.setOnClickListener(v -> hideSheet());
        sheetLayer.addView(scrim, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout card = Ui.col(c);
        GradientDrawable bg = Ui.round(theme.card, Ui.dp(c, 16), theme.cardEdge, Ui.dp(c, 1));
        card.setBackground(bg);
        Ui.pad(card, c, 10, 10, 10, 10);

        TextView head = Ui.label(c, "UNITS \u2014 " + cat.name.toUpperCase(), 10f, theme.accent);
        head.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        head.setLetterSpacing(0.12f);
        head.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        Ui.pad(head, c, 4, 0, 4, 6);
        card.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 24)));

        ScrollView sv = new ScrollView(c);
        LinearLayout list = Ui.col(c);
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Units.U current = forFrom ? unitA : unitB;

        // Only what is ticked in Settings. The list was showing every unit,
        // dimmed, which meant scrolling past things the user had turned off
        // to reach the handful they actually wanted.
        List<Units.U> vis = Units.visible(prefs, cat);
        // Headers only pay for themselves when a category really has more than
        // one system in the list; "METRIC" over three metric units is noise.
        boolean multi = false;
        for (Units.U u : vis) if (vis.get(0).sys != u.sys) multi = true;
        int lastSys = -1;
        for (final Units.U u : vis) {
            if (multi && u.sys != lastSys) {
                TextView grp = Ui.label(c, Units.sysName(u.sys), 9f, theme.textDim);
                grp.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
                grp.setLetterSpacing(0.14f);
                grp.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                Ui.pad(grp, c, 8, 0, 8, 0);
                list.addView(grp, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 18)));
                lastSys = u.sys;
            }
            LinearLayout row = Ui.row(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.ripple(c, 0x00000000, Ui.dp(c, 8), Themes.alpha(theme.accent, 0.22f)));
            Ui.pad(row, c, 8, 0, 8, 0);

            TextView sym = Ui.label(c, u.sym, 15f,
                    u == current ? theme.accent : theme.text);
            sym.setTypeface(Typeface.MONOSPACE);
            sym.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.addView(sym, Ui.weighted(74, -1, 0f, c, 0, 0, 0, 0));

            TextView name = Ui.label(c, u.name, 12f, theme.textDim);
            name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.addView(name, Ui.weighted(0, -1, 1f, c, 0, 0, 0, 0));

            if (u == current) {
                TextView tick = Ui.label(c, "\u2713", 13f, theme.accent);
                row.addView(tick, new LinearLayout.LayoutParams(
                        (int) Ui.dp(c, 20), ViewGroup.LayoutParams.MATCH_PARENT));
            }

            row.setOnClickListener(v -> {
                if (forFrom) { unitA = u; prefs.unitA(u.id); }
                else { unitB = u; prefs.unitB(u.id); }
                hideSheet();
                updateConvChips();
                refreshConv();
            });

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 36));
            list.addView(row, rlp);
        }

        TextView edit = Ui.label(c, "EDIT UNIT LIST\u2026", 10.5f, theme.accent);
        edit.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        edit.setLetterSpacing(0.10f);
        edit.setBackground(Ui.ripple(c, Themes.alpha(theme.accent, 0.14f),
                Ui.dp(c, 9), Themes.alpha(theme.accent, 0.30f)));
        edit.setOnClickListener(v -> {
            hideSheet();
            if (host != null) host.onOpenSettings("UNITS");
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Ui.dp(c, 34));
        elp.setMargins(0, (int) Ui.dp(c, 6), 0, 0);
        card.addView(edit, elp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        clp.setMargins((int) Ui.dp(c, 8), 0, (int) Ui.dp(c, 8), (int) Ui.dp(c, 8));
        ((FrameLayout.LayoutParams) clp).height = Math.min(
                (int) Ui.dp(c, 480), (int) (getHeight() * 0.88f));
        sheetLayer.addView(card, clp);
    }

    private void hideSheet() {
        sheetLayer.setVisibility(GONE);
        sheetLayer.removeAllViews();
    }

    // ------------------------------------------------------------- behaviour

    private void applyMode() {
        boolean calc = MODE_CALC.equals(mode);
        boolean pad = prefs.keypad();
        prefs.lastMode(mode);
        keypadBox.setVisibility(calc && pad ? VISIBLE : GONE);
        convBox.setVisibility(calc ? GONE : VISIBLE);
        if (modeBtn != null) modeBtn.setText(calc ? "CALC \u21C4" : "CONV \u21C4");
        if (catBtn != null) {
            catBtn.setText(cat.name.toUpperCase());
            catBtn.setVisibility(calc ? GONE : VISIBLE);
        }
        refreshDisplay();
    }

    private void styleMode(TextView t, boolean active) {
        Context c = getContext();
        t.setTextColor(active ? 0xFFFFFFFF : theme.textDim);
        t.setBackground(Ui.round(active ? theme.keyBgEq : 0x00000000, Ui.dp(c, 8),
                active ? 0 : theme.cardEdge, Ui.dp(c, 1)));
    }

    private void handleKey(String k) {
        switch (k) {
            case "C":
                engine.clear();
                justEvaluated = false;
                convInput = "";
                break;
            case "\u232B":
                if (justEvaluated) { engine.clear(); justEvaluated = false; }
                else engine.back();
                break;
            case "=":
                evaluate();
                return;
            case "\u00B1":
                engine.negate();
                break;
            case "x\u00B2":
                engine.append("^2");
                break;
            case "\u221A":
                engine.append("\u221A");
                break;
            default:
                if (justEvaluated) {
                    if (isDigit(k) || ".".equals(k)) { engine.clear(); }
                    justEvaluated = false;
                }
                engine.append(k);
                break;
        }
        refreshDisplay();
    }

    private static boolean isDigit(String s) {
        return s.length() == 1 && Character.isDigit(s.charAt(0));
    }

    private void evaluate() {
        Double v = engine.evalOrNull();
        if (v == null) {
            toast("Can't read that one");
            return;
        }
        String out = CalcEngine.fmt(v, prefs.sigDigits(), prefs.eng());
        lastAnswer = out;
        justEvaluated = true;
        prefs.pushTape(out);
        renderTape();
        refreshDisplay();
    }

    private void handleConvKey(String k) {
        switch (k) {
            case "C": convInput = ""; break;
            case "\u232B": if (!convInput.isEmpty()) convInput = convInput.substring(0, convInput.length() - 1); break;
            case "\u00B1":
                if (convInput.startsWith("-")) convInput = convInput.substring(1);
                else convInput = "-" + convInput;
                break;
            case "00": convInput = convInput + "00"; break;
            case ".": if (!convInput.contains(".")) convInput = convInput + "."; break;
            case "\u2713": copyField(true); return;
            default: convInput = convInput + k; break;
        }
        refreshConv();
    }

    private void refreshDisplay() {
        String main;
        String unit = "";
        String formula = "";
        if (MODE_CALC.equals(mode)) {
            if (justEvaluated && !lastAnswer.isEmpty()) {
                main = lastAnswer;
                formula = prefs.eng() ? "ENG" : "";
            } else {
                String e = engine.expr();
                main = currentOperand(e);
                formula = e;
            }
        } else {
            String res = convResult();
            main = res.isEmpty() ? "0" : res;
            unit = (unitB == null || fracShown) ? "" : unitB.sym;
            formula = convInput.isEmpty() ? "" : convInput + " " + unitA.sym;
        }
        if (main.isEmpty()) main = "0";
        if (main.length() > 14) main = main.substring(0, 14);
        display.setValue(main, unit);
        if (formulaText != null) formulaText.setText(formula);
        if (unitLabel != null) unitLabel.setText(unit);
        syncTyped(MODE_CALC.equals(mode)
                ? (justEvaluated ? lastAnswer : engine.expr())
                : convInput);
    }

    /** The number the user is currently typing — classic calculator feel. */
    private static String currentOperand(String e) {
        if (e == null || e.isEmpty()) return "0";
        int end = e.length();
        int i = end;
        while (i > 0) {
            char c = e.charAt(i - 1);
            if (Character.isDigit(c) || c == '.' || c == '\u2212' || c == '-' || c == ')') i--;
            else break;
        }
        if (i == end) return "0";
        String s = e.substring(i, end);
        if (s.startsWith("-")) s = "\u2212" + s.substring(1);
        return s;
    }

    private String convResult() {
        if (unitA == null || unitB == null) return "0";
        double v;
        try {
            v = convInput.isEmpty() || convInput.equals("-") || convInput.equals(".")
                    ? 0 : Double.parseDouble(convInput);
        } catch (NumberFormatException ex) {
            return "0";
        }
        double out = Units.convert(v, cat, unitA, unitB);
        // Cooking measures read as "1 1/2" and keep the unit label outside.
        if (unitB.cook) {
            String f = CalcEngine.cookFrac(out);
            fracShown = false;
            if (f != null) return f;
        }
        // Carpenter's inches: quoted marks carry the unit, so the label goes away.
        int den = prefs.fracInches();
        if (den >= 2 && unitB.frac) {
            double inches = "ft".equals(unitB.sym) ? out * 12.0 : out;
            String f = CalcEngine.frac(inches, unitB.sym, den);
            if (f != null) { fracShown = true; return f; }
        }
        fracShown = false;
        return CalcEngine.fmtConv(out, prefs.convDecimals(), prefs.eng());
    }

    private void refreshConv() {
        if (fromField == null) return;
        fromField.setText(convInput.isEmpty() ? "0" : convInput);
        toField.setText(convResult());
        refreshDisplay();
    }

    private void updateConvChips() {
        if (unitA == null) return;
        fromChip.setText(unitA.sym);
        toChip.setText(unitB.sym);
        if (catBtn != null) catBtn.setText(cat.name.toUpperCase());
    }

    private void swapUnits() {
        String prev = convResult();
        Units.U t = unitA;
        unitA = unitB;
        unitB = t;
        prefs.unitA(unitA.id);
        prefs.unitB(unitB.id);
        convInput = prev.replace(",", "");
        updateConvChips();
        refreshConv();
    }

    // ------------------------------------------------------------------ tape

    private void renderTape() {
        if (tapeBox == null) return;
        Context c = getContext();
        tapeBox.removeAllViews();
        boolean show = prefs.showTape();
        if (tapeScroll != null) tapeScroll.setVisibility(show ? VISIBLE : GONE);
        if (!show) return;
        String[] items = prefs.tapeItems();
        if (items.length == 0) {
            TextView hint = Ui.label(c, "results land here \u2014 tap to reuse", 10f, theme.textDim);
            hint.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            hint.setPadding((int) Ui.dp(c, 6), 0, 0, 0);
            tapeBox.addView(hint, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(c, 28)));
            return;
        }
        for (final String item : items) {
            TextView chip = Ui.label(c, item, 12f, theme.text);
            chip.setTypeface(Typeface.MONOSPACE);
            chip.setBackground(Ui.ripple(c, theme.keyBg, Ui.dp(c, 8),
                    Themes.alpha(theme.accent, 0.30f)));
            chip.setPadding((int) Ui.dp(c, 10), 0, (int) Ui.dp(c, 10), 0);
            chip.setOnClickListener(v -> reuse(item));
            chip.setOnLongClickListener(v -> { clip(item); return true; });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(c, 28));
            lp.setMargins(0, 0, (int) Ui.dp(c, 5), 0);
            tapeBox.addView(chip, lp);
        }
    }

    private void reuse(String value) {
        if (MODE_CALC.equals(mode)) {
            if (justEvaluated) { engine.clear(); justEvaluated = false; }
            engine.append(value);
        } else {
            convInput = value;
        }
        refreshDisplay();
        refreshConv();
    }

    private void togglePin() {
        prefs.pinned(!prefs.pinned());
        rebuild();
    }

    private void toggleTape() {
        prefs.showTape(!prefs.showTape());
        rebuild();
    }

    private void rebuild() {
        build();
    }

    // ------------------------------------------------------------------ copy

    private void copyDisplay(boolean numberOnly) {
        String txt = display.displayText();
        if (numberOnly) txt = display == null ? "" : stripUnit(txt);
        clip(txt);
    }

    private String stripUnit(String s) {
        int i = s.indexOf(' ');
        return i > 0 ? s.substring(0, i) : s;
    }

    private void copyField(boolean isFrom) {
        String v = isFrom ? (convInput.isEmpty() ? "0" : convInput) : convResult();
        String sym = isFrom ? unitA.sym : unitB.sym;
        clip(v + " " + sym);
    }

    private void clip(String s) {
        Context c = getContext();
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Quick Shot", s));
        toast("Copied  " + s);
        if (Build.VERSION.SDK_INT >= 26) performHapticFeedback(
                android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    private void toast(String s) {
        Toast.makeText(getContext(), s, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ draw

    @Override
    protected void onDraw(Canvas canvas) {
        if (cardRoot != null && cardInner != null) {
            RectF box = new RectF(
                    cardRoot.getLeft() + shadowInset * 0.2f,
                    cardRoot.getTop() + shadowInset * 0.4f,
                    cardRoot.getRight() - shadowInset * 0.2f,
                    cardRoot.getBottom() - shadowInset * 0.1f);
            Ui.drawSoftShadow(canvas, box, cardRadius, 0xFF000000, 6);
        }
        super.onDraw(canvas);
    }

    /** Bottom-right resize grip. */
    private class Grip extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Grip(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas canvas) {
            p.setColor(Themes.alpha(theme.accent, 0.55f));
            p.setStrokeWidth(Ui.dp(getContext(), 1.2f));
            p.setStrokeCap(Paint.Cap.ROUND);
            float s = Ui.dp(getContext(), 4);
            float x = getWidth() - Ui.dp(getContext(), 7);
            float y = getHeight() - Ui.dp(getContext(), 7);
            for (int i = 0; i < 3; i++) {
                float d = i * s;
                canvas.drawLine(x - Ui.dp(getContext(), 9) + d, y, x, y - Ui.dp(getContext(), 9) + d, p);
            }
        }
    }

    private class GripDrag implements View.OnTouchListener {
        float downRawX, downRawY;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int dw = Math.round(e.getRawX() - downRawX);
                    int dh = Math.round(e.getRawY() - downRawY);
                    if (dw != 0 || dh != 0) {
                        host.onResizeBy(dw, dh);
                        downRawX = e.getRawX();
                        downRawY = e.getRawY();
                    }
                    return true;
                default:
                    return false;
            }
        }
    }

    // -------------------------------------------------------------- external

    /** Feed text from ACTION_PROCESS_TEXT or a share. */
    /**
     * Smallest size this panel can be without clipping the pad: toolbar,
     * readout, five key rows at a touchable height, plus a little slack.
     */
    public int minPanelWidth() {
        Context c = getContext();
        return Math.round(Ui.dp(c, prefs.keypad() ? 220 : 190));
    }

    /**
     * Floor the panel at the size Tom settled on (577x965 px on the Pixel at
     * 420 dpi) — at that width the pad, the two converter boxes and the display
     * all still read properly. Narrower clips keys, shorter cuts the pad off.
     */
    public int minPanelHeight() {
        Context c = getContext();
        return Math.round(Ui.dp(c, prefs.keypad() ? 368 : 200));
    }

    public void ingestText(String text) {
        if (text == null) return;
        String t = text.trim();
        if (t.isEmpty()) return;
        String num = extractNumber(t);
        if (num != null) {
            Units.U hinted = Units.sniff(textAfterNumber(t));
            mode = MODE_CONV;
            convInput = num;
            if (hinted != null) {
                Units.Cat hintCat = Units.catOf(hinted);
                cat = hintCat;
                prefs.cat(cat.id);
                unitA = Units.pick(prefs, cat, hinted.id);
                prefs.unitA(unitA.id);
                unitB = null;
                for (Units.U u : Units.visible(prefs, cat)) {
                    if (!u.id.equals(unitA.id)) { unitB = u; break; }
                }
                if (unitB == null) unitB = unitA;
                prefs.unitB(unitB.id);
                updateConvChips();
            }
            applyMode();
            refreshConv();
            toast("Pulled " + num + (hinted == null ? "" : " " + unitA.sym));
        } else {
            mode = MODE_CALC;
            engine.set(t);
            applyMode();
            refreshDisplay();
        }
    }

    /** Whatever follows the first number in a blob of text, trimmed. */
    public static String textAfterNumber(String s) {
        boolean started = false;
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isDigit(c) || c == '.') { started = true; i++; }
            else if (!started && (c == '-' || c == '\u2212')) i++;
            else if (c == ',' && started) i++;
            else if (started) break;
            else i++;
        }
        return started && i < s.length() ? s.substring(i).trim() : "";
    }

    /** First number in a blob of text, tolerating commas and a leading minus. */
    public static String extractNumber(String s) {
        StringBuilder sb = new StringBuilder();
        boolean started = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c) || c == '.') {
                sb.append(c);
                started = true;
            } else if (!started && (c == '-' || c == '\u2212') && sb.length() == 0) {
                sb.append('-');
            } else if (c == ',' && started) {
                // thousands separator
            } else if (started) {
                break;
            }
        }
        String out = sb.toString();
        if (out.isEmpty() || out.equals("-") || out.equals(".")) return null;
        try {
            Double.parseDouble(out);
            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Re-read everything after settings change. */
    public void refreshFromPrefs() {
        revalidateUnits();
        theme = Themes.resolve(prefs);
        build();
    }

    /**
     * Settings can untick the unit the panel is currently showing. Since the
     * picker only lists ticked units now, an invisible choice would be
     * unreachable — fall back to the first one that is still there.
     */
    private void revalidateUnits() {
        if (cat == null) return;
        List<Units.U> vis = Units.visible(prefs, cat);
        if (vis.isEmpty()) return;
        if (unitA == null || !vis.contains(unitA)) {
            unitA = Units.pick(prefs, cat, unitA == null ? prefs.unitA() : unitA.id);
            prefs.unitA(unitA.id);
        }
        if (unitB == null || !vis.contains(unitB)) {
            unitB = Units.pick(prefs, cat, unitB == null ? prefs.unitB() : unitB.id);
            prefs.unitB(unitB.id);
        }
        // If the fallback landed both sides on the same unit the conversion is
        // an identity, which reads as a bug — take the first other one.
        if (unitB == unitA && vis.size() > 1) {
            for (Units.U u : vis) if (u != unitA) { unitB = u; prefs.unitB(u.id); break; }
        }
    }
}
