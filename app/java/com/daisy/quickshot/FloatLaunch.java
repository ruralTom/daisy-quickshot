package com.daisy.quickshot;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

/**
 * Door the Quick Settings tile opens when it is set to float instead of
 * opening the app window.
 *
 * The tile can only collapse the shade by launching an activity
 * ({@code startActivityAndCollapse}), and a service start leaves the shade
 * sitting on top of the overlay. So the tile launches this: invisible, finishes
 * immediately, and leaves the panel behind. Without overlay permission it
 * forwards to the app window, which knows how to ask for it.
 */
public class FloatLaunch extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Settings.canDrawOverlays(this)) {
            Intent i = new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_SHOW);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        } else {
            Intent i = new Intent(this, MainActivity.class)
                    .putExtra("need_overlay", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
