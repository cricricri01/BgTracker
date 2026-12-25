package fr.perso.bgtracker;

import android.content.*;
import android.os.Build;

/** Apres une mise a jour, relance le tracker s'il tournait. */
public class Restart extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!"android.intent.action.MY_PACKAGE_REPLACED".equals(i.getAction()) || OverlayService.instance != null || !OverlayService.was(c, 15 * 60000)) return;
        try { Intent s = new Intent(c, OverlayService.class); if (Build.VERSION.SDK_INT >= 26) Context.class.getMethod("startForegroundService", Intent.class).invoke(c, s); else c.startService(s); } catch (Throwable t) { Hs.lastError = "relance : " + t; }
    }
}
