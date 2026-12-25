package fr.perso.bgtracker;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;

/** Accueil sur Android : acces aux journaux (connexion integree ou Shizuku) et affichage par-dessus le jeu. */
public class MainActivity extends Home implements Shizuku.OnBinderReceivedListener, Shizuku.OnBinderDeadListener, Shizuku.OnRequestPermissionResultListener {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); Shizuku.addBinderReceivedListenerSticky(this); Shizuku.addBinderDeadListener(this); Shizuku.addRequestPermissionResultListener(this); }
    @Override protected void onDestroy() { Shizuku.removeBinderReceivedListener(this); Shizuku.removeBinderDeadListener(this); Shizuku.removeRequestPermissionResultListener(this); if (isFinishing() && OverlayService.instance == null) Direct.release(this); super.onDestroy(); }
    public void onBinderReceived() { refresh(); }
    public void onBinderDead() { hs = ""; refresh(); }
    public void onRequestPermissionResult(int code, int result) { refresh(); }
    @Override protected void refresh() { super.refresh(); if (Hs.granted()) background(null, false); else if (Direct.paired(this) && !linking) link(); }
    // ---- connexion integree
    private boolean linking;
    private void link() {
        linking = true; draw(); new Thread() { @Override public void run() { final boolean ok = Direct.connect(MainActivity.this, true); Ui.MAIN.post(new Runnable() { public void run() { linking = false; msg = ok ? "" : "Connexion impossible : " + Direct.error + "."; if (ok) background(null, false); if (visible) draw(); } }); } }.start();
    }
    private void pair() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7); return; }
        try { startService(new Intent(this, PairService.class)); startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key", "toggle_adb_wireless")); } catch (Throwable t) { msg = "Options pour les développeurs introuvables. Active-les : Paramètres > À propos de l'appareil > Informations logicielles, touche 7 fois « Numéro de version »."; draw(); }
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { if (code != 7) return; if (r.length > 0 && r[0] == 0) pair(); else { msg = "Sans les notifications, impossible d'entrer le code. Autorise-les dans les réglages de BG Tracker."; draw(); } }
    private void access(LinearLayout to, boolean shizuku) {
        LinearLayout c = panel(to, "•  Accès à l'appareil"); if (linking) { line(c, "Connexion en cours…"); return; } boolean known = Direct.paired(this);
        if (Build.VERSION.SDK_INT >= 30) {
            if (known) { line(c, "Appareil déjà associé. Il faut juste que le Wi-Fi soit connecté."); c.addView(Ui.button(this, "Reconnecter", new View.OnClickListener() { public void onClick(View v) { link(); } }, true), Ui.row(this, 10));
                final EditText e = new EditText(this); e.setHint("Port affiché dans Débogage sans fil"); e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); e.setTextColor(Ui.TXT); e.setHintTextColor(Ui.DIM); c.addView(e, Ui.row(this, 10)); c.addView(Ui.button(this, "Essayer ce port", new View.OnClickListener() { public void onClick(View v) { try { Direct.prefs(MainActivity.this).edit().putInt("port", Integer.parseInt(e.getText().toString().trim())).apply(); link(); } catch (NumberFormatException x) { msg = "Entre le nombre après les deux-points, par exemple 37251."; draw(); } } }, false), Ui.row(this, 6)); }
            else { line(c, "À faire une seule fois, sans Shizuku :"); line(c, "1. Touche le bouton : les options pour les développeurs s'ouvrent."); line(c, "2. Active « Débogage sans fil » (Wireless debugging), puis ouvre-le."); line(c, "3. Touche « Associer avec un code » (Pair device with pairing code)."); line(c, "4. Sans fermer cette fenêtre, baisse les notifications et entre le code dans celle de BG Tracker."); }
            c.addView(Ui.button(this, known ? "Refaire l'association" : "Connecter l'appareil", new View.OnClickListener() { public void onClick(View v) { pair(); } }, !known), Ui.row(this, 12));
        }
        c.addView(Ui.button(this, shizuku ? "Autoriser dans Shizuku" : "Utiliser Shizuku à la place", new View.OnClickListener() { public void onClick(View v) { if (!Hs.running()) { launch("moe.shizuku.privileged.api"); return; } try { if (Shizuku.shouldShowRequestPermissionRationale()) { msg = "Accès refusé auparavant : active BG Tracker dans la liste des applis de Shizuku."; draw(); } else Shizuku.requestPermission(1); } catch (Throwable t) { msg = "Erreur : " + t; draw(); } } }, false), Ui.row(this, 8));
    }
    boolean ready() { return Hs.granted() && Settings.canDrawOverlays(this); }
    String note() { return Direct.on() ? "Tout est prêt, sans Shizuku." : "Tout est prêt."; }
    boolean setup(LinearLayout to) {
        boolean ok = Hs.granted(), over = Settings.canDrawOverlays(this), log = hs.contains("L") && hs.contains("S"); if (ok && over && (log || hs.length() == 0)) return true;
        if (ok) step(to, "Accès à l'appareil" + (Direct.on() ? ", connexion intégrée" : ", par Shizuku"), true, "", null, null); else access(to, Hs.running());
        step(to, "Affichage par-dessus le jeu", over, "Autorise BG Tracker à s'afficher par-dessus les autres applis.", "Autoriser", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); } });
        step(to, "Journal de Hearthstone prêt", log, "Active le journal et enlève sa limite de taille. Relance ensuite Hearthstone.", ok ? "Préparer" : null, new View.OnClickListener() { public void onClick(View v) { background("Journal prêt. Ferme complètement Hearthstone puis relance-le.", true); } }); return false;
    }
    String playLabel() { return "Ouvrir Hearthstone"; } void play() { launch(Hs.PKG); }
    void platform(LinearLayout to) { if (!Hs.granted() || Direct.paired(this) || Build.VERSION.SDK_INT < 30) return; LinearLayout c = panel(to, "Se passer de Shizuku"); dim(c, "BG Tracker peut se connecter tout seul grâce au débogage sans fil."); button(c, "Voir comment faire", false, 10, new View.OnClickListener() { public void onClick(View v) { new android.app.AlertDialog.Builder(MainActivity.this).setTitle(Lang.tr("Se passer de Shizuku")).setMessage(Lang.tr("1. Dans les options pour les développeurs, active « Débogage sans fil » et ouvre-le.\n2. Touche « Associer avec un code ».\n3. Sans fermer cette fenêtre, baisse les notifications et entre le code dans celle de BG Tracker.")).setPositiveButton(Lang.tr("Commencer"), new android.content.DialogInterface.OnClickListener() { public void onClick(android.content.DialogInterface d, int w) { pair(); } }).setNegativeButton(Lang.tr("Plus tard"), null).show(); } }); }
    private void launch(String pkg) { Intent i = getPackageManager().getLaunchIntentForPackage(pkg); if (i == null) { msg = "Appli introuvable : " + pkg; draw(); } else startActivity(i); }
    void diagnose(StringBuilder b) { b.append("\nDirect ").append(Direct.paired(this)).append(' ').append(Direct.on()).append(' ').append(Direct.canSwitch(this)).append(' ').append(Direct.error).append(" / ").append(PairService.state).append("\nShizuku ").append(Hs.running()).append(' ').append(Hs.granted());
    }
}
