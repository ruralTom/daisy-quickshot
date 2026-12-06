package com.daisy.quickshot;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * Pull-down tile. Opens the calculator, either as the app window or as the
 * floating panel depending on the "Tile opens" setting.
 *
 * "Drop you in" means the shade has to get out of the way: both
 * startActivityAndCollapse flavours collapse the panel list and then launch the
 * activity, so you land on the keypad instead of looking at a notification
 * shade. On API 34+ the Intent overload is deprecated, so hand it a
 * PendingIntent instead.
 */
public class QuickShotTile extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile t = getQsTile();
        if (t != null) {
            t.setState(Tile.STATE_INACTIVE);
            t.setLabel("Quick Shot");
            t.updateTile();
        }
    }

    @Override
    public void onClick() {
        boolean floatIt = new Prefs(this).tileFloat();
        Intent i = new Intent(this, floatIt ? FloatLaunch.class : MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        if (Build.VERSION.SDK_INT >= 34) {
            PendingIntent pi = PendingIntent.getActivity(this, 1, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            startActivityAndCollapse(pi);
        } else {
            startActivityAndCollapse(i);
        }

        Tile t = getQsTile();
        if (t != null) {
            t.setState(Tile.STATE_INACTIVE);
            t.updateTile();
        }
    }
}
