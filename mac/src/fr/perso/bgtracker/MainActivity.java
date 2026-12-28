package fr.perso.bgtracker;

import android.content.*;
import android.view.*;
import android.widget.*;
import java.io.File;

/** Accueil sur Mac : les journaux sont de simples fichiers dans le dossier du jeu. */
public class MainActivity extends Home {
    @Override protected void refresh() { super.refresh(); background(null, false); }
    boolean ready() { return Hs.granted(); } String note() { return "Tout est prêt."; }
    private final View.OnClickListener choose = new View.OnClickListener() { public void onClick(View v) { startActivityForResult(new Intent(), 3); } };
    boolean setup(LinearLayout to) {
        boolean ok = Hs.granted(), log = hs.contains("L") && hs.contains("S"); if (ok && (log || hs.length() == 0)) return true;
        step(to, "Dossier de Hearthstone", ok, mac.Win.ON ? "Je ne le trouve pas à l'endroit habituel. Lance Hearthstone, ou choisis le fichier Hearthstone.exe dans le dossier du jeu." : "Je ne le trouve pas dans Applications. Choisis le fichier Hearthstone.app dans le dossier du jeu.", "Choisir", choose);
        step(to, "Journal de Hearthstone prêt", log, "Active le journal et enlève sa limite de taille. Relance ensuite Hearthstone.", ok ? "Préparer" : null, new View.OnClickListener() { public void onClick(View v) { background("Journal prêt. Quitte complètement Hearthstone puis relance-le.", true); } }); return false;
    }
    @Override protected void onActivityResult(int code, int r, Intent d) { File f = new File(d.getData().toString()); Hs.dir((f.getName().endsWith(".app") || !f.isDirectory() ? f.getParentFile() : f).getPath()); refresh(); }
    String playLabel() { return "Ouvrir Battle.net"; }
    void play() { new Thread() { @Override public void run() { final String e = mac.Win.ON ? mac.Win.open("open", "battlenet://WTCG", null) ? "" : "non" : Hs.out("/usr/bin/open", "-a", "Battle.net"); if (e.length() > 0) Ui.MAIN.post(new Runnable() { public void run() { msg = "Battle.net introuvable, ouvre-le toi-même."; draw(); } }); } }.start(); }
    void platform(LinearLayout to) { LinearLayout c = panel(to, "Dossier de Hearthstone"); dim(c, Hs.dir().getPath()); button(c, "Changer", false, 10, choose); }
    void diagnose(StringBuilder b) { b.append(mac.Win.ON ? "\nWindows " : "\nmacOS ").append(System.getProperty("os.version")).append(" ").append(System.getProperty("os.arch")).append("\nPlein écran ").append(mac.Win.ON ? mac.Win.panels + " " + mac.Screen.area() : mac.Cocoa.state).append("\nPremier plan ").append(Hs.front).append("\nDossier ").append(Hs.dir()); try { String t = Stats.text(new File(mac.Win.ON ? mac.Main.data() + "/sortie.log" : System.getProperty("user.home") + "/Library/Logs/BG Tracker.log")); b.append("\nSortie :\n").append(t.substring(Math.max(0, t.length() - 3000))); } catch (Exception ignored) { } }
}
