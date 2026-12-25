package fr.perso.bgtracker;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.regex.*;

/** Demande le code a 6 chiffres dans une notification : quitter les reglages ferait disparaitre le code. */
public class PairService extends Service {
    static final String CODE = "code"; static volatile String state = ""; private volatile int port; private volatile boolean stop, busy; private Thread search;
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onCreate() {
        super.onCreate(); state = "recherche"; try { startForeground(2, note("Ouvre « Associer avec un code »", "Options développeurs > Débogage sans fil > Associer l'appareil avec un code (Pair device with pairing code)", false)); } catch (Throwable t) { state = "Erreur : " + t; stopSelf(); return; }
        search = new Thread("association") { @Override public void run() { try { long end = System.currentTimeMillis() + 600000; while (!stop && System.currentTimeMillis() < end) { int p = Direct.find(PairService.this, Direct.PAIR, 20000); if (stop) return; if (p > 0 && p != port && !busy) { port = p; show(note("Entre le code à 6 chiffres", "Touche « Entrer le code » ici, sans fermer la fenêtre qui l'affiche.", true)); } Thread.sleep(1500); } if (!stop) finish("Association abandonnée : aucun code entré.", false); } catch (InterruptedException ignored) { } catch (Throwable t) { finish("Recherche impossible : " + t, false); } } }; search.start();
    }
    @Override public int onStartCommand(Intent i, int f, int id) { Bundle b = i == null ? null : RemoteInput.getResultsFromIntent(i); CharSequence c = b == null ? null : b.getCharSequence(CODE); if (c != null) enter(c.toString()); return START_NOT_STICKY; }
    @Override public void onDestroy() { stop = true; if (search != null) search.interrupt(); super.onDestroy(); }
    /** "482913", ou "482913 37251" pour donner aussi le port si l'appareil ne l'annonce pas. */
    private void enter(String s) {
        final Matcher m = Pattern.compile("^\\s*(\\d{3})\\s?(\\d{3})(?:\\D+(\\d{4,5}))?\\s*$").matcher(s); if (!m.matches()) { show(note("Code à 6 chiffres attendu", "Réessaie avec les chiffres affichés par l'appareil.", true)); return; } if (busy) return; busy = true; final int p = m.group(3) != null ? Integer.parseInt(m.group(3)) : port; show(note("Association en cours…", "", false));
        new Thread() { @Override public void run() {
            try { Direct.pair(PairService.this, p, m.group(1) + m.group(2)); } catch (Adb.BadCode e) { busy = false; port = 0; show(note("Code refusé", "Ouvre une nouvelle fenêtre de code dans les réglages, puis réessaie.", true)); return; } catch (Throwable t) { busy = false; port = 0; show(note("Association ratée", "" + t.getMessage() + ". Rouvre la fenêtre de code et réessaie.", true)); return; }
            boolean ok = Direct.connect(PairService.this, true); finish(ok ? "Connecté. Reviens dans BG Tracker." : "Associé, mais connexion impossible : " + Direct.error, ok);
        } }.start();
    }
    private void finish(String text, boolean ok) { state = ok ? "ok" : text; stop = true; stopForeground(true); show(note(ok ? "BG Tracker est connecté" : "Association", text, false)); stopSelf(); }
    private void show(Notification n) { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(2, n); }
    private Notification note(String title, String text, boolean ask) {
        title = Lang.tr(title); text = Lang.tr(text); Notification.Builder b = new Notification.Builder(this).setSmallIcon(R.mipmap.ic_launcher).setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setOngoing(ask).setPriority(Notification.PRIORITY_HIGH).setContentIntent(PendingIntent.getActivity(this, 3, new Intent(this, MainActivity.class), 1 << 26));
        try { Class<?> ch = Class.forName("android.app.NotificationChannel"); Object o = ch.getConstructor(String.class, CharSequence.class, int.class).newInstance("pair", Lang.tr("Association avec l'appareil"), 4); NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(getSystemService(NOTIFICATION_SERVICE), o); Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "pair"); } catch (Exception e) { Hs.lastError = "notification : " + e; }
        if (ask) b.addAction(new Notification.Action.Builder(R.mipmap.ic_launcher, Lang.tr("Entrer le code"), PendingIntent.getService(this, 4, new Intent(this, PairService.class), (Build.VERSION.SDK_INT >= 31 ? 1 << 25 : 0) | PendingIntent.FLAG_UPDATE_CURRENT)).addRemoteInput(new RemoteInput.Builder(CODE).setLabel(Lang.tr("Code à 6 chiffres")).build()).build());
        return b.build();
    }
}
