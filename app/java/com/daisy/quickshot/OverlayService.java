package com.daisy.quickshot;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Keeps the floating panel and the draggable dot alive over other apps.
 * Foreground service so Android doesn't reap it mid-calculation.
 */
public class OverlayService extends Service implements PanelView.Host {

    public static final String ACTION_SHOW   = "com.daisy.quickshot.action.SHOW";
    public static final String ACTION_TOGGLE = "com.daisy.quickshot.action.TOGGLE";
    public static final String ACTION_HIDE   = "com.daisy.quickshot.action.HIDE";
    public static final String ACTION_STOP   = "com.daisy.quickshot.action.STOP";
    public static final String ACTION_INGEST = "com.daisy.quickshot.action.INGEST";
    public static final String ACTION_REFRESH= "com.daisy.quickshot.action.REFRESH";
    public static final String EXTRA_TEXT    = "text";

    private static final String CHAN = "quickshot";
    private static final int NOTIF_ID = 1911;

    private WindowManager wm;
    private Prefs prefs;

    private PanelView panel;
    private WindowManager.LayoutParams panelLp;
    private boolean panelShown;

    private View dot;
    private WindowManager.LayoutParams dotLp;
    private boolean dotShown;

    /** Bubble-style "drop here to remove" target, alive only while dragging. */
    private DismissTarget dismissTarget;
    private WindowManager.LayoutParams dismissLp;
    private boolean dismissArmed;

