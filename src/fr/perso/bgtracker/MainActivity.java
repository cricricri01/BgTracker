package fr.perso.bgtracker;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.File;
import org.json.*;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity implements Shizuku.OnBinderReceivedListener, Shizuku.OnBinderDeadListener, Shizuku.OnRequestPermissionResultListener {
    private LinearLayout root; private String hs = "", msg = ""; private boolean visible, importing; private String opened = ""; private final Runnable mine = new Runnable() { public void run() { if (visible) draw(); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView s = new ScrollView(this); s.setBackgroundColor(0xFF12151A); s.setFillViewport(true); s.setFitsSystemWindows(true); FrameLayout f = new FrameLayout(this);
        root = Ui.box(this, LinearLayout.VERTICAL); int p = Ui.dp(this, 20); root.setPadding(p, p, p, p);
        int w = Math.min(getResources().getDisplayMetrics().widthPixels, Ui.dp(this, 640));
        f.addView(root, new FrameLayout.LayoutParams(w, -2, Gravity.CENTER_HORIZONTAL)); s.addView(f); setContentView(s);
        Shizuku.addBinderReceivedListenerSticky(this); Shizuku.addBinderDeadListener(this); Shizuku.addRequestPermissionResultListener(this);
    }
    @Override protected void onDestroy() { Shizuku.removeBinderReceivedListener(this); Shizuku.removeBinderDeadListener(this); Shizuku.removeRequestPermissionResultListener(this); if (isFinishing() && OverlayService.instance == null) Direct.release(this); super.onDestroy(); }
    @Override protected void onResume() { super.onResume(); visible = true; refresh(); if (Near.peers(this).length() > 0) { Near.changed = mine; Near.start(this, false, false); } }
    @Override protected void onPause() { visible = false; super.onPause(); }
    @Override protected void onStop() { if (Near.changed == mine) { Near.changed = null; Near.stop(); } super.onStop(); }
    public void onBinderReceived() { refresh(); }
    public void onBinderDead() { hs = ""; refresh(); }
    public void onRequestPermissionResult(int code, int result) { refresh(); }

    private void refresh() {
        draw(); Update.check(mine);
        if (Hs.granted()) background(null, false); else if (Direct.paired(this) && !linking) link();
    }
    /** Lance prepare() si demande, puis relit l'etat du dossier Hearthstone. */
    private void background(final String okMessage, final boolean prepare) {
        new Thread() { @Override public void run() {
            String m = msg, r = "";
            try { if (prepare) { String o = Hs.prepare(); m = o.endsWith("OK") ? okMessage : "Échec : " + o; } r = Hs.check(); } catch (Throwable t) { m = "Erreur : " + t; }
            final String fm = m, fr = r;
            Ui.MAIN.post(new Runnable() { public void run() { msg = fm; hs = fr; if (visible) draw(); } });
        } }.start();
    }
    private void step(String title, boolean ok, String detail, String action, View.OnClickListener l) {
        LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); int p = Ui.dp(this, 14); c.setPadding(p, p, p, p); c.setBackground(Ui.round(this, Ui.CARD, 12));
        c.addView(Ui.text(this, (ok ? "✓  " : "•  ") + title, 16, ok ? Ui.GREEN : Ui.TXT, true));
        if (!ok) { c.addView(Ui.text(this, detail, 14, Ui.DIM, false), Ui.row(this, 4)); if (action != null) c.addView(Ui.button(this, action, l, false), Ui.row(this, 10)); }
        root.addView(c, Ui.row(this, 10));
    }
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
    private void line(LinearLayout c, String s) { c.addView(Ui.text(this, s, 14, Ui.TXT, false), Ui.row(this, 6)); }
    private void access(boolean shizuku) {
        LinearLayout c = panel("•  Accès à l'appareil"); if (linking) { line(c, "Connexion en cours…"); return; } boolean known = Direct.paired(this);
        if (Build.VERSION.SDK_INT >= 30) {
            if (known) { line(c, "Appareil déjà associé. Il faut juste que le Wi-Fi soit connecté."); c.addView(Ui.button(this, "Reconnecter", new View.OnClickListener() { public void onClick(View v) { link(); } }, true), Ui.row(this, 10));
                final EditText e = new EditText(this); e.setHint("Port affiché dans Débogage sans fil"); e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); e.setTextColor(Ui.TXT); e.setHintTextColor(Ui.DIM); c.addView(e, Ui.row(this, 10)); c.addView(Ui.button(this, "Essayer ce port", new View.OnClickListener() { public void onClick(View v) { try { Direct.prefs(MainActivity.this).edit().putInt("port", Integer.parseInt(e.getText().toString().trim())).apply(); link(); } catch (NumberFormatException x) { msg = "Entre le nombre après les deux-points, par exemple 37251."; draw(); } } }, false), Ui.row(this, 6)); }
            else { line(c, "À faire une seule fois, sans Shizuku :"); line(c, "1. Touche le bouton : les options pour les développeurs s'ouvrent."); line(c, "2. Active « Débogage sans fil » (Wireless debugging), puis ouvre-le."); line(c, "3. Touche « Associer avec un code » (Pair device with pairing code)."); line(c, "4. Sans fermer cette fenêtre, baisse les notifications et entre le code dans celle de BG Tracker."); }
            c.addView(Ui.button(this, known ? "Refaire l'association" : "Connecter l'appareil", new View.OnClickListener() { public void onClick(View v) { pair(); } }, !known), Ui.row(this, 12));
        }
        c.addView(Ui.button(this, shizuku ? "Autoriser dans Shizuku" : "Utiliser Shizuku à la place", new View.OnClickListener() { public void onClick(View v) { if (!Hs.running()) { launch("moe.shizuku.privileged.api"); return; } try { if (Shizuku.shouldShowRequestPermissionRationale()) { msg = "Accès refusé auparavant : active BG Tracker dans la liste des applis de Shizuku."; draw(); } else Shizuku.requestPermission(1); } catch (Throwable t) { msg = "Erreur : " + t; draw(); } } }, false), Ui.row(this, 8));
    }
    private void draw() {
        root.removeAllViews();
        root.addView(Ui.text(this, "BG Tracker", 26, Ui.TXT, true));
        root.addView(Ui.text(this, "Champs de bataille, usage personnel", 14, Ui.DIM, false));
        final boolean run = Hs.running(), ok = Hs.granted(), over = Settings.canDrawOverlays(this), log = hs.contains("L") && hs.contains("S");
        boolean set = ok && over && log; if (set) root.addView(Ui.text(this, "✓  Tout est prêt" + (Direct.on() ? ", sans Shizuku" : ""), 14, Ui.GREEN, true), Ui.row(this, 8)); else {
        if (ok) step("Accès à l'appareil" + (Direct.on() ? ", connexion intégrée" : ", par Shizuku"), true, "", null, null); else access(run);
        step("Affichage par-dessus le jeu", over, "Autorise BG Tracker à s'afficher par-dessus les autres applis.", "Autoriser", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); } });
        step("Journal de Hearthstone prêt", log, "Active le journal et enlève sa limite de taille. Relance ensuite Hearthstone.", ok ? "Préparer" : null, new View.OnClickListener() { public void onClick(View v) { background("Journal prêt. Ferme complètement Hearthstone puis relance-le.", true); } });
        }
        if (Update.url.length() > 0) { LinearLayout c = panel("Version " + Update.version + " disponible"); c.addView(Ui.text(this, "Tu as la " + Update.VERSION + "." + (Update.notes.length() > 0 ? "\n" + Update.notes : ""), 14, Ui.DIM, false), Ui.row(this, 4)); c.addView(Ui.button(this, "Télécharger", new View.OnClickListener() { public void onClick(View v) { try { Update.open(MainActivity.this); } catch (Throwable t) { msg = "Impossible d'ouvrir le navigateur."; draw(); } } }, true), Ui.row(this, 10)); }
        if (msg.length() > 0) root.addView(Ui.text(this, msg, 14, Ui.GOLD, false), Ui.row(this, 12));
        final boolean on = OverlayService.instance != null;
        if (ok && over) root.addView(Ui.button(this, on ? "Arrêter le tracker" : "Démarrer le tracker", new View.OnClickListener() { public void onClick(View v) {
            Intent i = new Intent(MainActivity.this, OverlayService.class); if (on) stopService(i); else try { startService(i); } catch (Throwable t) { msg = "Erreur : " + t; }
            Ui.MAIN.postDelayed(new Runnable() { public void run() { if (visible) draw(); } }, 500); } }, !on), Ui.row(this, 16));
        if (on) root.addView(Ui.button(this, "Ouvrir Hearthstone", new View.OnClickListener() { public void onClick(View v) { launch(Hs.PKG); } }, true), Ui.row(this, 10));
        root.addView(Ui.button(this, "Apprendre : tutos et exercices", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(MainActivity.this, LearnActivity.class)); } }, false), Ui.row(this, 10));
        root.addView(Ui.button(this, "Synchroniser téléphone et tablette", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(MainActivity.this, SyncActivity.class)); } }, false), Ui.row(this, 10)); if (Near.peers(this).length() > 0 && Near.state.startsWith("À jour")) root.addView(Ui.text(this, Near.state, 13, Ui.GREEN, false), Ui.row(this, 6));
        root.addView(Ui.text(this, "Mes parties", 18, Ui.TXT, true), Ui.row(this, 24));
        JSONArray a = History.all(this); int n = a.length(), sum = 0, top = 0;
        for (int i = 0; i < n; i++) { int q = a.optJSONObject(i).optInt("place"); sum += q; if (q <= 4) top++; }
        root.addView(Ui.text(this, n == 0 ? "Tes parties terminées apparaîtront ici." : String.format(java.util.Locale.FRANCE, "%d partie%s · place moyenne %.2f · top 4 : %d %%", n, n > 1 ? "s" : "", sum / (double) n, 100 * top / n), 14, Ui.DIM, false), Ui.row(this, 4));
        String day = History.today(this); if (day.length() > 0) root.addView(Ui.text(this, day, 14, Ui.GOLD, true), Ui.row(this, 4));
        java.util.List<JSONObject> games = new java.util.ArrayList<JSONObject>(); for (int i = n - 1; i >= Math.max(0, n - 20); i--) { JSONObject g = History.game(this, a.optJSONObject(i).optString("seed")); if (g != null) games.add(g); }
        java.util.List<String> tr = Coach.trends(games);
        if (!tr.isEmpty()) { LinearLayout c = panel("Tes axes de progrès"); c.addView(Ui.text(this, "Sur tes " + games.size() + " dernières parties enregistrées", 12, Ui.DIM, false)); for (String x : tr) c.addView(Ui.text(this, "• " + x, 14, Ui.TXT, false), Ui.row(this, 6)); }
        for (int i = n - 1; i >= Math.max(0, n - 30); i--) {
            JSONObject o = a.optJSONObject(i); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); int p = Ui.dp(this, 12); r.setPadding(p, p, p, p); r.setBackground(Ui.round(this, Ui.CARD, 10)); r.setGravity(Gravity.CENTER_VERTICAL);
            int q = o.optInt("place"); TextView t = Ui.text(this, OverlayService.place(q), 18, q <= 4 ? Ui.GREEN : Ui.RED, true); t.setMinWidth(Ui.dp(this, 52)); r.addView(t);
            LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.addView(Ui.text(this, o.optString("hero"), 15, Ui.TXT, true));
            c.addView(Ui.text(this, o.optString("date") + " · tour " + o.optInt("turn") + " · " + o.optInt("w") + " V, " + o.optInt("l") + " D, " + o.optInt("t") + " N", 13, Ui.DIM, false)); r.addView(c, Ui.lp(0, -2, 1)); root.addView(r, Ui.row(this, 6));
            final String seed = o.optString("seed"); c.addView(Ui.text(this, seed.equals(opened) ? "Fermer" : "Ouvrir", 12, Ui.GOLD, true)); r.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { opened = seed.equals(opened) ? "" : seed; draw(); } });
            if (seed.equals(opened)) replay(o);
        }
        if (ok) root.addView(Ui.button(this, importing ? "Import en cours…" : "Importer les parties encore dans le journal", new View.OnClickListener() { public void onClick(View v) { importLogs(); } }, false), Ui.row(this, 16));
        if (ok && !Direct.paired(this) && Build.VERSION.SDK_INT >= 30) root.addView(Ui.button(this, "Se passer de Shizuku", new View.OnClickListener() { public void onClick(View v) { new android.app.AlertDialog.Builder(MainActivity.this).setTitle("Se passer de Shizuku").setMessage("1. Dans les options pour les développeurs, active « Débogage sans fil » et ouvre-le.\n2. Touche « Associer avec un code ».\n3. Sans fermer cette fenêtre, baisse les notifications et entre le code dans celle de BG Tracker.").setPositiveButton("Commencer", new android.content.DialogInterface.OnClickListener() { public void onClick(android.content.DialogInterface d, int w) { pair(); } }).setNegativeButton("Plus tard", null).show(); } }, false), Ui.row(this, 16));
        root.addView(Ui.button(this, "Copier le diagnostic", new View.OnClickListener() { public void onClick(View v) { diagnostic(); } }, false), Ui.row(this, 24));
        root.addView(Ui.text(this, "Stats : Firestone. Noms et images : HearthstoneJSON. Simulateur : BG Sim de JenyaYDN, licence GPL-3.0. Appli non officielle, sans lien avec Blizzard.", 12, Ui.DIM, false), Ui.row(this, 12));
    }
    private LinearLayout panel(String title) { LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); int p = Ui.dp(this, 14); c.setPadding(p, p, p, p); c.setBackground(Ui.round(this, Ui.CARD, 12)); c.addView(Ui.text(this, title, 16, Ui.TXT, true)); root.addView(c, Ui.row(this, 10)); return c; }
    private void replay(JSONObject o) {
        final JSONObject g = History.game(this, o.optString("seed")); String rv = o.optString("review"); final String sd = o.optString("seed");
        if (g != null) {
            root.addView(Ui.button(this, "Revoir coup par coup", new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(MainActivity.this, ReplayActivity.class).putExtra("seed", sd)); } }, true), Ui.row(this, 8));
            LinearLayout c = panel("Ce que tu aurais pu mieux faire"); java.util.List<Coach.Note> l = Coach.notes(g); if (l.isEmpty()) c.addView(Ui.text(this, "Rien de net à signaler sur cette partie.", 14, Ui.DIM, false), Ui.row(this, 6));
            for (Coach.Note x : l.subList(0, Math.min(8, l.size()))) c.addView(Ui.text(this, (x.turn > 0 ? "Tour " + x.turn + " : " : "") + x.text, 14, Ui.TXT, false), Ui.row(this, 8));
            LinearLayout t = panel("Déroulé"); for (String x : Coach.timeline(g)) t.addView(Ui.text(this, x, 13, Ui.TXT, false), Ui.row(this, 6));
        }
        if (rv.length() > 0) panel("Chance et compos").addView(Ui.text(this, rv, 13, Ui.TXT, false), Ui.row(this, 6));
        if (g != null) root.addView(Ui.button(this, "Partager cette partie pour analyse", new View.OnClickListener() { public void onClick(View v) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, g.toString()), "Partager la partie")); } }, false), Ui.row(this, 10));
    }
    /** Relit les anciens journaux : pas de chances de combat pour ces parties, le simulateur ne tourne qu'en direct. */
    private void importLogs() {
        if (importing) return; importing = true; draw(); final int before = History.all(this).length();
        new Thread() { @Override public void run() {
            String m; final GameTracker t = new GameTracker(); final java.util.Set<String> fam = new java.util.HashSet<String>(); final String[] st = {"", ""};
            final Recorder rec = new Recorder(new Recorder.Store() { public JSONObject load(String s) { return null; } public void save(String s, JSONObject g) { } }, new Recorder.Families() { public SimView.Data get(GameTracker.State s) {
                if (!s.seed.equals(st[1])) { st[1] = s.seed; fam.clear(); } for (GameTracker.ShopCard c : s.shop) { Stats.Info x = Stats.info.get(c.cardId); if (x != null && x.tier > 0 && java.util.Arrays.asList(Stats.FAMILIES).contains(x.race)) fam.add(x.race); }
                SimView.Data d = new SimView.Data(); d.tribes.addAll(fam); d.complete = fam.size() >= 5; return d; } });
            try {
                for (int i = 0; i < 60 && Advisor.cards.isEmpty(); i++) { if (i == 0) Stats.load(MainActivity.this, new Runnable() { public void run() { } }); Thread.sleep(500); }
                Hs.readAll(new Hs.Sink() {
                    void end() { GameTracker.State s = t.state(); if (!s.over || !s.battlegrounds || s.duos) return; java.util.regex.Matcher d = java.util.regex.Pattern.compile("(20\\d\\d)[_-](\\d\\d)[_-](\\d\\d)").matcher(st[0]); if (History.game(MainActivity.this, s.seed) == null) { History.save(MainActivity.this, s, d.find() ? d.group(3) + "/" + d.group(2) + "/" + d.group(1) : "ancienne"); JSONObject g = rec.finish(s, null); if (g != null) History.game(MainActivity.this, s.seed, g); } }
                    public void line(String l) { if (l.contains("GameState.DebugPrintPower() - CREATE_GAME")) end(); rec.before(l, t); t.line(l); if (l.contains("EndCurrentTaskList")) rec.tick(t.state()); }
                    public void file(String p) { end(); st[0] = p; } public void idle() { end(); } public void scene(String s) { } public void focus(boolean g) { }
                });
                int k = History.all(MainActivity.this).length() - before; m = k == 0 ? "Aucune nouvelle partie terminée dans le journal." : k + " partie" + (k > 1 ? "s ajoutées." : " ajoutée.");
            } catch (Throwable e) { m = "Import impossible : " + e; }
            final String fm = m; Ui.MAIN.post(new Runnable() { public void run() { importing = false; msg = fm; if (visible) draw(); } });
        } }.start();
    }
    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { msg = "Appli introuvable : " + pkg; draw(); } else startActivity(i);
    }
    private void diagnostic() {
        StringBuilder b = new StringBuilder("BG Tracker " + Update.VERSION + "\n").append(Build.MODEL).append(" SDK ").append(Build.VERSION.SDK_INT).append("\nDirect ").append(Direct.paired(this)).append(' ').append(Direct.on()).append(' ').append(Direct.canSwitch(this)).append(' ').append(Direct.error).append(" / ").append(PairService.state).append("\nShizuku ").append(Hs.running()).append(' ').append(Hs.granted());
        b.append("\nHS ").append(hs.replace('\n', ' ')).append("\nErreur : ").append(Hs.lastError).append("\nMessage : ").append(msg).append("\nStats : ").append(Stats.heroes.size()).append(" héros, ").append(Stats.comps.size()).append(" compos, ").append(Stats.info.size()).append(" noms, taverne ").append(Tavern.heroes.size()).append(" héros / ").append(Tavern.cells.size()).append(" cas, cartes ").append(Advisor.cards.size()).append("\n").append(Stats.error);
        OverlayService s = OverlayService.instance;
        if (s != null) { GameTracker.State t = s.tracker.state(); b.append("\nJournal : ").append(s.file).append(" lignes ").append(s.lines).append("\nSimulateur ").append(s.simStatus()).append("\nÉcran ").append(s.scene).append("\nTour ").append(t.turn).append(" joueurs ").append(t.players.size()).append(" combats ").append(t.combats.size()); }
        try { b.append("\nDernier plantage :\n").append(Stats.text(new File(getFilesDir(), "crash.txt"))); } catch (Exception ignored) { }
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("diagnostic", b));
        Toast.makeText(this, "Diagnostic copié", Toast.LENGTH_SHORT).show();
    }
}
