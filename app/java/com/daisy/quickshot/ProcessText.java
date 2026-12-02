package com.daisy.quickshot;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

/**
 * Shows up in the long-press text menu as "Quick Shot".
 * Grabs the selected number (or expression) and opens the floating panel with it.
 */
public class ProcessText extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CharSequence cs = getIntent() == null ? null
                : getIntent().getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        String text = cs == null ? "" : cs.toString();

        if (Settings.canDrawOverlays(this)) {
            Intent i = new Intent(this, OverlayService.class)
                    .setAction(OverlayService.ACTION_INGEST)
                    .putExtra(OverlayService.EXTRA_TEXT, text);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        } else {
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("ingest", text);
            i.putExtra("need_overlay", true);
            startActivity(i);
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