    private final BroadcastReceiver refreshRx = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (panel != null) {
                panel.refreshFromPrefs();
                prefs = new Prefs(OverlayService.this);
                applyWidthPref();
            }
            syncDot();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = new Prefs(this);
        createChannel();
        registerReceiver(refreshRx, new IntentFilter(ACTION_REFRESH), RECEIVER_NOT_EXPORTED);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundCompat();

        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            shutdown();
            return START_NOT_STICKY;
        }

        if (!Settings.canDrawOverlays(this)) {
            // Can't float yet — send them to the grant screen.
            Intent go = new Intent(this, MainActivity.class);
            go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            go.putExtra("need_overlay", true);
            startActivity(go);
            return START_NOT_STICKY;
        }

        syncDot();

        if (ACTION_SHOW.equals(action) || ACTION_TOGGLE.equals(action)) {
            if (panelShown && ACTION_TOGGLE.equals(action)) hidePanel();
            else showPanel();
        } else if (ACTION_HIDE.equals(action)) {
            hidePanel();
        } else if (ACTION_INGEST.equals(action)) {
            showPanel();
            if (panel != null) panel.ingestText(intent.getStringExtra(EXTRA_TEXT));
        } else if (action == null) {
            if (!panelShown) showPanel();
        }
        return START_STICKY;
    }

    // --------------------------------------------------------------- windows

    private void syncDot() {
        boolean want = prefs.dotEnabled();
        if (want && !dotShown) addDot();
        else if (!want && dotShown) removeDot();
    }

    private void addDot() {
        if (wm == null || dotShown) return;

        FrameLayout holder = new FrameLayout(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0xF21A0A12);
        ring.setStroke((int) Ui.dp(this, 2), Themes.resolve(prefs).accent);
        holder.setBackground(ring);

        ImageView iv = new ImageView(this);
        iv.setImageResource(R.mipmap.dot_art);
        int pad = (int) Ui.dp(this, 7);
        holder.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        holder.setPadding(pad, pad, pad, pad);

        int size = (int) Ui.dp(this, 52);
        dotLp = new WindowManager.LayoutParams(
                size, size,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT);
        dotLp.gravity = Gravity.TOP | Gravity.START;
        int sx = getResources().getDisplayMetrics().widthPixels;
        int sy = getResources().getDisplayMetrics().heightPixels;
        dotLp.x = prefs.dotX() < 0 ? sx - size - (int) Ui.dp(this, 8) : Math.min(prefs.dotX(), sx - size);
        dotLp.y = Math.max(0, Math.min(prefs.dotY(), sy - size));

        holder.setOnTouchListener(new DotTouch());
        dot = holder;
        try {
            wm.addView(dot, dotLp);
            dotShown = true;
        } catch (Exception e) {
            dot = null;
            dotShown = false;
        }
    }

    private void removeDot() {
        if (dot != null && dotShown) {
            try { wm.removeView(dot); } catch (Exception ignored) {}
        }
        dot = null;
        dotShown = false;
    }

    private void showPanel() {
        if (wm == null || panelShown) return;

        panel = new PanelView(this, this);
        panelLp = new WindowManager.LayoutParams(
                panelWidth(), panelHeight(),
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                android.graphics.PixelFormat.TRANSLUCENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.x = Math.max(0, prefs.panelX() < 0 ? dp(8) : prefs.panelX());
        panelLp.y = Math.max(topInset(), prefs.panelY());

        if (!prefs.pinned()) {
            panelLp.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
            panel.setOnTouchListener((v, e) -> {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                    // A tap on the floating dot is also "outside" the panel.
                    // Letting it hide the panel here would race the dot's own
                    // toggle and leave the panel flickering back open.
                    if (hitsDot(e.getRawX(), e.getRawY())) return false;
                    if (!prefs.pinned()) hidePanel();
                    return true;
                }
                return false;
            });
        }

        try {
            wm.addView(panel, panelLp);
            panelShown = true;
        } catch (Exception e) {
            panel = null;
            panelShown = false;
        }
    }

    private void hidePanel() {
        if (panel != null && panelShown) {
            prefs.panelPos(panelLp.x, panelLp.y);
            try { wm.removeView(panel); } catch (Exception ignored) {}
        }
        panel = null;
        panelShown = false;
    }

    private boolean hitsDot(float rawX, float rawY) {
        if (dot == null || dotLp == null) return false;
        return rawX >= dotLp.x && rawX <= dotLp.x + dotLp.width
                && rawY >= dotLp.y && rawY <= dotLp.y + dotLp.height;
    }

    private int dp(float v) { return Math.round(Ui.dp(this, v)); }

    private int panelWidth() {
        int screen = getResources().getDisplayMetrics().widthPixels;
        int stored = prefs.panelW();
        if (stored > 0) return Math.min(stored, screen);
        return Math.round(screen * (prefs.widthPct() / 100f));
    }

    /** Height of the status bar (plus cutout), even on a full-screen app. */
    private int topInset() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowMetrics m = wm.getCurrentWindowMetrics();
                android.graphics.Insets in = m.getWindowInsets()
                        .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()
                                | WindowInsets.Type.displayCutout());
                return in.top;
            }
        } catch (Exception ignored) {}
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : dp(24);
    }

    /**
     * The width slider moves the height with it. A narrower panel that keeps
     * its old height just turns every key into a skyscraper, so the height is
     * scaled by the same factor and clamped to the panel's own floor.
     */
    private void applyWidthPref() {
        if (panel == null || panelLp == null) return;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int wantW = Math.round(screenW * (prefs.widthPct() / 100f));
        if (panelLp.width <= 0 || wantW == panelLp.width) return;
        float k = wantW / (float) panelLp.width;
        int minH = panel.minPanelHeight();
        int maxH = Math.max(minH, screenH - panelLp.y - dp(8));
        int wantH = Math.max(minH, Math.min(Math.round(panelLp.height * k), maxH));
        panelLp.width = wantW;
        panelLp.height = wantH;
        panelLp.x = Math.min(panelLp.x, Math.max(0, screenW - wantW));
        prefs.panelSize(wantW, wantH);
        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) {}
    }

    private int panelHeight() {
        int screen = getResources().getDisplayMetrics().heightPixels;
        int stored = prefs.panelH();
        int cap = screen - dp(40);
        if (stored > 0) {
            // The width slider must cinch the height even while the panel is
            // folded away: keep the shape the user last dragged out.
            int storedW = prefs.panelW();
            int wantW = panelWidth();
            if (storedW > 0 && storedW != wantW) {
                int scaled = Math.round(stored * (wantW / (float) storedW));
                int minH = panel != null ? panel.minPanelHeight() : dp(220);
                stored = Math.max(minH, scaled);
            }
            return Math.min(stored, cap);
        }
        // Tall enough that the keypad never squeezes to a sliver: follow the
        // panel width's natural aspect. Without a keypad there's far less to fit.
        int want = prefs.keypad()
                ? Math.max(Math.round(panelWidth() * 0.52f), dp(560))
                : Math.max(Math.round(panelWidth() * 0.42f), dp(220));
        return Math.min(want, cap);
    }

    // ------------------------------------------------------------ dot gestures

    /** Real display size, including anything the window metrics know about. */
    private int[] screenSize() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.graphics.Rect b = wm.getCurrentWindowMetrics().getBounds();
                if (b.width() > 0 && b.height() > 0) return new int[] { b.width(), b.height() };
            } catch (Exception ignored) {}
        }
        return new int[] { getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels };
    }

    private int navBarHeight() {
        int id = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        if (id > 0) {
            try { return getResources().getDimensionPixelSize(id); } catch (Exception ignored) {}
        }
        return dp(48);
    }

    private class DismissTarget extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean armed;

        DismissTarget(Context c) { super(c); }

        void setArmed(boolean a) {
            if (armed == a) return;
            armed = a;
            animate().scaleX(a ? 0.88f : 1f).scaleY(a ? 0.88f : 1f)
                    .setDuration(110).start();
            invalidate();
        }

        @Override protected void onDraw(Canvas cv) {
            int accent = Themes.resolve(prefs).accent;
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - dp(3);

            p.setStyle(Paint.Style.FILL);
            p.setColor(armed ? accent : 0xCC161019);
            cv.drawCircle(cx, cy, r, p);

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(armed ? 0xFFFFFFFF : Themes.alpha(accent, 0.55f));
            cv.drawCircle(cx, cy, r, p);

            p.setStrokeWidth(dp(3));
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(armed ? 0xFF140A11 : 0xFFEDE7F0);
            float k = r * 0.40f;
            cv.drawLine(cx - k, cy - k, cx + k, cy + k, p);
            cv.drawLine(cx + k, cy - k, cx - k, cy + k, p);
        }
    }

    private void showDismissTarget() {
        if (dismissTarget != null || wm == null) return;
        int[] s = screenSize();
        int size = dp(58);
        dismissLp = new WindowManager.LayoutParams(
                size, size,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT);
        dismissLp.gravity = Gravity.TOP | Gravity.START;
        dismissLp.x = (s[0] - size) / 2;
        dismissLp.y = s[1] - navBarHeight() - size - dp(26);

        DismissTarget t = new DismissTarget(this);
        dismissArmed = false;
        try {
            wm.addView(t, dismissLp);
            dismissTarget = t;
            t.setAlpha(0f);
            t.setScaleX(0.55f);
            t.setScaleY(0.55f);
            t.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140).start();
        } catch (Exception e) {
            dismissTarget = null;
        }
    }

    private void hideDismissTarget() {
        final DismissTarget t = dismissTarget;
        dismissTarget = null;
        dismissArmed = false;
        dismissLp = null;
        if (t == null) return;
        try {
            t.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(110)
                    .withEndAction(() -> {
                        try { wm.removeView(t); } catch (Exception ignored) {}
                    }).start();
        } catch (Exception e) {
            try { wm.removeView(t); } catch (Exception ignored) {}
        }
    }

    private boolean overDismissTarget() {
        if (dismissLp == null || dotLp == null) return false;
        float dx = (dotLp.x + dotLp.width / 2f) - (dismissLp.x + dismissLp.width / 2f);
        float dy = (dotLp.y + dotLp.height / 2f) - (dismissLp.y + dismissLp.height / 2f);
        return Math.hypot(dx, dy) < dp(50);
    }

    private class DotTouch implements View.OnTouchListener {
        private float downRawX, downRawY;
        private int startX, startY;
        private long downTime;
        private boolean moved;
        private VelocityTracker vt;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX();
                    downRawY = e.getRawY();
                    startX = dotLp.x;
                    startY = dotLp.y;
                    downTime = System.currentTimeMillis();
                    moved = false;
                    vt = VelocityTracker.obtain();
                    if (vt != null) vt.addMovement(e);
                    if (dot != null) dot.animate().scaleX(0.94f).scaleY(0.94f)
                            .setDuration(90).start();
                    return true;

                case MotionEvent.ACTION_MOVE: {
                    if (vt != null) vt.addMovement(e);
                    float dx = e.getRawX() - downRawX;
                    float dy = e.getRawY() - downRawY;
                    if (!moved && (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6))) {
                        moved = true;
                        showDismissTarget();
                    }
                    if (!moved) return true;

                    int[] s = screenSize();
                    dotLp.x = Math.max(-dotLp.width / 3,
                            Math.min(Math.round(startX + dx), s[0] - dp(10)));
                    dotLp.y = Math.max(0, Math.min(Math.round(startY + dy), s[1] - dp(10)));
                    try { wm.updateViewLayout(dot, dotLp); } catch (Exception ignored) {}

                    boolean armed = overDismissTarget();
                    if (armed != dismissArmed) {
                        dismissArmed = armed;
                        if (dismissTarget != null) dismissTarget.setArmed(armed);
                    }
                    return true;
                }

                case MotionEvent.ACTION_UP: {
                    long held = System.currentTimeMillis() - downTime;
                    float vx = 0f, vy = 0f;
                    if (vt != null) {
                        vt.addMovement(e);
                        vt.computeCurrentVelocity(1000, dp(7000));
                        vx = vt.getXVelocity();
                        vy = vt.getYVelocity();
                        vt.recycle();
                        vt = null;
                    }
                    if (dot != null) dot.animate().scaleX(1f).scaleY(1f)
                            .setDuration(110).start();

                    if (!moved && held < 350) {
                        hideDismissTarget();
                        if (panelShown) hidePanel(); else showPanel();
                        return true;
                    }
                    if (dismissArmed) {
                        swallowIntoDismiss();
                        return true;
                    }
                    hideDismissTarget();

                    int[] s = screenSize();
                    boolean flickedDown = vy > 3600f && dotLp.y > s[1] * 0.55f;
                    if (flickedDown) {
                        flingAway();
                        return true;
                    }
                    snapToEdge(vx, vy);
                    return true;
                }

                default:
                    return false;
            }
        }
    }

    /** Drop the dot into the bin: shrinks, fades, service stops. */
    private void swallowIntoDismiss() {
        if (dot == null || dismissLp == null) {
            hideDismissTarget();
            stopSelf();
            return;
        }
        final int x0 = dotLp.x, y0 = dotLp.y;
        final int tx = dismissLp.x + (dismissLp.width - dotLp.width) / 2;
        final int ty = dismissLp.y + (dismissLp.height - dotLp.height) / 2;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(170);
        a.addUpdateListener(an -> {
            if (dot == null) return;
            float t = (float) an.getAnimatedValue();
            dotLp.x = Math.round(x0 + (tx - x0) * t);
            dotLp.y = Math.round(y0 + (ty - y0) * t);
            dot.setScaleX(1f - 0.8f * t);
            dot.setScaleY(1f - 0.8f * t);
            dot.setAlpha(1f - t);
            try { wm.updateViewLayout(dot, dotLp); } catch (Exception ignored) {}
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                hideDismissTarget();
                stopSelf();
            }
        });
        a.start();
    }

    private void flingAway() {
        if (dot == null) return;
        hideDismissTarget();
        final int targetY = screenSize()[1] + dotLp.height;
        ValueAnimator a = ValueAnimator.ofInt(dotLp.y, targetY);
        a.setDuration(160);
        a.addUpdateListener(an -> {
            if (dot == null) return;
            dotLp.y = (int) an.getAnimatedValue();
            dot.setAlpha(Math.max(0f, 1f - (dotLp.y / (float) targetY) * 0.6f));
            try { wm.updateViewLayout(dot, dotLp); } catch (Exception ignored) {}
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                stopSelf();
            }
        });
        a.start();
    }

    private void snapToEdge() { snapToEdge(0f, 0f); }

    /** Nearest edge, then settle there on a spring — bubbles, not a linear slide. */
    private void snapToEdge(float vx, float vy) {
        if (dot == null) return;
        int[] s = screenSize();
        int margin = dp(6);
        int targetX = (dotLp.x + dotLp.width / 2) < s[0] / 2
                ? margin : s[0] - dotLp.width - margin;
        int targetY = Math.max(dp(4), Math.min(dotLp.y, s[1] - dotLp.height - dp(4)));
        springTo(targetX, targetY, vx, vy);
    }

    /**
     * Critically damped spring, solved in closed form so the frame rate doesn't
     * change the feel: x(t) = T + (d + (v + w d) t) e^(-w t).
     */
    private void springTo(final int targetX, final int targetY, final float vx, final float vy) {
        if (dot == null) return;
        final int x0 = dotLp.x, y0 = dotLp.y;
        final float dx0 = x0 - targetX, dy0 = y0 - targetY;
        final float w = 16f;
        final int[] s = screenSize();
        final long t0 = SystemClock.uptimeMillis();

        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(650);
        a.setInterpolator(new android.view.animation.LinearInterpolator());
        a.addUpdateListener(an -> {
            if (dot == null) return;
            float t = (SystemClock.uptimeMillis() - t0) / 1000f;
            float ex = (float) Math.exp(-w * t);
            int nx = Math.round(targetX + (dx0 + (vx + w * dx0) * t) * ex);
            int ny = Math.round(targetY + (dy0 + (vy + w * dy0) * t) * ex);
            dotLp.x = Math.max(-dotLp.width / 2, Math.min(nx, s[0] - dp(4)));
            dotLp.y = Math.max(-dotLp.height / 2, Math.min(ny, s[1] - dp(4)));
            try { wm.updateViewLayout(dot, dotLp); } catch (Exception ignored) {}
        });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (dot == null) return;
                dotLp.x = targetX;
                dotLp.y = targetY;
                try { wm.updateViewLayout(dot, dotLp); } catch (Exception ignored) {}
                prefs.dotPos(targetX, targetY);
            }
        });
        a.start();
    }

    // -------------------------------------------------------------- Host API

    @Override public boolean isFloating() { return true; }

    @Override public void onClosePanel() {
        hidePanel();
        if (!prefs.dotEnabled()) stopSelf();
    }

    /**
     * The panel is normally FLAG_NOT_FOCUSABLE so it never steals focus from the
     * app underneath. Typing into the system-keyboard field needs real focus, so
     * flip the flag for as long as that field is focused.
     */
    @Override public void onIme(boolean want) {
        if (panelLp == null) return;
        int flag = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        boolean has = (panelLp.flags & flag) == 0;
        if (want == has) return;
        if (want) {
            panelLp.flags &= ~flag;
            panelLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE;
        } else {
            panelLp.flags |= flag;
        }
        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) {}
    }

    @Override public void onMinimizePanel() { hidePanel(); }

    @Override public void onOpenSettings(String focus) {
        // fold back to the dot, then open settings at the right section
        hidePanel();
        Intent i = new Intent(this, SettingsActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (focus != null && !focus.isEmpty()) i.putExtra(SettingsActivity.EXTRA_FOCUS, focus);
        startActivity(i);
    }

    /** Drag the floating window by its chrome. */
    @Override public void onMovePanel(int dx, int dy) {
        if (panelLp == null) return;
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        panelLp.x = Math.max(-panelLp.width / 3, Math.min(panelLp.x + dx, sw - panelLp.width / 2));
        // Never let the chrome slide under the status bar / cutout.
        panelLp.y = Math.max(topInset(), Math.min(panelLp.y + dy, sh - dp(48)));
        prefs.panelPos(panelLp.x, panelLp.y);
        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) {}
    }

    @Override public void onResizeBy(int dw, int dh) {
        if (panelLp == null) return;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int minW = panel != null ? panel.minPanelWidth() : dp(168);
        int minH = panel != null ? panel.minPanelHeight() : dp(220);
        // Clamp against the room left from where the panel actually sits, not
        // the raw screen: with y=90 the old screenH-dp(24) limit still ran the
        // bottom edge off the display and cut the pad off.
        int maxW = Math.max(minW, screenW - panelLp.x - dp(8));
        int maxH = Math.max(minH, screenH - panelLp.y - dp(8));
        int nw = Math.max(minW, Math.min(panelLp.width + dw, maxW));
        int nh = Math.max(minH, Math.min(panelLp.height + dh, maxH));
        if (PanelView.DBG) android.util.Log.i("QS", "resize d=" + dw + "," + dh
                + " min=" + minW + "x" + minH + " -> " + nw + "x" + nh);
        if (nw == panelLp.width && nh == panelLp.height) return;
        panelLp.width = nw;
        panelLp.height = nh;
        panelLp.x = Math.min(panelLp.x, screenW - nw);
        panelLp.y = Math.min(panelLp.y, screenH - nh);
        prefs.panelSize(nw, nh);
        try { wm.updateViewLayout(panel, panelLp); } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------ foreground

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHAN, "Quick Shot",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Floating calculator");
        ch.setShowBadge(false);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);
    }

    private void startForegroundCompat() {
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent close = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        PendingIntent pc = PendingIntent.getService(this, 1, close,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent show = new Intent(this, OverlayService.class).setAction(ACTION_SHOW);
        PendingIntent ps = PendingIntent.getService(this, 2, show,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHAN)
                .setSmallIcon(R.mipmap.ic_launcher_mono)
                .setContentTitle("Daisy's Quick Shot")
                .setContentText("Calculator is on standby")
                .setContentIntent(pi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher_mono),
                        "Show", ps).build())
                .addAction(new Notification.Action.Builder(
                        android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher_mono),
                        "Close", pc).build())
                .build();
    }

    private void shutdown() {
        hidePanel();
        removeDot();
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        try { unregisterReceiver(refreshRx); } catch (Exception ignored) {}
        hidePanel();
        hideDismissTarget();
        removeDot();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
