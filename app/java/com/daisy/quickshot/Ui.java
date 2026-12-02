package com.daisy.quickshot;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small view helpers. Deliberately dependency-free. */
public final class Ui {

    private Ui() {}

    public static float dp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    public static int dpi(Context c, float v) {
        return Math.round(dp(c, v));
    }

    /** Rounded rect background with ripple. */
    public static GradientDrawable round(int fill, float radius, int strokeColor, float strokeW) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(radius);
        if (strokeW > 0) d.setStroke(Math.max(1, Math.round(strokeW)), strokeColor);
        return d;
    }

    public static RippleDrawable ripple(Context c, int fill, float radius, int rippleColor) {
        GradientDrawable base = round(fill, radius, 0, 0);
        GradientDrawable mask = round(Color.WHITE, radius, 0, 0);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), base, mask);
    }

    public static TextView label(Context c, String text, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.weight = weight;
        return p;
    }

    public static void pad(View v, Context c, float l, float t, float r, float b) {
        v.setPadding(dpi(c, l), dpi(c, t), dpi(c, r), dpi(c, b));
    }

    public static void margins(View v, Context c, float l, float t, float r, float b) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) raw;
            p.setMargins(dpi(c, l), dpi(c, t), dpi(c, r), dpi(c, b));
            v.setLayoutParams(p);
        }
    }

    public static LinearLayout.LayoutParams weighted(int wDp, int hDp, float weight, Context c,
                                                     float ml, float mt, float mr, float mb) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                wDp < 0 ? wDp : dpi(c, wDp), hDp < 0 ? hDp : dpi(c, hDp), weight);
        p.setMargins(dpi(c, ml), dpi(c, mt), dpi(c, mr), dpi(c, mb));
        return p;
    }

    /** Soft multi-ring drop shadow. Cheap fake blur, hardware-accelerated safe. */
    public static void drawSoftShadow(Canvas c, RectF box, float radius, int color, int rings) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        for (int i = rings; i >= 1; i--) {
            float grow = i * (radius * 0.16f);
            int a = Math.round(8 + (rings - i) * 7f);
            p.setColor((color & 0x00FFFFFF) | (Math.min(255, a) << 24));
            RectF r = new RectF(box);
            r.inset(-grow, -grow);
            c.drawRoundRect(r, radius + grow, radius + grow, p);
        }
    }

    public static Path roundedPath(RectF r, float rad) {
        Path p = new Path();
        p.addRoundRect(r, rad, rad, Path.Direction.CW);
        return p;
    }

    public static int blend(int a, int b, float t) {
        return Color.rgb(
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
}
