package fr.perso.bgtracker;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Fenetre du graphique "quand monter la taverne", ouverte par l'icone posee sur le bouton du jeu. */
class TavernPanel {
    private final Context c; private final WindowManager wm; private LinearLayout root; private boolean shown;
    private String hero = "", name = "", key = "", room = "", habits = ""; private Tavern.Advice advice; private int turn, tier, hp, stay, view, picked = -1;
    TavernPanel(Context ctx, WindowManager w) { c = ctx; wm = w; }
    boolean open() { return shown; }
    void close() { if (shown) try { wm.removeView(root); } catch (Throwable ignored) { } shown = false; }
    void toggle(GameTracker.State s, Tavern.Advice a) {
        if (shown) { close(); return; }
        picked = -1; key = ""; view = 0; habits = Lobby.habits(History.all(c), s.myHeroCard); root = Ui.box(c, LinearLayout.VERTICAL); root.setBackground(Ui.round(c, 0xFF12151A, 14)); int p = Ui.dp(c, 14); root.setPadding(p, Ui.dp(c, 6), p, p);
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(Ui.dp(c, 440), -2, 2038, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT); l.gravity = Gravity.CENTER;
        update(s, a); try { wm.addView(root, l); shown = true; } catch (Throwable t) { Hs.lastError = "graphique : " + t; }
    }
    void update(GameTracker.State s, Tavern.Advice a) {
        if (root == null) return;
        if (tier != s.tier || view == 0) view = Math.min(6, s.tier + 1);
        hero = s.myHeroCard; name = s.myHero; turn = s.turn; tier = s.tier; hp = s.hp; stay = s.tierTurn; advice = a; room = Lobby.tiers(s); draw();
    }
    private void draw() {
        String k = hero + turn + "/" + tier + "/" + hp + "/" + stay + "/" + view + "/" + picked + "/" + Stats.version + room + (advice == null ? "" : advice.why + "" + advice.score); if (k.equals(key)) return; key = k;
        root.removeAllViews(); LinearLayout h = Ui.box(c, LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(Ui.text(c, "Quand monter la taverne ?", 16, Ui.TXT, true), Ui.lp(0, -2, 1)); TextView x = Ui.text(c, "✕", 18, Ui.TXT, true); x.setGravity(Gravity.CENTER); x.setContentDescription(Lang.tr("Fermer")); x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { close(); } });
        h.addView(x, Ui.lp(Ui.dp(c, 48), Ui.dp(c, 48), 0)); root.addView(h);
        if (Tavern.all == null && Tavern.heroes.isEmpty()) { root.addView(Ui.text(c, Stats.error.contains("taverne") ? "Statistiques indisponibles. Vérifie la connexion, puis redémarre le tracker." : "Chargement des statistiques…", 13, Ui.DIM, false)); return; }
        Tavern.Advice a = advice;
        if (a != null) { root.addView(Ui.text(c, title(a, tier + 1), 14, tint(a), true)); for (String w : a.why) root.addView(Ui.text(c, "• " + w, 12, Ui.TXT, false), Ui.row(c, 2)); } else if (stay == turn) root.addView(Ui.text(c, "Déjà montée ce tour-ci.", 14, Ui.DIM, false));
        LinearLayout t = Ui.box(c, LinearLayout.HORIZONTAL);
        for (int i = 2; i <= 6; i++) {
            final int j = i; TextView b = Ui.text(c, "★" + i, 14, i == view ? Ui.TXT : Ui.DIM, i == view); b.setGravity(Gravity.CENTER); b.setMinHeight(Ui.dp(c, 44)); if (i == view) b.setBackground(Ui.round(c, Ui.HI, 8));
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { view = j; picked = -1; draw(); } }); t.addView(b, Ui.lp(0, -2, 1));
        }
        root.addView(t, Ui.row(c, 6));
        root.addView(Ui.text(c, "Part des joueurs en taverne " + (view - 1) + " qui montent en taverne " + view + ", par tour", 12, Ui.DIM, false), Ui.row(c, 6));
        final double[] mine = Tavern.rates(Tavern.heroes.get(Stats.base(hero)), view - 1, hp), all = Tavern.rates(Tavern.all, view - 1, hp); final int now = view == tier + 1 ? turn : -1; final float d = c.getResources().getDisplayMetrics().density;
        View g = new View(c) {
            private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(final Canvas k) {
                TavernChart.paint(new TavernChart.Pen() {
                    public void bar(float l, float t, float r, float b, float o, int col) { q.setStyle(Paint.Style.FILL); q.setColor(col); Path z = new Path(); o = Math.min(o, b - t); z.addRoundRect(new RectF(l, t, r, b), new float[]{o, o, o, o, 0, 0, 0, 0}, Path.Direction.CW); k.drawPath(z, q); }
                    public void line(float a, float b, float e, float f, float w, int col) { q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(w); q.setColor(col); k.drawLine(a, b, e, f, q); }
                    public void text(String s, float a, float b, float z, int col, boolean bold, int al) { q.setStyle(Paint.Style.FILL); q.setColor(col); q.setTextSize(z); q.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT); q.setTextAlign(al == 0 ? Paint.Align.CENTER : Paint.Align.RIGHT); k.drawText(Lang.tr(s), a, b, q); }
                }, getWidth(), getHeight(), d, mine, all, now, picked);
            }
        };
        g.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View v, MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_UP) { int z = TavernChart.turnAt(e.getX(), v.getWidth(), d); picked = z == picked ? -1 : z; draw(); } return true; } });
        root.addView(g, Ui.row(c, 4)); g.getLayoutParams().height = Ui.dp(c, 180);
        LinearLayout l = Ui.box(c, LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); legend(l, TavernChart.BAR, 12, name); if (now > 0) legend(l, TavernChart.NOW, 12, "Ce tour-ci"); legend(l, TavernChart.MARK, 2, "Tous héros"); root.addView(l, Ui.row(c, 4));
        String s = picked > 0 ? "Tour " + picked + " : " + pct(mine[picked]) + " avec ton héros, " + pct(all[picked]) + " tous héros confondus." : "Touche une barre pour voir le détail."; root.addView(Ui.text(c, s, 13, Ui.TXT, false), Ui.row(c, 6));
        root.addView(Ui.text(c, "Rythme habituel : " + Tavern.curve(hero), 12, Ui.DIM, false), Ui.row(c, 4));
        if (habits.length() > 0) root.addView(Ui.text(c, habits, 12, Ui.DIM, false), Ui.row(c, 2));
        if (room.length() > 0) root.addView(Ui.text(c, "Tavernes adverses : " + room, 12, Ui.DIM, false), Ui.row(c, 2));
    }
    private static String pct(double v) { return v < 0 ? "pas de donnée" : Math.round(v * 100) + " %"; }
    private void legend(LinearLayout l, int color, int height, String s) { View v = new View(c); v.setBackgroundColor(color); l.addView(v, Ui.lp(Ui.dp(c, 12), Ui.dp(c, height), 0)); TextView t = Ui.text(c, s, 12, Ui.DIM, false); t.setPadding(Ui.dp(c, 5), 0, Ui.dp(c, 14), 0); t.setMaxLines(1); l.addView(t); }
    static String title(Tavern.Advice a, int to) { return (a.score >= 55 ? "Bon moment pour la taverne " : a.score >= 30 ? "À toi de voir pour la taverne " : a.verdict.equals("hold") || a.percent >= 30 ? "Mieux vaut attendre pour la taverne " : "Trop tôt pour la taverne ") + to; }
    static int tint(Tavern.Advice a) { return a.score >= 55 ? Ui.GREEN : a.score >= 30 ? Ui.GOLD : a.verdict.equals("hold") || a.percent >= 30 ? Ui.RED : Ui.DIM; }
}
