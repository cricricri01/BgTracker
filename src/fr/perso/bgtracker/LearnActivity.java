package fr.perso.bgtracker;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Tutos courts, puis exercices tires des vraies parties. */
public class LearnActivity extends Activity {
    private LinearLayout root; private SharedPreferences prefs; String open = "", answer = ""; private boolean alive, looking, direct; private List<Object[]> puzzles; private ScrollView scroll;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); alive = true; prefs = getSharedPreferences("learn", 0); LinearLayout f = Screen.frame(this); scroll = new ScrollView(this); FrameLayout z = new FrameLayout(this); root = Ui.box(this, LinearLayout.VERTICAL); int p = Ui.dp(this, 16); root.setPadding(p, p, p, p); z.addView(root, new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels, Ui.dp(this, 680)), -2, Gravity.CENTER_HORIZONTAL)); scroll.addView(z); f.addView(scroll, Ui.lp(-1, -1, 0)); setContentView(Screen.safe(this, f));
        String l = getIntent().getStringExtra("lesson"); if (l != null) { open = l; direct = true; } draw(); if (l == null) search();
    }
    @Override protected void onResume() { super.onResume(); Screen.front(this, true); }
    @Override protected void onPause() { Screen.front(this, false); super.onPause(); }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on) Screen.full(this); }
    @Override protected void onDestroy() { alive = false; super.onDestroy(); }
    @Override public void onBackPressed() { if (open.length() > 0 && !direct) { open = answer = ""; draw(); } else super.onBackPressed(); }
    /** Cherche les positions a revoir dans les dernieres parties. */
    private void search() {
        looking = true; new Thread("exercices") { @Override public void run() {
            final List<Object[]> l = new ArrayList<Object[]>(); try { if (!Stats.ready) { Stats.load(LearnActivity.this, new Runnable() { public void run() { } }); for (int i = 0; i < 80 && !Stats.ready; i++) Thread.sleep(500); }
                JSONArray a = History.all(LearnActivity.this); for (int i = a.length() - 1; i >= Math.max(0, a.length() - 6) && l.size() < 8 && alive; i--) { String s = a.getJSONObject(i).optString("seed"); JSONObject g = History.game(LearnActivity.this, s); if (g == null) continue; Replay r = new Replay(g); for (Replay.Frame f : r.frames) { if (!alive) return; r.judge(f); } List<Replay.Frame> q = r.puzzles(); for (Replay.Frame f : q.subList(0, Math.min(3, q.size()))) l.add(new Object[]{s, f.turn, f.index, g.optString("heroName")}); }
            } catch (Throwable t) { Hs.lastError = "exercices : " + t; } Ui.MAIN.post(new Runnable() { public void run() { looking = false; puzzles = l; if (alive && open.length() == 0) draw(); } }); } }.start();
    }
    void draw() {
        root.removeAllViews(); final Lessons.Lesson l = Lessons.get(open); root.addView(Screen.header(this, l == null ? "Apprendre" : l.title)); if (l != null) { lesson(l); return; }
        int ok = 0; for (Lessons.Lesson x : Lessons.ALL) if (prefs.getBoolean(x.id, false)) ok++; root.addView(Ui.text(this, "Les bases, " + ok + " sur " + Lessons.ALL.size(), 16, Ui.TXT, true), Ui.row(this, 16));
        for (final Lessons.Lesson x : Lessons.ALL) { boolean d = prefs.getBoolean(x.id, false); TextView t = Ui.text(this, (d ? "✓   " : "•   ") + x.title, 15, d ? Ui.GREEN : Ui.TXT, true); int p = Ui.dp(this, 14); t.setPadding(p, p, p, p); t.setBackground(Ui.round(this, Ui.CARD, 10)); t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { open = x.id; answer = ""; draw(); scroll.scrollTo(0, 0); } }); root.addView(t, Ui.row(this, 6)); }
        root.addView(Ui.text(this, "Exercices tirés de tes parties", 16, Ui.TXT, true), Ui.row(this, 24)); if (looking) { root.addView(Ui.text(this, "Recherche des coups à revoir…", 14, Ui.DIM, false), Ui.row(this, 6)); return; }
        if (puzzles == null || puzzles.isEmpty()) { root.addView(Ui.text(this, "Joue une partie avec le tracker : tes coups discutables deviendront des exercices.", 14, Ui.DIM, false), Ui.row(this, 6)); return; }
        for (final Object[] q : puzzles) { TextView t = Ui.text(this, "Tour " + q[1] + " · " + q[3], 15, Ui.TXT, true); int p = Ui.dp(this, 14); t.setPadding(p, p, p, p); t.setBackground(Ui.round(this, Ui.CARD, 10)); t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startActivity(new Intent(LearnActivity.this, ReplayActivity.class).putExtra("seed", (String) q[0]).putExtra("turn", (Integer) q[1]).putExtra("index", (Integer) q[2]).putExtra("quiz", true)); } }); root.addView(t, Ui.row(this, 6)); }
    }
    private void lesson(final Lessons.Lesson l) {
        int n = 0; for (String x : l.points) { LinearLayout c = Screen.panel(this, ""); c.setOrientation(LinearLayout.HORIZONTAL); TextView k = Ui.text(this, "" + ++n, 22, Ui.GOLD, true); k.setMinWidth(Ui.dp(this, 34)); c.addView(k); c.addView(Ui.text(this, x, 16, Ui.TXT, false), Ui.lp(0, -2, 1)); root.addView(c, Ui.row(this, 10)); }
        LinearLayout c = Screen.panel(this, "À toi de jouer"); c.addView(Ui.text(this, l.ask, 15, Ui.TXT, false), Ui.row(this, 4)); List<String> o = new ArrayList<String>(Arrays.asList(l.options)); Collections.shuffle(o, new Random(l.id.hashCode()));
        for (final String x : o) { TextView t = Screen.small(this, x, answer.length() > 0 ? null : new View.OnClickListener() { public void onClick(View v) { answer = x; if (x.equals(l.options[0])) prefs.edit().putBoolean(l.id, true).apply(); draw(); } }); t.setMaxLines(2); if (answer.length() > 0) t.setTextColor(x.equals(l.options[0]) ? Ui.GREEN : x.equals(answer) ? Ui.RED : Ui.DIM); c.addView(t, Ui.row(this, 8)); }
        if (answer.length() > 0) { boolean ok = answer.equals(l.options[0]); c.addView(Ui.text(this, ok ? "Bien vu." : "Pas tout à fait.", 16, ok ? Ui.GREEN : Ui.GOLD, true), Ui.row(this, 12)); c.addView(Ui.text(this, l.right, 14, Ui.TXT, false), Ui.row(this, 3)); if (!ok) c.addView(Screen.small(this, "Réessayer", new View.OnClickListener() { public void onClick(View v) { answer = ""; draw(); } }), Ui.row(this, 10)); } root.addView(c, Ui.row(this, 14));
        final int i = Lessons.ALL.indexOf(l); if (i < Lessons.ALL.size() - 1) root.addView(Ui.button(this, "Leçon suivante : " + Lessons.ALL.get(i + 1).title, new View.OnClickListener() { public void onClick(View v) { open = Lessons.ALL.get(i + 1).id; answer = ""; draw(); scroll.scrollTo(0, 0); } }, true), Ui.row(this, 14));
    }
}
