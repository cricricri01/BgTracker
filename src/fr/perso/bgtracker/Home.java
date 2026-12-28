package fr.perso.bgtracker;

import android.app.Activity;
import android.content.*;
import android.content.res.Configuration;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import org.json.*;

/** Accueil en trois pages : le tracker, mes parties, les reglages. La mise en page suit la taille de la fenetre. Android et Mac n'ajoutent que ce qui leur est propre. */
abstract class Home extends Activity {
    protected String hs = "", msg = ""; protected boolean visible; private boolean importing; private String opened = "", filter = ""; private int tab; private float wide, high; private FrameLayout shell; private LinearLayout list, side; private ScrollView main, more; private String form = "";
    protected final Runnable mine = new Runnable() { public void run() { if (visible) draw(); } };

    /** Etapes a faire avant de demarrer ; vrai si tout est pret. */
    abstract boolean setup(LinearLayout to); abstract boolean ready(); abstract String note(); abstract String playLabel(); abstract void play(); abstract void platform(LinearLayout to); abstract void diagnose(StringBuilder b);

    @Override protected void onCreate(Bundle b) { super.onCreate(b); if (b != null) { tab = b.getInt("tab"); opened = "" + b.getString("open", ""); } shell = new Screen.Safe(this); setContentView(shell); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); b.putString("open", opened); }
    @Override protected void onResume() { super.onResume(); visible = true; refresh(); if (Near.peers(this).length() > 0) { Near.changed = mine; Near.start(this, false, false); } }
    @Override protected void onPause() { visible = false; super.onPause(); }
    @Override protected void onStop() { if (Near.changed == mine) { Near.changed = null; Near.stop(); } super.onStop(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); draw(); }
    @Override public void onBackPressed() { if (tab == 1 && opened.length() > 0 && !pair()) { opened = ""; draw(); } else if (tab != 0) go(0); else super.onBackPressed(); }
    protected void refresh() { draw(); Update.check(mine); }
    /** Lance prepare() si demande, puis relit l'etat du dossier Hearthstone. */
    protected void background(final String okMessage, final boolean prepare) {
        new Thread() { @Override public void run() {
            String m = msg, r = ""; try { if (prepare) { String o = Hs.prepare(); m = o.endsWith("OK") ? okMessage : "Échec : " + o; } r = Hs.check(); } catch (Throwable t) { m = "Erreur : " + t; }
            final String fm = m, fr = r; Ui.MAIN.post(new Runnable() { public void run() { boolean same = fm.equals(msg) && fr.equals(hs); msg = fm; hs = fr; if (visible && !same) draw(); } });
        } }.start();
    }

    // ---- mise en page
    /** Barre laterale : fenetre large, ou telephone couche. */
    private boolean rail() { return wide >= 600; }
    private boolean named() { return wide >= 900 && high >= 480; }
    private float room() { return wide - (rail() ? named() ? 200 : 84 : 0); }
    /** Liste et partie ouverte cote a cote. */
    private boolean pair() { return room() >= 760; }
    private void go(int t) { tab = t; msg = ""; form = ""; draw(); }
    void draw() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics(); float d = Ui.dp(this, 100) / 100f; wide = m.widthPixels / d; high = m.heightPixels / d;
        String f = tab + "/" + rail() + named() + pair() + Math.round(wide) + (tab == 1 && !pair() ? opened : ""); if (!f.equals(form) || list == null) { form = f; build(); }
        list.removeAllViews(); if (side != null) side.removeAllViews(); if (tab == 0) tracker(); else if (tab == 1) games(); else settings();
    }
    private void build() {
        shell.removeAllViews(); boolean r = rail(); LinearLayout all = Ui.box(this, r ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL), nav = Ui.box(this, r ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); int g = Ui.dp(this, r ? 12 : 8); nav.setPadding(g, g, g, g); nav.setBackgroundColor(0xFF171B21);
        if (named()) { TextView t = Ui.text(this, "BG Tracker", 20, Ui.TXT, true); t.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), 0, Ui.dp(this, 18)); nav.addView(t); }
        String[] n = {"Tracker", named() ? "Mes parties" : "Parties", "Réglages"}; int[] ic = {R.drawable.ic_play, R.drawable.ic_list, R.drawable.ic_gear};
        for (int i = 0; i < 3; i++) { final int k = i; boolean on = tab == i, across = named(); LinearLayout b = Ui.box(this, across ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL); b.setGravity(across ? Gravity.CENTER_VERTICAL : Gravity.CENTER); int p = Ui.dp(this, across ? 12 : 6); b.setPadding(p, p, p, p); b.setMinimumHeight(Ui.dp(this, 56)); if (on) b.setBackground(Ui.round(this, Ui.HI, 14)); b.setContentDescription(Lang.tr(n[i]));
            ImageView v = new ImageView(this); v.setImageResource(ic[i]); v.setAlpha(on ? 1f : 0.6f); b.addView(v, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24), 0)); TextView t = Ui.text(this, n[i], across ? 15 : 12, on ? Ui.TXT : Ui.DIM, true); t.setMaxLines(1); if (across) t.setPadding(Ui.dp(this, 12), 0, 0, 0); else t.setGravity(Gravity.CENTER); b.addView(t);
            if (i == 2 && Update.url.length() > 0) { View dot = new View(this); dot.setBackground(Ui.round(this, Ui.GOLD, 5)); LinearLayout.LayoutParams q = Ui.lp(Ui.dp(this, 9), Ui.dp(this, 9), 0); if (across) q.leftMargin = Ui.dp(this, 8); b.addView(dot, q); }
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { if (tab == 1 && k == 1) opened = ""; go(k); } }); LinearLayout.LayoutParams q = r ? Ui.lp(-1, -2, 0) : Ui.lp(0, -2, 1); if (r) q.bottomMargin = Ui.dp(this, 6); nav.addView(b, q); }
        main = new ScrollView(this); list = Ui.box(this, LinearLayout.VERTICAL); more = null; side = null; boolean two = pair() && tab < 2; LinearLayout body = Ui.box(this, LinearLayout.HORIZONTAL); int p = Ui.dp(this, wide < 400 ? 14 : 20);
        if (two) { more = new ScrollView(this); side = Ui.box(this, LinearLayout.VERTICAL); list.setPadding(p, p, p / 2, p); side.setPadding(p / 2, p, p, p); main.addView(list, new FrameLayout.LayoutParams(-1, -2)); more.addView(side, new FrameLayout.LayoutParams(-1, -2)); body.addView(main, Ui.lp(0, -1, tab == 1 ? 1 : 1.15f)); body.addView(more, Ui.lp(0, -1, tab == 1 ? 1.35f : 1)); }
        else { list.setPadding(p, p, p, p); FrameLayout c = new FrameLayout(this); int w = (int) Math.min(room(), 680); c.addView(list, new FrameLayout.LayoutParams(w >= room() ? -1 : Ui.dp(this, w), -2, Gravity.CENTER_HORIZONTAL)); main.addView(c, new FrameLayout.LayoutParams(-1, -2)); body.addView(main, Ui.lp(0, -1, 1)); }
        if (r) { all.addView(nav, Ui.lp(Ui.dp(this, named() ? 200 : 84), -1, 0)); all.addView(body, Ui.lp(0, -1, 1)); } else { all.addView(body, Ui.lp(-1, 0, 1)); all.addView(nav, Ui.lp(-1, -2, 0)); } shell.addView(all, new FrameLayout.LayoutParams(-1, -1));
    }
    protected LinearLayout panel(LinearLayout to, String title) { LinearLayout c = Screen.panel(this, title); to.addView(c, Ui.row(this, to.getChildCount() == 0 ? 0 : 12)); return c; }
    protected void line(LinearLayout c, String s) { c.addView(Ui.text(this, s, 14, Ui.TXT, false), Ui.row(this, 6)); }
    protected void dim(LinearLayout c, String s) { c.addView(Ui.text(this, s, 13, Ui.DIM, false), Ui.row(this, 4)); }
    protected void button(LinearLayout c, String s, boolean lead, float top, View.OnClickListener l) { c.addView(Ui.button(this, s, l, lead), Ui.row(this, top)); }
    protected void step(LinearLayout to, String title, boolean ok, String detail, String action, View.OnClickListener l) { LinearLayout c = panel(to, ""); c.addView(Ui.text(this, (ok ? "✓  " : "•  ") + title, 16, ok ? Ui.GREEN : Ui.TXT, true)); if (ok) return; dim(c, detail); if (action != null) button(c, action, true, 10, l); }
    private View.OnClickListener open(final Class<?> k) { return new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(Home.this, k)); } }; }

    // ---- page Tracker
    private void tracker() {
        final boolean on = OverlayService.instance != null; LinearLayout c = panel(list, ""); boolean fine = ready(); c.addView(Ui.text(this, on ? "Le tracker tourne" : fine ? "Prêt à jouer" : "Encore une étape", 24, on ? Ui.GREEN : Ui.TXT, true)); dim(c, on ? "Le panneau s'affiche par-dessus Hearthstone." : fine ? note() : "Suis les étapes ci-dessous, c'est à faire une seule fois.");
        if (on) button(c, playLabel(), true, 14, new View.OnClickListener() { public void onClick(View v) { play(); } });
        if (on || fine) button(c, on ? "Arrêter le tracker" : "Démarrer le tracker", !on, on ? 8 : 14, new View.OnClickListener() { public void onClick(View v) { Intent i = new Intent(Home.this, OverlayService.class); if (on) stopService(i); else try { startService(i); } catch (Throwable t) { msg = "Erreur : " + t; } Ui.MAIN.postDelayed(mine, 500); } });
        if (msg.length() > 0) c.addView(Ui.text(this, msg, 14, Ui.GOLD, false), Ui.row(this, 12)); setup(list);
        LinearLayout to = side == null ? list : side; if (Update.url.length() > 0) Update.card(this, panel(to, "Version " + Update.version + " disponible"), mine);
        session(to); JSONArray a = History.all(this); if (a.length() > 0) { final JSONObject o = a.optJSONObject(a.length() - 1); LinearLayout q = panel(to, "Dernière partie"); q.addView(row(o, false), Ui.row(this, 8)); }
        LinearLayout t = panel(to, "Apprendre"); dim(t, "Tutos courts et exercices tirés de tes parties."); button(t, "Ouvrir les tutos", false, 10, open(LearnActivity.class));
        LinearLayout s = panel(to, "Tes autres appareils"); boolean linked = Near.peers(this).length() > 0; dim(s, linked ? Near.state.length() > 0 ? Near.state : "Appareils associés. La synchro se fait quand les deux applis sont ouvertes." : "Retrouve tes parties sur ton téléphone, ta tablette et ton ordinateur."); button(s, linked ? "Synchroniser" : "Associer un appareil", false, 10, open(SyncActivity.class));
    }

    // ---- page Mes parties
    /** Une partie : portrait, place, resultat. */
    private LinearLayout row(final JSONObject o, boolean lit) {
        LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); int p = Ui.dp(this, 10); r.setPadding(p, p, p, p); r.setBackground(Ui.round(this, lit ? 0xFF333B47 : tab == 1 ? Ui.CARD : Ui.HI, 14)); r.setGravity(Gravity.CENTER_VERTICAL); ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.CENTER_CROP); v.setBackground(Ui.round(this, 0xFF262C36, 22)); v.setClipToOutline(true); if (o.optString("card").length() > 0) Ui.art(v, o.optString("card")); r.addView(v, Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44), 0));
        LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0); TextView h = Ui.text(this, o.optString("hero"), 15, Ui.TXT, true); h.setMaxLines(1); h.setEllipsize(android.text.TextUtils.TruncateAt.END); c.addView(h); c.addView(Ui.text(this, o.optString("date") + " · tour " + o.optInt("turn") + " · " + o.optInt("w") + " V, " + o.optInt("l") + " D", 13, Ui.DIM, false)); r.addView(c, Ui.lp(0, -2, 1));
        int q = o.optInt("place"); TextView t = Ui.num(this, OverlayService.place(q), 20, q <= 4 ? Ui.GREEN : Ui.RED); t.setMinWidth(Ui.dp(this, 44)); t.setGravity(Gravity.CENTER); r.addView(t); final String seed = o.optString("seed"); r.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { boolean jump = tab != 1; opened = seed; if (jump) go(1); else { draw(); if (more != null) more.scrollTo(0, 0); } } }); return r;
    }
    private void tile(LinearLayout to, String big, String small, int color) { LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); int p = Ui.dp(this, 10); c.setPadding(p, p, p, p); c.setBackground(Ui.round(this, Ui.HI, 14)); TextView t = Ui.num(this, big, 22, color), s = Ui.text(this, small, 12, Ui.DIM, false); t.setGravity(Gravity.CENTER); s.setGravity(Gravity.CENTER); s.setMaxLines(1); t.setMaxLines(1); c.addView(t, Ui.lp(-1, -2, 0)); c.addView(s, Ui.lp(-1, -2, 0)); LinearLayout.LayoutParams q = Ui.lp(0, -2, 1); q.rightMargin = to.getChildCount() < 3 ? Ui.dp(this, 8) : 0; to.addView(c, q); }
    private JSONObject find(JSONArray a, String seed) { for (int i = 0; i < a.length(); i++) if (seed.equals(a.optJSONObject(i).optString("seed"))) return a.optJSONObject(i); return null; }
    private void games() {
        final JSONArray a = History.all(this); int n = a.length(), sum = 0, top = 0, won = 0; JSONObject cur = find(a, opened); if (cur == null) opened = ""; if (cur == null && pair() && n > 0) cur = a.optJSONObject(n - 1);
        if (!pair() && cur != null) { TextView b = Ui.button(this, "‹  Toutes les parties", new View.OnClickListener() { public void onClick(View v) { opened = ""; draw(); } }, false); list.addView(b, Ui.lp(-2, -2, 0)); game(list, cur); return; }
        if (n == 0) { LinearLayout c = panel(list, "Aucune partie pour l'instant"); dim(c, "Joue une partie avec le tracker : elle apparaîtra ici, avec tout pour la revoir."); if (ready()) button(c, importing ? "Import en cours…" : "Importer les parties encore dans le journal", false, 12, new View.OnClickListener() { public void onClick(View v) { importLogs(); } }); if (msg.length() > 0) dim(c, msg); return; }
        for (int i = 0; i < n; i++) { int q = a.optJSONObject(i).optInt("place"); sum += q; if (q <= 4) top++; if (q == 1) won++; }
        session(list); LinearLayout c = panel(list, "En résumé"), z = Ui.box(this, LinearLayout.HORIZONTAL); tile(z, "" + n, n > 1 ? "parties" : "partie", Ui.TXT); tile(z, String.format(Locale.FRANCE, "%.2f", sum / (double) n), "place moy.", Ui.TXT); tile(z, 100 * top / n + " %", "top 4", Ui.GREEN); tile(z, "" + won, won > 1 ? "victoires" : "victoire", Ui.GOLD); c.addView(z, Ui.row(this, 10)); if (n >= 3) places(c, a);
        List<JSONObject> l = new ArrayList<JSONObject>(); for (int i = n - 1; i >= Math.max(0, n - 20); i--) { JSONObject g = History.game(this, a.optJSONObject(i).optString("seed")); if (g != null) l.add(g); } List<String> tr = Coach.trends(l); if (!tr.isEmpty() && tr.get(tr.size() - 1).startsWith("Chance")) dim(c, tr.remove(tr.size() - 1)); if (!tr.isEmpty()) { LinearLayout t = panel(list, "À travailler"); dim(t, l.size() > 1 ? "Sur tes " + l.size() + " dernières parties" : "Sur ta dernière partie"); for (String x : tr.subList(0, Math.min(4, tr.size()))) line(t, "• " + x); }
        sessions(a); LinearLayout f = Ui.box(this, LinearLayout.HORIZONTAL); String[] k = {"", "top", "low"}, w = {"Toutes", "Top 4", "5e à 8e"}; for (int i = 0; i < 3; i++) { final String y = k[i]; boolean on = filter.equals(y); TextView t = Screen.small(this, w[i], new View.OnClickListener() { public void onClick(View v) { filter = y; draw(); } }); if (on) { t.setTextColor(0xFF12151A); t.setBackground(Ui.round(this, Ui.TXT, 14)); } LinearLayout.LayoutParams q = Ui.lp(0, -2, 1); if (i < 2) q.rightMargin = Ui.dp(this, 8); f.addView(t, q); } list.addView(f, Ui.row(this, 14));
        int shown = 0; for (int i = n - 1; i >= 0 && shown < 60; i--) { JSONObject o = a.optJSONObject(i); int q = o.optInt("place"); if (filter.equals("top") && q > 4 || filter.equals("low") && q <= 4) continue; shown++; list.addView(row(o, pair() && o == cur), Ui.row(this, 8)); } if (shown == 0) dim(list, "Aucune partie ici.");
        if (ready()) button(list, importing ? "Import en cours…" : "Importer depuis le journal", false, 12, new View.OnClickListener() { public void onClick(View v) { importLogs(); } }); if (msg.length() > 0) list.addView(Ui.text(this, msg, 14, Ui.GOLD, false), Ui.row(this, 10));
        if (side != null && cur != null) game(side, cur);
    }
    /** Places des 20 dernieres parties : plus la barre est haute, mieux c'est. */
    private void places(LinearLayout to, JSONArray a) {
        int n = a.length(), from = Math.max(0, n - (room() < 420 ? 12 : 20)); LinearLayout h = Ui.box(this, LinearLayout.HORIZONTAL); h.setGravity(Gravity.BOTTOM); for (int i = from; i < n; i++) { int q = Math.max(1, Math.min(8, a.optJSONObject(i).optInt("place"))); LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); View gap = new View(this), bar = new View(this); c.addView(gap, Ui.lp(-1, Ui.dp(this, (q - 1) * 6), 0)); bar.setBackground(Ui.round(this, q <= 4 ? Ui.GREEN : 0xFF6B7380, 4)); c.addView(bar, Ui.lp(-1, Ui.dp(this, (9 - q) * 6), 0)); TextView t = Ui.text(this, "" + q, 11, q <= 4 ? Ui.TXT : Ui.DIM, true); t.setGravity(Gravity.CENTER); c.addView(t, Ui.lp(-1, -2, 0)); LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = i < n - 1 ? Ui.dp(this, 3) : 0; h.addView(c, p); } to.addView(h, Ui.row(this, 14)); dim(to, "Tes " + (n - from) + " dernières places, la plus récente à droite.");
    }
    // ---- session du jour et cote
    private String rating = "";
    private void rate(final String seed, final String what, String note) { Rating.close(); rating = note + "/" + what + "/" + seed; draw(); }
    private LinearLayout pad(final String seed, final String what, int before, int value) { return Rating.pad(this, what + seed, before, value, 3, new Rating.Done() { public void set(int v) { History.rate(Home.this, seed, what, v); rating = ""; draw(); } }); }
    private void session(LinearLayout to) {
        final Session d = History.today(this); if (d == null) return; int n = d.games.size(); LinearLayout c = panel(to, "Aujourd'hui"), z = Ui.box(this, LinearLayout.HORIZONTAL); String ch = d.change(); tile(z, "" + n, n > 1 ? "parties" : "partie", Ui.TXT); tile(z, String.format(Locale.FRANCE, "%.1f", d.avg), "place moy.", Ui.TXT); tile(z, d.top + "/" + n, "top 4", Ui.GREEN); tile(z, ch.length() > 0 ? ch : d.now > 0 ? "" + d.now : "–", ch.length() > 0 ? "cote " + d.now : "cote", ch.length() > 0 ? Rating.tint(ch) : Ui.TXT); c.addView(z, Ui.row(this, 10));
        LinearLayout h = Ui.box(this, LinearLayout.HORIZONTAL); int most = room() < 420 ? 6 : 8, from = Math.max(0, n - most); for (int i = from; i < from + most; i++) { LinearLayout.LayoutParams q = Ui.lp(0, i < n ? -2 : 1, 1); q.rightMargin = i < from + most - 1 ? Ui.dp(this, 5) : 0; if (i >= n) { h.addView(new View(this), q); continue; } final JSONObject o = d.games.get(i); int p = o.optInt("place"); String x = Session.change(d.prior(i), o.optInt("mmr")); LinearLayout b = Ui.box(this, LinearLayout.VERTICAL); int g = Ui.dp(this, 6); b.setPadding(0, g, 0, g); b.setBackground(Ui.round(this, Ui.HI, 10)); TextView t = Ui.num(this, OverlayService.place(p), 16, p <= 4 ? Ui.GREEN : Ui.RED), u = Ui.text(this, x.length() > 0 ? x : "–", 12, x.length() > 0 ? Rating.tint(x) : Ui.DIM, true); t.setGravity(Gravity.CENTER); u.setGravity(Gravity.CENTER); u.setMaxLines(1); b.addView(t, Ui.lp(-1, -2, 0)); b.addView(u, Ui.lp(-1, -2, 0)); final String sd = o.optString("seed"); b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { opened = sd; if (tab != 1) go(1); else draw(); } }); h.addView(b, q); } c.addView(h, Ui.row(this, 10));
        JSONObject o = d.games.get(n - 1), f = d.games.get(0); final String last = o.optString("seed"), first = f.optString("seed"); if (rating.equals("s/mmr/" + last)) { line(c, "Ta cote après la dernière partie"); c.addView(pad(last, "mmr", d.prior(n - 1), o.optInt("mmr")), Ui.row(this, 6)); return; } if (rating.equals("s/mmr0/" + first)) { line(c, "Ta cote avant la première partie du jour"); c.addView(pad(first, "mmr0", 0, d.start), Ui.row(this, 6)); return; }
        boolean need = o.optInt("mmr") == 0; button(c, need ? "Noter ma cote" : "Modifier ma cote", need, 12, new View.OnClickListener() { public void onClick(View v) { rate(last, "mmr", "s"); } }); if (d.start == 0) button(c, "Noter ma cote de départ", false, 8, new View.OnClickListener() { public void onClick(View v) { rate(first, "mmr0", "s"); } });
    }
    /** Cote d'une partie precise, dans son detail. */
    private void rated(LinearLayout h, JSONObject o) {
        final String sd = o.optString("seed"); int r = o.optInt("mmr"), before = Session.prior(History.all(this), sd); if (rating.equals("g/mmr/" + sd)) { line(h, "Ta cote après cette partie"); h.addView(pad(sd, "mmr", before, r), Ui.row(this, 6)); return; }
        String x = Session.change(before, r); TextView t = Ui.text(this, r > 0 ? "Cote : " + r + (x.length() > 0 ? " (" + x + ")" : "") : "Noter la cote de cette partie", 14, r > 0 ? x.length() > 0 ? Rating.tint(x) : Ui.TXT : Ui.DIM, true); t.setGravity(Gravity.CENTER_VERTICAL); t.setMinHeight(Ui.dp(this, 44)); t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { rate(sd, "mmr", "g"); } }); h.addView(t, Ui.row(this, 4));
    }
    /** Courbe de la cote et dernieres journees. */
    private void sessions(JSONArray a) {
        int[] v = Session.curve(a, 40); if (v.length >= 3) { LinearLayout c = panel(list, "Ta cote"); Rating.Curve g = new Rating.Curve(this, v); String x = Session.change(v[0], v[v.length - 1]); g.setContentDescription("Cote " + v[v.length - 1]); c.addView(g, Ui.lp(-1, Ui.dp(this, 120), 0)); dim(c, "Actuelle : " + v[v.length - 1] + " · " + x + " sur " + v.length + " parties notées."); }
        List<Session> l = Session.all(a); String now = Session.day(System.currentTimeMillis()); int k = 0; LinearLayout c = null; for (int i = l.size() - 1; i >= 0 && k < 5; i--) { Session d = l.get(i); if (d.day.equals(now)) continue; if (k++ == 0) c = panel(list, "Dernières journées"); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL); int n = d.games.size(); String x = d.change(); LinearLayout b = Ui.box(this, LinearLayout.VERTICAL); b.addView(Ui.text(this, d.title(), 14, Ui.TXT, true)); b.addView(Ui.text(this, n + (n > 1 ? " parties" : " partie") + " · " + d.line().substring(d.line().indexOf("moyenne")) + " · top 4 : " + d.top + "/" + n, 13, Ui.DIM, false)); r.addView(b, Ui.lp(0, -2, 1)); if (x.length() > 0) r.addView(Ui.num(this, x, 17, Rating.tint(x))); c.addView(r, Ui.row(this, 10)); }
    }
    static void notes(Context c, LinearLayout to, List<Coach.Note> l, int max, int tint) { for (Coach.Note x : l.subList(0, Math.min(max, l.size()))) { if (x.turn > 0) to.addView(Ui.text(c, "Tour " + x.turn, 13, tint, true), Ui.row(c, 10)); to.addView(Ui.text(c, x.text, 14, Ui.TXT, false), Ui.row(c, x.turn > 0 ? 2 : 10)); } }
    private void game(LinearLayout to, JSONObject o) {
        final String sd = o.optString("seed"); final JSONObject g = History.game(this, sd); String rv = o.optString("review"); int q = o.optInt("place"); LinearLayout h = panel(to, ""); LinearLayout z = Ui.box(this, LinearLayout.HORIZONTAL); z.setGravity(Gravity.CENTER_VERTICAL); ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.CENTER_CROP); v.setBackground(Ui.round(this, 0xFF262C36, 32)); v.setClipToOutline(true); if (o.optString("card").length() > 0) Ui.art(v, o.optString("card")); z.addView(v, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64), 0));
        LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.setPadding(Ui.dp(this, 14), 0, 0, 0); c.addView(Ui.text(this, o.optString("hero"), 19, Ui.TXT, true)); c.addView(Ui.text(this, o.optString("date") + " · tour " + o.optInt("turn"), 13, Ui.DIM, false)); z.addView(c, Ui.lp(0, -2, 1)); z.addView(Ui.num(this, OverlayService.place(q), 30, q <= 4 ? Ui.GREEN : Ui.RED)); h.addView(z); rated(h, o);
        if (g != null) { String st = Coach.story(g); if (st.length() > 0) h.addView(Ui.text(this, st, 14, Ui.TXT, false), Ui.row(this, 10)); button(h, "Revoir la partie", true, 14, new View.OnClickListener() { public void onClick(View x) { startActivity(new Intent(Home.this, ReplayActivity.class).putExtra("seed", sd)); } }); List<Coach.Note> good = Coach.good(g), bad = Coach.notes(g); if (!good.isEmpty()) notes(this, panel(to, "Ce qui a marché"), good, 2, Ui.GREEN); LinearLayout w = panel(to, "À travailler"); if (g.optInt("read") != Replay.VERSION) dim(w, "Je relis tes coups…"); else if (bad.isEmpty()) dim(w, "Rien de net à signaler sur cette partie."); else notes(this, w, bad, 3, Ui.GOLD); }
        if (g != null && g.optInt("read") != Replay.VERSION) study(sd);
        if (rv.length() > 0) dim(panel(to, "Chance et compos"), rv); if (g != null) button(to, "Partager cette partie", false, 12, new View.OnClickListener() { public void onClick(View x) { share(g); } });
    }
    private String reading = ""; /** Relit une partie avec le moteur, une seule fois, puis reaffiche. */
    private void study(final String seed) {
        if (reading.length() > 0) return; reading = seed; new Thread("relecture") { @Override public void run() { try { if (!Stats.ready) { Stats.load(getApplicationContext(), new Runnable() { public void run() { } }); for (int i = 0; i < 120 && !Stats.ready; i++) Thread.sleep(500); } if (Stats.ready) { JSONObject g = History.game(Home.this, seed); new Replay(g).all(); History.game(Home.this, seed, g); } } catch (Throwable t) { Hs.lastError = "relecture : " + t; } Ui.MAIN.post(new Runnable() { public void run() { reading = ""; if (visible && Stats.ready) draw(); } }); } }.start();
    }
    /** En fichier : colle comme texte, une partie est coupee par beaucoup d'applis. */
    private void share(JSONObject g) { send(g.toString(), "Partager la partie"); }
    private void send(String text, String title) { try { ShareProvider.game(this, text); startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, ShareProvider.GAME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), Lang.tr(title))); } catch (Exception e) { Toast.makeText(this, Lang.tr("Partage impossible"), Toast.LENGTH_SHORT).show(); } }

    // ---- page Reglages
    private void settings() {
        LinearLayout v = panel(list, Update.url.length() > 0 ? "Version " + Update.version + " disponible" : "BG Tracker " + Update.VERSION); if (Update.url.length() > 0) Update.card(this, v, mine); else { if (Update.answer().length() > 0) dim(v, Update.answer()); if (!Update.asking()) button(v, "Vérifier les mises à jour", false, 10, new View.OnClickListener() { public void onClick(View x) { Update.check(mine, true); } }); }
        LinearLayout g = panel(list, "Langue"), z = Ui.box(this, LinearLayout.HORIZONTAL); String[] k = {"", "fr", "en"}, w = {"Automatique", "Français", "English"}; for (int i = 0; i < 3; i++) { final String y = k[i]; boolean on = Lang.chosen(this).equals(y); TextView t = Screen.small(this, w[i], new View.OnClickListener() { public void onClick(View x) { Lang.choose(Home.this, y); form = ""; draw(); if (OverlayService.instance != null) OverlayService.instance.reword(); } }); if (on) { t.setTextColor(0xFF12151A); t.setBackground(Ui.round(this, Ui.TXT, 14)); } LinearLayout.LayoutParams q = Ui.lp(0, -2, 1); if (i < 2) q.rightMargin = Ui.dp(this, 8); z.addView(t, q); } g.addView(z, Ui.row(this, 10));
        LinearLayout p = panel(list, "Mes parties"); dim(p, "Récupère les parties terminées qui sont encore dans le journal de Hearthstone."); if (ready()) button(p, importing ? "Import en cours…" : "Importer depuis le journal", false, 10, new View.OnClickListener() { public void onClick(View x) { importLogs(); } }); button(p, "Synchroniser mes appareils", false, 8, open(SyncActivity.class)); if (msg.length() > 0) p.addView(Ui.text(this, msg, 14, Ui.GOLD, false), Ui.row(this, 10)); platform(list);
        LinearLayout box = panel(list, "Fichiers du jeu"); dim(box, "Regarde quels fichiers Hearthstone écrit sur cet appareil, et si l'un d'eux contient les cotes ou les pseudos. Rien n'est modifié ni envoyé sans toi."); if (ready()) button(box, scanning ? "Analyse en cours…" : "Analyser les fichiers", false, 10, new View.OnClickListener() { public void onClick(View x) { scan(); } });
        if (scan != null) { box.addView(Ui.text(this, scan.summary, 14, Ui.GOLD, false), Ui.row(this, 10)); if (scan.text.length() > 0) { button(box, "Envoyer le rapport", true, 10, new View.OnClickListener() { public void onClick(View x) { send(scan.text, "Envoyer le rapport"); } }); button(box, full ? "Masquer le rapport" : "Voir le rapport", false, 8, new View.OnClickListener() { public void onClick(View x) { full = !full; draw(); } }); if (full) dim(box, scan.text.length() > 12000 ? scan.text.substring(0, 12000) + "\n…" : scan.text); } }
        LinearLayout d = panel(list, "Un souci ?"); dim(d, "Le diagnostic contient l'état de l'appli, pas tes mots de passe ni tes messages."); button(d, "Copier le diagnostic", false, 10, new View.OnClickListener() { public void onClick(View x) { diagnostic(); } });
        dim(list, "Stats : Firestone. Noms et images : HearthstoneJSON. Simulateur : BG Sim de JenyaYDN, licence GPL-3.0. Appli non officielle, sans lien avec Blizzard.");
    }
    private Scan.Report scan; private boolean scanning, full;
    private void scan() {
        if (scanning) return; scanning = true; full = false; draw(); new Thread("balayage") { @Override public void run() { Scan.Report r; try { r = Scan.run(Hs.SCAN); } catch (Throwable t) { r = new Scan.Report(); r.summary = "Analyse impossible : " + t; } final Scan.Report q = r; Ui.MAIN.post(new Runnable() { public void run() { scan = q; scanning = false; if (visible) draw(); } }); } }.start();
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
                for (int i = 0; i < 60 && Advisor.cards.isEmpty(); i++) { if (i == 0) Stats.load(Home.this, new Runnable() { public void run() { } }); Thread.sleep(500); }
                Hs.readAll(new Hs.Sink() {
                    void end() { GameTracker.State s = t.state(); if (!s.over || !s.battlegrounds || s.duos) return; java.util.regex.Matcher d = java.util.regex.Pattern.compile("(20\\d\\d)[_-](\\d\\d)[_-](\\d\\d)").matcher(st[0]); if (!History.complete(Home.this, s.seed)) { History.save(Home.this, s, d.find() ? d.group(3) + "/" + d.group(2) + "/" + d.group(1) : "ancienne", 0); JSONObject g = rec.finish(s, null); JSONObject had = History.game(Home.this, s.seed); if (g != null && (had == null || Sync.rank(g) > Sync.rank(had))) History.game(Home.this, s.seed, g); } }
                    public void line(String l) { if (l.contains("GameState.DebugPrintPower() - CREATE_GAME")) end(); rec.before(l, t); t.line(l); if (l.contains("EndCurrentTaskList")) rec.tick(t.state()); }
                    public void file(String p) { end(); st[0] = p; } public void idle() { end(); } public void scene(String s) { } public void focus(boolean g) { }
                });
                int k = History.all(Home.this).length() - before; m = k == 0 ? "Aucune nouvelle partie terminée dans le journal." : k + " partie" + (k > 1 ? "s ajoutées." : " ajoutée.");
            } catch (Throwable e) { m = "Import impossible : " + e; }
            final String fm = m; Ui.MAIN.post(new Runnable() { public void run() { importing = false; msg = fm; if (visible) draw(); } });
        } }.start();
    }
    private void diagnostic() {
        StringBuilder b = new StringBuilder("BG Tracker " + Update.VERSION + "\n").append(Build.MODEL).append(" SDK ").append(Build.VERSION.SDK_INT).append("\nFenêtre ").append(Math.round(wide)).append(" x ").append(Math.round(high)).append(" langue ").append(Lang.en() ? "en" : "fr"); diagnose(b);
        b.append("\nHS ").append(hs.replace('\n', ' ')).append("\nErreur : ").append(Hs.lastError).append("\nMessage : ").append(msg).append("\nStats : ").append(Stats.heroes.size()).append(" héros, ").append(Stats.comps.size()).append(" compos, ").append(Stats.info.size()).append(" noms, taverne ").append(Tavern.heroes.size()).append(" héros / ").append(Tavern.cells.size()).append(" cas, cartes ").append(Advisor.cards.size()).append("\n").append(Stats.error);
        OverlayService s = OverlayService.instance; if (s != null) { GameTracker.State t = s.tracker.state(); b.append("\nJournal : ").append(s.file).append(" lignes ").append(s.lines).append("\nSimulateur ").append(s.simStatus()).append("\nÉcran ").append(s.scene).append("\nTour ").append(t.turn).append(" joueurs ").append(t.players.size()).append(" combats ").append(t.combats.size()); }
        try { b.append("\nDernier plantage :\n").append(Stats.text(new File(getFilesDir(), "crash.txt"))); } catch (Exception ignored) { }
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("diagnostic", b)); Toast.makeText(this, Lang.tr("Diagnostic copié"), Toast.LENGTH_SHORT).show();
    }
}
