package com.daisy.quickshot;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** App window: same panel, plus the "float it" affordance. */
public class MainActivity extends Activity implements PanelView.Host {

    private Prefs prefs;
    private FrameLayout root;
    private PanelView panel;
    private TextView updateBar;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0609);
        setContentView(root);

        // targetSdk 36 hands every app an edge-to-edge window, so without this
        // the toolbar sat under the status bar in "full screen". Keep the
        // chrome inside the real safe area instead of hiding the bar.
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets sb = ins.getInsets(
                    android.view.WindowInsets.Type.statusBars()
                            | android.view.WindowInsets.Type.displayCutout());
            android.graphics.Insets nb = ins.getInsets(
                    android.view.WindowInsets.Type.navigationBars());
            // Gesture navigation reports a 0px navigation-bar inset, so the
            // floor of 26dp matters: without it the FLOAT OVER APPS button
            // lands inside the back/home gesture strip and every tap on it is
            // read as a swipe instead of a click.
            v.setPadding(sb.left, sb.top, sb.right,
                    Math.max(nb.bottom, (int) Ui.dp(MainActivity.this, 26)));
            return ins;
        });

        panel = new PanelView(this, this);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        plp.bottomMargin = (int) Ui.dp(this, 44);
        root.addView(panel, plp);

        // footer with floating controls
        LinearLayout footer = Ui.row(this);
        footer.setGravity(Gravity.CENTER);
        TextView floatBtn = Ui.label(this, "\u25CF  FLOAT OVER APPS", 10.5f, 0xFFFF7FB8);
        floatBtn.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        floatBtn.setLetterSpacing(0.10f);
        floatBtn.setBackground(Ui.ripple(this, 0x22FF2E86, Ui.dp(this, 9), 0x44FF2E86));
        floatBtn.setPadding((int) Ui.dp(this, 16), 0, (int) Ui.dp(this, 16), 0);
        floatBtn.setOnClickListener(v -> floatIt());
        footer.addView(floatBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(this, 32)));

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(this, 34),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        flp.setMargins(0, 0, 0, (int) Ui.dp(this, 6));
        root.addView(footer, flp);

        Intent in = getIntent();
        if (in != null) {
            String ingest = in.getStringExtra("ingest");
            if (ingest != null && !ingest.isEmpty() && panel != null) panel.ingestText(ingest);
            if (in.getBooleanExtra("need_overlay", false)) {
                toast("Grant \"Display over other apps\" to float");
                askOverlay();
            }
        }

        maybeCheckUpdate();
    }

    // ------------------------------------------------------------ updates

    /**
     * Runs at most once a day. Shows a line above the footer only when GitHub has a
     * release newer than the version this build was stamped with.
     */
    private void maybeCheckUpdate() {
        if (Update.due(prefs)) {
            Update.check(this, new Update.Done() {
                @Override public void onResult(Update.Info info) {
                    if (info != null && info.newer()) showUpdateBar(info.name, info.apk);
                }
            });
        } else {
            String name = prefs.updateLatest();
            if (!name.isEmpty() && Update.compare(name, BuildInfo.NAME) > 0
                    && !name.equals(prefs.updateSkipped())) {
                showUpdateBar(name, prefs.updateApk());
            }
        }
    }

    private void showUpdateBar(final String name, final String url) {
        if (updateBar != null || isFinishing()) return;

        TextView bar = Ui.label(this, "\u2191  " + name + "  \u2014  TAP TO UPDATE", 10.5f, 0xFFFFC24D);
        bar.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        bar.setLetterSpacing(0.10f);
        bar.setGravity(Gravity.CENTER);
        bar.setBackground(Ui.ripple(this, 0x33FFC24D, Ui.dp(this, 9), 0x66FFC24D));
        bar.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception e) {
                    toast("Couldn't open the download page");
                }
            }
        });
        bar.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                prefs.updateSkipped(name);
                root.removeView(updateBar);
                updateBar = null;
                toast("Hidden until the next release");
                return true;
            }
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) Ui.dp(this, 30),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(0, 0, 0, (int) Ui.dp(this, 46));
        root.addView(bar, lp);
        updateBar = bar;
    }

    private void floatIt() {
        if (!Settings.canDrawOverlays(this)) {
            askOverlay();
            return;
        }
        Intent i = new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_SHOW);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        toast("Floating \u2014 drag the dot to move it");
        finish();
    }

    private void askOverlay() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            toast("Couldn't open the overlay settings");
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override
    protected void onResume() {
        super.onResume();
        if (panel != null) panel.refreshFromPrefs();
    }

    // ------------------------------------------------------------ Host API

    @Override public boolean isFloating() { return false; }

    @Override public void onClosePanel() { finish(); }

    @Override public void onMinimizePanel() { floatIt(); }

    @Override public void onOpenSettings(String focus) {
        Intent i = new Intent(this, SettingsActivity.class);
        if (focus != null && !focus.isEmpty()) i.putExtra(SettingsActivity.EXTRA_FOCUS, focus);
        startActivity(i);
    }

    @Override public void onResizeBy(int dw, int dh) { /* fixed size in the app window */ }

    @Override public void onMovePanel(int dx, int dy) { /* window is fixed on screen */ }

    @Override public void onIme(boolean want) { /* activity window already focusable */ }
}
