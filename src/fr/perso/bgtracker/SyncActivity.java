package fr.perso.bgtracker;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONObject;

/** Partage des parties entre telephone et tablette : Wi-Fi ou fichier. */
public class SyncActivity extends Activity {
    LinearLayout root; private String msg = ""; private boolean working, alive; private final Runnable mine = new Runnable() { public void run() { if (alive) draw(); } };
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); alive = true; ScrollView s = new ScrollView(this); s.setFillViewport(true); FrameLayout f = new FrameLayout(this); root = Ui.box(this, LinearLayout.VERTICAL); int p = Ui.dp(this, 20); root.setPadding(p, p, p, p);
        f.addView(root, new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels, Ui.dp(this, 640)), -2, Gravity.CENTER_HORIZONTAL)); s.addView(f); setContentView(Screen.safe(this, s)); draw();
    }
    @Override protected void onStart() { super.onStart(); Near.changed = mine; Near.start(this, true, false); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); draw(); }
    @Override protected void onStop() { if (Near.changed == mine) { Near.changed = null; Near.stop(); } super.onStop(); }
    @Override protected void onDestroy() { alive = false; super.onDestroy(); }
    private LinearLayout card(String t) { LinearLayout c = Screen.panel(this, t); root.addView(c, Ui.row(this, 12)); return c; }
    private void line(LinearLayout c, String s, int color) { c.addView(Ui.text(this, s, 14, color, false), Ui.row(this, 6)); }
    void draw() {
        root.removeAllViews(); root.addView(Screen.header(this, "Synchroniser mes parties")); LinearLayout c = card("Par le Wi-Fi");
        if (Near.code.length() > 0) {
            line(c, "Est-ce que " + Near.who + " affiche le même code ?", Ui.TXT); TextView t = Ui.num(this, Near.code, 44, Ui.GOLD); t.setGravity(Gravity.CENTER); c.addView(t, Ui.row(this, 10));
            c.addView(Ui.button(this, "Oui, c'est le même", new View.OnClickListener() { public void onClick(View v) { Near.answer(true); } }, true), Ui.row(this, 10)); c.addView(Ui.button(this, "Non, annuler", new View.OnClickListener() { public void onClick(View v) { Near.answer(false); } }, false), Ui.row(this, 8));
        } else {
            line(c, Near.state, Near.done > 0 && Near.state.startsWith("À jour") ? Ui.GREEN : Ui.GOLD); JSONObject p = Near.peers(this); List<String> ids = new ArrayList<String>(); for (Iterator<String> i = p.keys(); i.hasNext();) ids.add(i.next());
            line(c, ids.isEmpty() ? "Installe BG Tracker sur ton autre appareil, connecte-le au même Wi-Fi et ouvre ce même écran. Un code s'affichera sur les deux : vérifie qu'il est identique." : "Une fois associés, tes appareils se synchronisent tout seuls quand BG Tracker est ouvert sur les deux, sur le même Wi-Fi.", Ui.DIM);
            if (Ui.WIN) line(c, "Rien ne vient ? Windows bloque peut-être BG Tracker : dans « Autoriser une application via le pare-feu Windows », coche-le pour les réseaux privés et publics.", Ui.DIM);
            for (final String id : ids) { JSONObject o = p.optJSONObject(id); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL), b = Ui.box(this, LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER_VERTICAL); b.addView(Ui.text(this, o.optString("name"), 16, Ui.TXT, true)); long last = o.optLong("last"); b.addView(Ui.text(this, last == 0 ? "Jamais synchronisé" : "Dernière synchro : " + new SimpleDateFormat("dd/MM à HH:mm", Locale.FRANCE).format(new Date(last)), 13, Ui.DIM, false)); r.addView(b, Ui.lp(0, -2, 1)); TextView x = Screen.small(this, "Oublier", new View.OnClickListener() { public void onClick(View v) { Near.forget(SyncActivity.this, id); draw(); } }); x.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0); r.addView(x); c.addView(r, Ui.row(this, 12)); }
            if (!ids.isEmpty()) c.addView(Ui.button(this, "Synchroniser maintenant", new View.OnClickListener() { public void onClick(View v) { Near.start(SyncActivity.this, true, true); draw(); } }, true), Ui.row(this, 14));
        }
        c = card("Par un fichier"); line(c, "Si le Wi-Fi ne marche pas : envoie le fichier avec Quick Share, Drive ou un message, puis importe-le sur l'autre appareil. Rien n'est effacé, les parties s'ajoutent.", Ui.DIM); if (msg.length() > 0) line(c, msg, Ui.GOLD);
        c.addView(Ui.button(this, working ? "Un instant…" : "Envoyer mes parties", new View.OnClickListener() { public void onClick(View v) { send(); } }, false), Ui.row(this, 12)); c.addView(Ui.button(this, "Importer un fichier", new View.OnClickListener() { public void onClick(View v) { try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 5); } catch (Throwable t) { msg = "Aucune appli pour choisir un fichier."; draw(); } } }, false), Ui.row(this, 8));
        root.addView(Ui.text(this, "Les parties vont directement d'un appareil à l'autre, chiffrées, sans passer par Internet. Garde le fichier pour toi : il contient ton historique.", 13, Ui.DIM, false), Ui.row(this, 14));
    }
    private void send() {
        if (working) return; working = true; msg = ""; draw(); new Thread("export") { @Override public void run() { String e = null; try { byte[] b = Sync.pack(History.store(SyncActivity.this)); FileOutputStream o = new FileOutputStream(ShareProvider.file(SyncActivity.this)); try { o.write(b); } finally { o.close(); } } catch (Throwable t) { e = "Export impossible : " + t.getMessage(); } final String m = e; Ui.MAIN.post(new Runnable() { public void run() { working = false; if (!alive) return; msg = m == null ? "" : m; draw(); if (m != null) return;
            Intent i = new Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, ShareProvider.URI).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.setClipData(ClipData.newRawUri("", ShareProvider.URI)); startActivity(Intent.createChooser(i, "Envoyer mes parties")); } }); } }.start();
    }
    @Override protected void onActivityResult(int q, int r, final Intent d) {
        if (q != 5 || r != RESULT_OK || d == null || d.getData() == null) return; msg = "Import en cours…"; draw();
        new Thread("import") { @Override public void run() { String m; try { InputStream in = getContentResolver().openInputStream(d.getData()); try { int n = Sync.unpack(History.store(SyncActivity.this), in); m = n == 0 ? "Rien de nouveau : tu avais déjà toutes ces parties." : n + " partie" + (n > 1 ? "s ajoutées." : " ajoutée."); } finally { in.close(); } } catch (Throwable t) { m = "Import impossible : " + t.getMessage() + "."; } final String x = m; Ui.MAIN.post(new Runnable() { public void run() { msg = x; if (alive) draw(); } }); } }.start();
    }
}
