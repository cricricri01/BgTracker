package fr.perso.bgtracker;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

/** Panneau flottant au-dessus du jeu. */
public class OverlayService extends Service implements Hs.Sink {
    static volatile OverlayService instance;
    static final String STOP = "stop";
    final GameTracker tracker = new GameTracker();
    volatile String file = ""; volatile long lines;
    private volatile boolean live; private volatile String savedSeed = "";
    private Hs.Reader reader; private WindowManager wm; private WindowManager.LayoutParams wp;
    private LinearLayout root, body; private TextView title; private MaxScroll scroll; private LinearLayout tabs, pics, head;
    private int tab = 3; private Advisor.Plan plan; private String planKey = "", wayId = "", openTip = ""; private boolean small; private int open = -1; private String openSeed = "", signature = ""; private String openComp = "", openCard = "";
    private SharedPreferences prefs; private Dots dots, heroDots, pickDots, boardDots; private Floating up; private TextView upText; private TavernPanel chart; private String filterFam = "", filterLevel = ""; private int sort; private boolean filters; private final Set<String> picked = new TreeSet<String>(), spotted = new TreeSet<String>(); private String famSeed = ""; private SimView sim; private Floating badge; private Review review; private String reviewKey = ""; volatile String scene = ""; private volatile boolean focused = true; private String calibrate = ""; private final List<String> pins = new ArrayList<String>();
    private final Runnable render = new Runnable() { public void run() { queued = false; try { draw(); } catch (Throwable t) { Hs.lastError = "affichage : " + t; } } };
    private volatile boolean queued;

    static class MaxScroll extends ScrollView {
        int max; MaxScroll(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST)); }
    }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && STOP.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        return START_NOT_STICKY;
    }
    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("ui", 0);
        for (String s : prefs.getString("pins", "").split(",")) pins.add(s);
        while (pins.size() < 3) pins.add(""); roles = prefs.getBoolean("roles", true);
        try { startForeground(1, notification()); window(); Update.check(new Runnable() { public void run() { if (instance != null) request(); } }); } catch (Throwable t) { Hs.lastError = "démarrage : " + t; stopSelf(); return; }
        instance = this; alive(this, true);
        recorder = new Recorder(new Recorder.Store() {
            public org.json.JSONObject load(String seed) { return History.game(OverlayService.this, seed); }
            public void save(String seed, org.json.JSONObject g) { History.game(OverlayService.this, seed, g); }
        }, new Recorder.Families() { public SimView.Data get(GameTracker.State s) { SimView.Data d = new SimView.Data(); d.tribes.addAll(known); d.complete = d.tribes.size() >= 5; return d; } });
        sim = new SimView(this, new Runnable() { public void run() { request(); } });
        reader = new Hs.Reader(this, this); reader.start();
        Stats.load(this, new Runnable() { public void run() { request(); } });
        request();
    }
    @Override public void onDestroy() {
        instance = null; alive(this, false);
        if (reader != null) reader.quit();
        Ui.MAIN.removeCallbacks(render);
        if (dots != null) { dots.hide(); heroDots.hide(); pickDots.hide(); boardDots.hide(); up.hide(); for (int i = 0; i < 8; i++) clan(i, null); closePeek(); chart.close(); }
        Direct.release(this); if (sim != null) sim.destroy(); brain.shutdownNow();
        if (badge != null) badge.hide();
        try { if (root != null) wm.removeView(root); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    private Notification notification() {
        Notification.Builder b = new Notification.Builder(this);
        if (Build.VERSION.SDK_INT >= 26) try { // classes absentes du SDK de compilation
            Class<?> ch = Class.forName("android.app.NotificationChannel");
            Object o = ch.getConstructor(String.class, CharSequence.class, int.class).newInstance("tracker", Lang.tr("Tracker actif"), 2);
            NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(getSystemService(NOTIFICATION_SERVICE), o);
            Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "tracker");
        } catch (Exception e) { Hs.lastError = "notification : " + e; }
        int imm = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        return b.setSmallIcon(R.drawable.ic_stat).setContentTitle(Lang.tr("BG Tracker actif")).setContentText(Lang.tr("Panneau affiché au-dessus du jeu"))
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), imm))
                .addAction(new Notification.Action.Builder(null, Lang.tr("Arrêter"), PendingIntent.getService(this, 1, new Intent(this, OverlayService.class).setAction(STOP), imm)).build())
                .setOngoing(true).build();
    }

    // ---- journal (thread de lecture)
    public void line(String l) { if (l.contains("GameState.DebugPrintPower() - CREATE_GAME")) finished(); recorder.before(l, tracker); tracker.line(l); lines++; sim.line(l); if (l.contains("EndCurrentTaskList")) recorder.tick(tracker.state()); }
    private volatile Set<String> known = new HashSet<String>();
    private Recorder recorder;
    public void file(String p) { finished(); file = p; live = false; }
    // ---- relance apres une mise a jour : on note que le tracker tourne, et quand
    private long beat; public static void alive(android.content.Context c, boolean on) { c.getSharedPreferences("run", 0).edit().putBoolean("on", on).putString("at", "" + System.currentTimeMillis()).apply(); }
    /** Le tracker tournait-il encore il y a moins de "late" ms ? */
    public static boolean was(android.content.Context c, long late) { SharedPreferences p = c.getSharedPreferences("run", 0); try { return p.getBoolean("on", false) && System.currentTimeMillis() - Long.parseLong(p.getString("at", "0")) < late; } catch (NumberFormatException e) { return false; } }
    public void idle() { long t = System.currentTimeMillis(); if (t - beat > 60000) { beat = t; if (instance != null) alive(this, true); } live = true; finished(); request(); Ui.MAIN.post(pump); }
    private final Runnable pump = new Runnable() { public void run() { if (instance != null) sim.pump(); } };
    String simStatus() { return sim == null ? "" : sim.status + ", familles " + sim.data.tribes + ", " + sim.data.fights.size() + " combats"; }
    public void scene(String m) { scene = m; }
    public void focus(boolean g) { focused = g; }
    private void finished() {
        GameTracker.State s = tracker.state();
        String key = s.seed + "/" + s.place + "/" + s.turn + "/" + s.combats.size();
        if (!s.over || key.equals(savedSeed)) return;
        savedSeed = key; String d = new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date());
        Matcher m = Pattern.compile("(20\\d\\d)[_-](\\d\\d)[_-](\\d\\d)").matcher(file);
        if (m.find()) d = m.group(3) + "/" + m.group(2) + "/" + m.group(1);
        long now = System.currentTimeMillis(); String y = new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date(now)), z = new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date(now - 86400000L)); History.save(this, s, d, d.equals(y) || d.equals(z) ? now : 0); recorder.finish(s, sim.data);
    }
    private void request() { if (!queued) { queued = true; Ui.MAIN.postDelayed(render, 150); } }

    // ---- fenetre
    private View fresh;
    private void window() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        root = Ui.box(this, LinearLayout.VERTICAL); root.setBackground(Ui.round(this, Ui.BG, 18));
        head = Ui.box(this, LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 2));
        title = Ui.text(this, "BG Tracker", 15, Ui.TXT, true); title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(title, Ui.lp(0, -2, 1));
        ImageView less = Ui.icon(this, R.drawable.ic_minus, knob(), Ui.HI, knob() / 2f); less.setContentDescription(Lang.tr("Réduire")); less.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { small = !small; size(); } }); { FrameLayout g = new FrameLayout(this); ImageView gear = Ui.icon(this, R.drawable.ic_gear, knob(), Ui.HI, knob() / 2f); gear.setContentDescription(Lang.tr("Réglages")); gear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab = tab == 5 ? 3 : 5; if (tab != 5) calibrate = ""; scroll.scrollTo(0, 0); request(); } }); g.addView(gear, new FrameLayout.LayoutParams(Ui.dp(this, knob()), Ui.dp(this, knob()))); fresh = new View(this); fresh.setBackground(Ui.round(this, Ui.GOLD, 6)); fresh.setVisibility(View.GONE); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12), Gravity.TOP | Gravity.RIGHT); g.addView(fresh, q); LinearLayout.LayoutParams gp = Ui.lp(-2, -2, 0); gp.rightMargin = Ui.dp(this, 6); head.addView(g, gp); } head.addView(less);
        head.setMinimumHeight(Ui.dp(this, knob())); root.addView(head, Ui.lp(-1, -2, 0)); pics = Ui.box(this, LinearLayout.VERTICAL); { int g = Ui.dp(this, 10); pics.setPadding(g, g, g, g); } pics.setVisibility(View.GONE); root.addView(pics, Ui.lp(-1, -2, 0)); tallies = Ui.box(this, LinearLayout.HORIZONTAL); { int g = Ui.dp(this, 10); tallies.setPadding(g, 0, g, g); } tallies.setVisibility(View.GONE); root.addView(tallies, Ui.lp(-1, -2, 0)); /* -1 comme les autres lignes : sinon Android donne a tout le panneau la largeur de celle-ci */
        scroll = new MaxScroll(this); body = Ui.box(this, LinearLayout.VERTICAL); int p = Ui.dp(this, 14); body.setPadding(p, 0, p, p); scroll.addView(body); root.addView(scroll, Ui.lp(-1, -2, 0));
        tabs = Ui.box(this, LinearLayout.HORIZONTAL); { int g = Ui.dp(this, 10); tabs.setPadding(g, Ui.dp(this, 6), g, g); } root.addView(tabs, Ui.lp(-1, -2, 0));
        int type = Build.VERSION.SDK_INT >= 26 ? 2038 : WindowManager.LayoutParams.TYPE_PHONE;
        wp = new WindowManager.LayoutParams(-2, -2, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        wp.gravity = Gravity.TOP | Gravity.LEFT; wp.x = prefs.getInt("x", Ui.dp(this, 12)); wp.y = prefs.getInt("y", Ui.dp(this, phone() ? 8 : 4));
        if (phone()) wp.y = prefs.getInt("y", Ui.dp(this, 8)); small = prefs.getBoolean("small", true); if (!prefs.getBoolean("v113", false)) { small = true; prefs.edit().putBoolean("v113", true).putBoolean("small", true).apply(); } if (!prefs.getBoolean("v124", false)) prefs.edit().putBoolean("v124", true).putBoolean("rail", false).apply(); rail = prefs.getBoolean("clans", true); counting = prefs.getBoolean("counters", true);
        View.OnTouchListener drag = new View.OnTouchListener() {
            float dx, dy; int sx, sy; boolean moved;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { dx = e.getRawX(); dy = e.getRawY(); if (wp.gravity != (Gravity.TOP | Gravity.LEFT)) { int[] at = new int[2]; root.getLocationOnScreen(at); sx = at[0]; sy = at[1]; } else { sx = wp.x; sy = wp.y; } moved = false; }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    float mx = e.getRawX() - dx, my = e.getRawY() - dy;
                    if (!moved && Math.hypot(mx, my) < Ui.dp(OverlayService.this, 8)) return true;
                    moved = true; wp.gravity = Gravity.TOP | Gravity.LEFT; wp.x = sx + (int) mx; wp.y = sy + (int) my; clamp(); update();
                } else if (e.getAction() == MotionEvent.ACTION_UP) {
                    if (moved) dropped(); else if (small) { small = false; size(); }
                }
                return true;
            }
        }; head.setOnTouchListener(drag); pics.setOnTouchListener(drag); tallies.setOnTouchListener(drag);
        clamp(); measure(); cutout(); anchor(); wm.addView(root, wp); dots = new Dots(this, wm, prefs, Dots.SHOP); heroDots = new Dots(this, wm, prefs, Dots.HERO); pickDots = new Dots(this, wm, prefs, Dots.PICK); boardDots = new Dots(this, wm, prefs, Dots.BOARD);
ImageView logo = new ImageView(this); logo.setImageResource(R.mipmap.ic_launcher); logo.setContentDescription(Lang.tr("BG Tracker actif, ouvrir le panneau"));
        badge = new Floating(this, wm, prefs, logo, Ui.dp(this, 52), Ui.dp(this, 52), 0.22f, 0.42f, new Runnable() { public void run() { small = !small; size(); } });
        chart = new TavernPanel(this, wm); upText = Ui.text(this, "▲", 15, Ui.TXT, true); upText.setGravity(Gravity.CENTER); upText.setMaxLines(1); upText.setContentDescription(Lang.tr("Quand monter la taverne : ouvrir le graphique"));
        up = new Floating(this, wm, prefs, upText, Ui.dp(this, 84), Ui.dp(this, 44), -0.158f, 0.07f, new Runnable() { public void run() { { GameTracker.State s = tracker.state(); chart.toggle(s, upAdvice(s)); } } });
    }

    /** Telephone : le petit cote fait moins de 500 dp. */
    /** Pastilles visibles : en partie, et pas sous le panneau ouvert d'un telephone. */
    private boolean seen() { return live && focused && (small || !phone()); }
    private boolean phone() { DisplayMetrics m = getResources().getDisplayMetrics(); return Math.min(m.widthPixels, m.heightPixels) < Ui.dp(this, 500); }
    /** Boutons de l'en-tete. */
    private int knob() { return phone() ? 36 : 44; }
    private int wide() { return phone() ? 260 : 320; }
    private int big() { return phone() ? 42 : 54; }
    /** Sur telephone, la taverne n'est pas au meme endroit : pas d'etiquette tant que la position n'a pas ete reglee. */
    private boolean placed(String what) { return !phone() || phone() && (what.equals("shop") || what.equals("board")) || calibrate.equals(what) || prefs.getBoolean("set_" + what, false); }
    private DisplayMetrics screen() { DisplayMetrics m = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(m); return m; }
    private void clamp() { DisplayMetrics m = screen(); int k = Ui.dp(this, 120), w = root == null ? 0 : root.getWidth(); if (small && phone() && w > 0) k = Math.min(k, w); wp.x = Math.max(0, Math.min(wp.x, m.widthPixels - k)); wp.y = Math.max(0, Math.min(wp.y, m.heightPixels - Ui.dp(this, 60))); }
    private void measure() {
        DisplayMetrics m = screen(); boolean land = m.widthPixels > m.heightPixels; wp.width = small ? -2 : Math.min(Ui.dp(this, phone() ? 330 : 400), (int) (m.widthPixels * (land ? 0.6f : 0.94f))); head.setVisibility(small ? View.GONE : View.VISIBLE);
        scroll.max = phone() ? Math.max(Ui.dp(this, 150), m.heightPixels - Ui.dp(this, 104)) : (int) (m.heightPixels * 0.62f); int g = Ui.dp(this, phone() ? 5 : 10); tabs.setPadding(g, g / 2, g, g); head.setPadding(Ui.dp(this, 18), Ui.dp(this, phone() ? 6 : 8), Ui.dp(this, phone() ? 6 : 8), phone() ? Ui.dp(this, 2) : 0); if (!small) { if (phone()) wp.y = Math.min(wp.y, Ui.dp(this, 6)); wp.x = Math.max(0, Math.min(wp.x, m.widthPixels - wp.width)); }
        tabs.setVisibility(small ? View.GONE : View.VISIBLE); scroll.setVisibility(small ? View.GONE : View.VISIBLE);
    }
    void veil(boolean on) { int v = on ? View.GONE : View.VISIBLE; for (View x : new View[]{clans[0], clans[1], clans[2], clans[3], clans[4], clans[5], clans[6], clans[7], root, badge == null ? null : badge.v, upText, dots, heroDots, pickDots, boardDots}) if (x != null) x.setVisibility(v); if (on) { closePeek(); if (chart != null) chart.close(); } }
    private void size() { prefs.edit().putBoolean("small", small).apply(); if (small) { wp.gravity = Gravity.TOP | Gravity.LEFT; wp.x = prefs.getInt("x", Ui.dp(this, 12)); wp.y = prefs.getInt("y", Ui.dp(this, phone() ? 8 : 4)); clamp(); } measure(); anchor(); update(); signature = ""; request(); }
    private void update() { try { wm.updateViewLayout(root, wp); } catch (Throwable ignored) { } shade(); }
    /** Le panneau a bouge ou change de taille : les etiquettes qu'il recouvre se cachent. */
    private void shade() { Ui.MAIN.removeCallbacks(shade); Ui.MAIN.postDelayed(shade, 80); }
    private final Runnable shade = new Runnable() { public void run() { if (root == null || instance == null || dots == null) return; int[] a = new int[2]; root.getLocationOnScreen(a); int w = root.getWidth(), h = root.getHeight(); Rect c = Dots.cover; if (c.left == a[0] && c.top == a[1] && c.width() == w && c.height() == h) return; c.set(a[0], a[1], a[0] + w, a[1] + h); for (Dots d : new Dots[]{dots, heroDots, pickDots, boardDots}) if (d != null) d.invalidate(); rail(tracker.state()); } };
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (root != null && instance != null) { clamp(); measure(); anchor(); signature = ""; update(); shopKey = heroKey = pickKey = boardKey = upKey = ""; up.hide(); closePeek(); badge.hide(); chart.close(); request(); } }

    // ---- affichage
    private void draw() {
        GameTracker.State s = tracker.state(); spot(s); think(s); compute(s); marks(s); sellMarks(s); heroMarks(s); pickMarks(s); upMark(s); rail(s); shade(); reviews(s);
        // Accueil (HUB) et salon Champs de bataille (BACON) ; si l'ecran est inconnu, on montre le logo hors partie.
        if (Ui.MAC) root.setVisibility(focused ? View.VISIBLE : View.GONE);
        boolean menu = scene.length() == 0 ? !s.inGame || s.over : scene.equals("HUB") || scene.equals("BACON");
        badge.show(menu && live && focused ? scene.length() == 0 ? "HUB" : scene : "");
        if (!s.seed.equals(openSeed)) { openSeed = s.seed; open = -1; }
        StringBuilder k = new StringBuilder().append(tab).append(rating).append(small).append(tallyKey(s)).append(live).append(open).append(openComp).append(openCard).append(pins).append(calibrate).append(sim.version).append(reviewKey).append(picked).append(spotted).append(filterFam).append(filterLevel).append(sort).append(filters).append(planKey).append(folds).append(cardTier).append(cardFam).append(cardTag).append(rail).append(moveKey).append(openTag).append(roles).append(s.gold).append(s.hp).append(sim.data.spot == null ? 0 : Math.round(sim.data.spot.betterWon + sim.data.spot.won)).append(openTip).append(s.tier).append(s.tierTurn).append(s.mine).append(s.golden).append(s.inCombat).append(Stats.version).append(s.inGame).append(s.over).append(s.turn).append(s.choosing).append(s.combats.size()).append(Hs.lastError).append(tracker.truncated).append(Update.stamp());
        for (GameTracker.HeroChoice h : s.choices) k.append(h.cardId).append(h.locked);
        for (GameTracker.Player p : s.players) k.append('|').append(p.playerId).append(p.name).append(p.place).append(',').append(p.tier).append(',').append(p.hp).append(p.next).append(p.board == null ? -1 : p.board.turn).append(p.board == null ? "" : names(p.board));
        if (k.toString().equals(signature)) return;
        signature = k.toString();
        GameTracker.Player next = null; for (GameTracker.Player p : s.players) if (p.next) next = p;
        int ph = !s.inGame ? 0 : s.over ? 4 : s.choosing ? 1 : s.inCombat && s.options.isEmpty() ? 3 : 2; if (ph != phase) { phase = ph; if (tab != 5) tab = 3; folds.clear(); if (scroll != null) scroll.scrollTo(0, 0); }
        title.setText(Lang.tr(status(s, next))); pictures(s); tallies.removeAllViews(); if (small && !phone()) tally(tallies, s, 4); tallies.setVisibility(tallies.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        fresh.setVisibility(Update.url.length() > 0 ? View.VISIBLE : View.GONE); if (small) return;
        tabs.removeAllViews(); String[] n = {"Jouer", "Adversaires", "Compos"}; int[] ids = {3, 0, 1};
        for (int i = 0; i < 3; i++) {
            final int j = ids[i]; boolean on = tab == j || j == 1 && tab == 4; TextView t = Ui.text(this, n[i], phone() ? 13 : 15, on ? 0xFF12151A : Ui.DIM, true); t.setGravity(Gravity.CENTER);
            t.setMinHeight(Ui.dp(this, phone() ? 34 : 46)); if (on) t.setBackground(Ui.round(this, Ui.TXT, phone() ? 12 : 14));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab = j; scroll.scrollTo(0, 0); request(); } });
            tabs.addView(t, Ui.lp(0, -2, 1));
        }
        body.removeAllViews();
        if (Hs.lastError.length() > 0) note(Hs.lastError, Ui.RED);
        if (tracker.truncated) note("Journal plein : le jeu a cessé d'écrire. Ferme et relance Hearthstone, la partie reprendra et les plateaux vus seront gardés.", Ui.RED);
        if (tab == 3) { advice(s); counters(s); } else if (tab == 5) settings(s); else if (tab == 4) cardsTab(s); else if (tab == 1) comps(); else game(s);
    }
    /** "Vendre X, monter en ★3, acheter Y et Z" */
    private static String shortPlan(Engine.Line l) {
        List<String> r = new ArrayList<String>(); String last = ""; for (Engine.Step q : l.steps) { boolean same = q.kind.equals(last) && (q.kind.equals("buy") || q.kind.equals("sell")); if (same) r.set(r.size() - 1, r.get(r.size() - 1) + " + " + q.text); else { Engine.Line one = new Engine.Line(); one.steps.add(q); r.add(brief(one)); } last = q.kind; } return Engine.join(r, ", ");
    }
    private int phase = -1; private final Set<String> folds = new HashSet<String>();
    /** Une seule phrase utile, selon le moment. */
    private String headline(GameTracker.State s, GameTracker.Player next) {
        if (!live) return "Lecture du journal…"; if (!s.inGame) return "BG Tracker"; if (s.over) return "Terminé : " + place(s.place) + (small ? ". Touche pour le bilan" : ""); if (!s.battlegrounds) return "BG Tracker";
        if (s.choosing) { GameTracker.HeroChoice b = null; double v = 9; for (GameTracker.HeroChoice h : GameTracker.open(s)) { Stats.Hero x = Stats.hero(h.cardId); if (x != null && x.avg < v) { v = x.avg; b = h; } } return b == null ? "Choix du héros" : String.format(Locale.FRANCE, "Héros conseillé : %s (%.2f)", b.name, v); }
        if (s.discover && plan != null && !plan.options.isEmpty() && plan.options.get(0).score > 0.3) return "Choisis " + plan.options.get(0).name;
        if (s.inCombat) return fight(s) != null ? "Combat : " + shortOdds(fight(s)) : "Combat" + (next == null ? "" : " contre " + next.name);
        if (move != null && move.turn == s.turn && move.best != null && small) { if (move.best.steps.isEmpty()) { SimView.Odds o = families(s).spot; return o != null && o.betterWon - o.won >= 3 ? String.format(Locale.FRANCE, "Change l'ordre : %.0f %% → %.0f %%", o.won, o.betterWon) : "Rien de plus à faire : place tes serviteurs"; } String b = shortPlan(move.best); return (move.danger.length() > 0 ? "⚠ Danger. " : "") + b.substring(0, 1).toUpperCase(Locale.FRANCE) + b.substring(1) + (move.danger.length() > 0 ? "" : s.turn >= 6 && move.scale != null && move.scale.level >= 3 && !move.scale.cards.isEmpty() ? ". Cherche " + names(Collections.singletonList(move.scale.cards.get(0).id)) : ""); }
        return "Tour " + s.turn + (next == null ? "" : " · " + next.name);
    }
    /** Bandeau reduit : image de chaque carte citee, avec ce qu'il faut en faire. */
private void pictures(GameTracker.State s) {
        pics.removeAllViews(); boolean alert = false; if (small && phone()) { alert = dock() > 0 ? column(s) : slim(s); if (dock() > 0) tally(pics, s, 2); Ui.MAIN.removeCallbacks(fit); Ui.MAIN.postDelayed(fit, 60); android.graphics.drawable.GradientDrawable g = Ui.glass(this, dock() > 0 ? 18 : 22); if (alert) g.setStroke(Ui.dp(this, 1), Ui.RED); if (root != null) root.setBackground(g); pics.setVisibility(View.VISIBLE); return; } { int g = Ui.dp(this, 10); pics.setPadding(g, g, g, g); } if (small) { Ui.MAIN.removeCallbacks(fit); Ui.MAIN.postDelayed(fit, 60);
            GameTracker.Player next = null; for (GameTracker.Player p : s.players) if (p.next) next = p; String one = null;
            if (!live || !s.inGame || s.over || !s.battlegrounds) one = headline(s, next);
            else if (s.choosing) { GameTracker.HeroChoice b = null; double v = 9; for (GameTracker.HeroChoice h : GameTracker.open(s)) { Stats.Hero x = Stats.hero(h.cardId); if (x != null && x.avg < v) { v = x.avg; b = h; } } if (b == null) one = "Choix du héros"; else wide(tile(b.cardId, big(), Ui.GOLD), b.name, Ui.GOLD, String.format(Locale.FRANCE, "Place moyenne %.2f", v), Ui.DIM); }
            else if (s.discover) { Advisor.Tip t = plan == null || plan.options.isEmpty() ? null : plan.options.get(0); if (t == null || t.score <= 0.3 && !ranked(plan.options)) one = "Choix libre : prends ce qui aide maintenant"; else wide(tile(t.cardId, big(), Ui.GOLD), "Prends " + t.name, Ui.GOLD, t.why.isEmpty() ? "Meilleure option selon les stats" : first(t.why.get(0)), Ui.DIM); }
            else if (s.inCombat) { SimView.Odds o = fight(s); if (o == null) one = "Combat" + (next == null ? "" : " contre " + next.name); else { LinearLayout h = Ui.box(this, LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL); h.addView(Ui.text(this, "Combat", 16, Ui.TXT, true), Ui.lp(0, -2, 1)); h.addView(Ui.text(this, o.die >= 1 ? String.format(Locale.FRANCE, "%.0f %% de risque d'élimination", o.die) : o.lost >= 1 ? String.format(Locale.FRANCE, "Si tu perds : environ −%.0f PV", o.taken) : String.format(Locale.FRANCE, "Environ +%.0f dégâts", o.dealt), 13, o.die >= 1 ? Ui.RED : Ui.DIM, o.die >= 1)); pics.addView(h, Ui.lp(Ui.dp(this, wide()), -2, 0)); LinearLayout.LayoutParams q = Ui.lp(Ui.dp(this, wide()), -2, 0); q.topMargin = Ui.dp(this, 8); pics.addView(Ui.bar(this, o.won, o.tied, o.lost), q); } }
            else if (move != null && move.turn == s.turn && move.best != null) alert = moves(s); else one = "Tour " + Math.max(1, s.turn) + (next == null ? "" : ", contre " + next.name);
            if (one != null) { TextView t = Ui.text(this, one, 15, Ui.TXT, true); int g = Ui.dp(this, 6); t.setPadding(g, g, g, g); pics.addView(t, Ui.lp(-2, -2, 0)); }
        }
        android.graphics.drawable.GradientDrawable d = small ? Ui.glass(this, 18) : Ui.round(this, Ui.BG, 18); if (!small) d.setStroke(Math.max(1, Ui.dp(this, 1)), Ui.EDGE); if (alert) d.setStroke(Ui.dp(this, 2), Ui.RED); if (root != null) root.setBackground(d); pics.setVisibility(small ? View.VISIBLE : View.GONE);
    }
    // ---- telephone large : le conseil se range dans la bande libre a droite ou a gauche du plateau
    /** 0 : libre, 1 : colonne a gauche, 2 : colonne a droite. */
    private int dock() {
        DisplayMetrics m = screen(); if (!phone() || m.widthPixels < 1.9f * m.heightPixels) return 0; String d = prefs.getString("side", ""); return d.equals("free") ? 0 : d.equals("L") ? 1 : d.equals("R") ? 2 : 1; // au depart a gauche : a droite il y a la jauge d'or
    }
    /** Cote de la camera quand le telephone est couche : 1 gauche, 2 droite. */
    private int camera() { return wm.getDefaultDisplay().getRotation() == 3 ? 2 : 1; }
    /** Autorise la fenetre a occuper la zone de la camera, sinon Android la decale. Champ absent du SDK de compilation. */
    private void cutout() { if (Build.VERSION.SDK_INT >= 28) try { WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(wp, Build.VERSION.SDK_INT >= 30 ? 3 : 1); } catch (Throwable ignored) { } }
    private void anchor() {
        int d = dock(); if (d == 0) { wp.gravity = Gravity.TOP | Gravity.LEFT; return; } DisplayMetrics m = screen();
        if (small) { wp.gravity = Gravity.CENTER_VERTICAL | (d == 1 ? Gravity.LEFT : Gravity.RIGHT); wp.x = Ui.dp(this, d == camera() ? 32 : 6); wp.y = prefs.getInt("sy", 0); }
        else { wp.gravity = Gravity.TOP | Gravity.LEFT; int e = Ui.dp(this, d == camera() ? 32 : 8); wp.x = d == 1 ? e : Math.max(0, m.widthPixels - wp.width - e); wp.y = Ui.dp(this, 6); }
    }
    /** Fin de glissement : pres d'un bord on se range en colonne, ailleurs on reste en ligne. */
    private void dropped() {
        DisplayMetrics m = screen(); int edge = Ui.dp(this, 36); if (small && phone() && m.widthPixels >= 1.9f * m.heightPixels) { boolean l = wp.x < edge, q = wp.x + root.getWidth() > m.widthPixels - edge; prefs.edit().putString("side", l ? "L" : q ? "R" : "free").apply(); if (l || q) { int h = root.getHeight(), top = (m.heightPixels - h) / 2; prefs.edit().putInt("sy", Math.max(-top, Math.min(top, wp.y - top))).apply(); anchor(); signature = ""; update(); request(); return; } signature = ""; request(); }
        prefs.edit().putInt("x", wp.x).putInt("y", wp.y).apply();
    }
    /** La ligne libre s'allonge selon le conseil : elle ne doit jamais sortir de l'ecran. */
    private final Runnable fit = new Runnable() { public void run() { if (root == null || instance == null || !small || wp.gravity != (Gravity.TOP | Gravity.LEFT)) return; DisplayMetrics m = screen(); int from = wp.x == fitted ? prefs.getInt("x", wp.x) : wp.x, x = Math.max(0, Math.min(from, m.widthPixels - root.getWidth())), y = Math.max(0, Math.min(wp.y, m.heightPixels - root.getHeight())); if (x != wp.x || y != wp.y) { wp.x = x; wp.y = y; fitted = x; update(); } } }; private int fitted = -1;
    // ---- compteurs
    private LinearLayout tallies; private boolean counting = true;
    private static int hand(GameTracker.State s) { int n = 0; for (GameTracker.Coin c : s.coins) n += c.gold; return n; }
    private String tallyKey(GameTracker.State s) { StringBuilder k = new StringBuilder().append(counting); if (move != null && move.aim != null) k.append(move.turn).append(face(move.aim)).append((int) move.aim.now).append((int) move.aim.pace); if (counting) for (Counters.Count c : Counters.of(s)) k.append(c.name).append(c.value); return k.toString(); }
    /** Les plus utiles, a cote du conseil reduit : image et valeur. */
    private void tally(LinearLayout to, GameTracker.State s, int max) {
        if (!live) return; Engine.Aim a = move == null || move.turn != s.turn || s.inCombat ? null : move.aim; if (a != null && a.phase > 0 && a.phase < 3 && face(a).length() > 0) { LinearLayout b = Ui.box(this, max == 2 ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); b.setGravity(Gravity.CENTER); b.addView(dot(face(a), max == 2 ? 24 : 26, Ui.GOLD)); TextView t = Ui.num(this, "+" + big(a.now) + "/" + big(a.pace), max == 2 ? 11 : 14, pace(a)); t.setGravity(Gravity.CENTER); t.setMaxLines(1); if (max > 2) t.setPadding(Ui.dp(this, 5), 0, Ui.dp(this, 12), 0); b.addView(t); b.setContentDescription(Lang.tr(a.title)); LinearLayout.LayoutParams p = Ui.lp(max == 2 ? Ui.dp(this, 50) : -2, -2, 0); if (max == 2) p.topMargin = Ui.dp(this, 6); to.addView(b, p); max--; }
        if (!counting) return; boolean tall = to == pics; for (Counters.Count c : Counters.top(s, max)) { LinearLayout b = Ui.box(this, tall ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL); b.setGravity(Gravity.CENTER); b.addView(dot(c.id, tall ? 22 : 26, 0)); TextView t = Ui.num(this, c.value, tall ? 12 : 14, Ui.TXT); t.setGravity(Gravity.CENTER); t.setMaxLines(1); if (max > 2) t.setPadding(Ui.dp(this, 5), 0, Ui.dp(this, 12), 0); b.addView(t); b.setContentDescription(Lang.tr(c.name) + " " + c.value); LinearLayout.LayoutParams p = Ui.lp(tall ? Ui.dp(this, 50) : -2, -2, 0); if (tall) p.topMargin = Ui.dp(this, 5); to.addView(b, p); }
    }
    /** Tous les compteurs, expliques, dans le panneau ouvert. */
    private void counters(GameTracker.State s) {
        if (!counting) return; List<Counters.Count> l = Counters.of(s); if (l.isEmpty()) return; LinearLayout c = card(Ui.CARD); c.addView(Ui.text(this, "Compteurs", 14, Ui.TXT, true));
        for (int pass = 0; pass < 2; pass++) for (Counters.Count x : l) { if (x.main != (pass == 0)) continue; LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL), b = Ui.box(this, LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(dot(x.id, 34, 0)); b.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 8), 0); b.addView(Ui.text(this, x.name, 13, Ui.TXT, true)); b.addView(Ui.text(this, x.why, 12, Ui.DIM, false)); r.addView(b, Ui.lp(0, -2, 1)); r.addView(Ui.num(this, x.value, 17, x.main ? Ui.GOLD : Ui.TXT)); c.addView(r, Ui.row(this, 9)); }
    }
    private void put(LinearLayout c, View v, float top) { LinearLayout.LayoutParams p = v.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) v.getLayoutParams() : Ui.lp(-2, -2, 0); p.topMargin = Ui.dp(this, top); c.addView(v, p); }
    private void label(LinearLayout c, String t, float sp, int color, float top) { TextView v = Ui.text(this, t, sp, color, true); v.setGravity(Gravity.CENTER); v.setMaxLines(1); put(c, v, top); }
    private void sum(LinearLayout c, double won, float top) { put(c, Ui.num(this, String.format(Locale.FRANCE, "%.0f %%", won), 17, won >= 50 ? Ui.GREEN : won >= 35 ? Ui.TXT : Ui.RED), top); }
    private boolean column(GameTracker.State s) {
        int g = Ui.dp(this, 5); pics.setPadding(g, g, g, g); LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER_HORIZONTAL); c.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 3)); pics.addView(c, Ui.lp(Ui.dp(this, 50), -2, 0)); GameTracker.Player next = null; for (GameTracker.Player p : s.players) if (p.next) next = p; boolean danger = false;
        if (!live || !s.inGame || !s.battlegrounds) { put(c, Ui.icon(this, R.drawable.ic_stat, 32, 0x00FFFFFF, 16), 0); return false; }
        if (s.over) { label(c, s.place > 0 ? place(s.place) : "Fin", 17, s.place > 0 && s.place <= 4 ? Ui.GREEN : Ui.RED, 2); label(c, "Bilan", 11, Ui.DIM, 1); return false; }
        if (s.choosing) { GameTracker.HeroChoice b = null; double v = 9; for (GameTracker.HeroChoice h : GameTracker.open(s)) { Stats.Hero x = Stats.hero(h.cardId); if (x != null && x.avg < v) { v = x.avg; b = h; } } if (b == null) label(c, "Héros", 12, Ui.TXT, 4); else { put(c, dot(b.cardId, 42, Ui.GOLD), 0); label(c, String.format(Locale.FRANCE, "%.2f", v), 13, Ui.GOLD, 3); c.setContentDescription(b.name); } return false; }
        if (s.discover) { Advisor.Tip t = plan == null || plan.options.isEmpty() ? null : plan.options.get(0); if (t == null || t.score <= 0.3 && !ranked(plan.options)) { label(c, "Choix", 12, Ui.TXT, 4); label(c, "libre", 12, Ui.TXT, 0); } else { put(c, dot(t.cardId, 42, Ui.GOLD), 0); label(c, "Prends", 12, Ui.GOLD, 3); c.setContentDescription(t.name); } return false; }
        if (s.inCombat) { SimView.Odds o = fight(s); if (o == null) { label(c, "Combat", 12, Ui.TXT, 6); return false; } sum(c, o.won, 0); LinearLayout b = thin(o); b.setLayoutParams(Ui.lp(Ui.dp(this, 42), Ui.dp(this, 5), 0)); put(c, b, 3); label(c, o.lost >= 1 ? String.format(Locale.FRANCE, "−%.0f PV", o.taken) : String.format(Locale.FRANCE, "+%.0f", o.dealt), 12, o.die >= 1 ? Ui.RED : Ui.DIM, 4); return o.die >= 10; }
        if (move == null || move.turn != s.turn || move.best == null) { label(c, "T" + Math.max(1, s.turn), 15, Ui.TXT, 4); return false; }
        danger = move.danger.length() > 0; List<Engine.Step> l = move.best.steps; SimView.Odds o = families(s).spot;
        if (l.isEmpty()) { boolean b = o != null && better(o); label(c, b ? "Ordre" : "Prêt", 12, b ? Ui.GOLD : Ui.TXT, 1); if (o != null) sum(c, b ? o.betterWon : o.won, 1); }
        else { Engine.Step q = l.get(0); put(c, mark(q, 42), 0); label(c, verb(q.kind), 12, verbTint(q.kind), 3); c.setContentDescription(Lang.tr(title(q))); for (int i = 1; i < Math.min(4, l.size()); i++) { View m = mark(l.get(i), 28); m.setContentDescription(Lang.tr(title(l.get(i)))); put(c, m, i == 1 ? 7 : 5); } }
        Tavern.Advice a = s.tier < 6 ? upAdvice(s) : null; if (a != null || danger) { View v = new View(this); v.setBackgroundColor(Ui.EDGE); v.setLayoutParams(Ui.lp(Ui.dp(this, 30), Math.max(1, Ui.dp(this, 1)), 0)); put(c, v, 7); }
        if (a != null) label(c, String.format(Locale.FRANCE, "▲ %.0f %%", a.percent), 12, TavernPanel.tint(a), 5); if (danger) label(c, s.hp + " PV", 12, Ui.RED, 3); return danger;
    }
    // ---- telephone : une seule ligne fine, le prochain coup d'abord
    private TextView say(LinearLayout r, String t, float sp, int color, int max, float left) { TextView v = Ui.text(this, t, sp, color, true); v.setMaxLines(1); v.setEllipsize(android.text.TextUtils.TruncateAt.END); v.setMaxWidth(Ui.dp(this, max)); LinearLayout.LayoutParams p = Ui.lp(-2, -2, 0); p.leftMargin = Ui.dp(this, left); r.addView(v, p); return v; }
    private View dot(String id, int size, int tint) { FrameLayout f = new FrameLayout(this); int g = Ui.dp(this, tint == 0 ? 0 : 2); f.setPadding(g, g, g, g); if (tint != 0) f.setBackground(Ui.round(this, tint, size / 2f)); ImageView v = pic(id, size); v.setBackground(Ui.round(this, 0xFF262C36, size / 2f)); f.addView(v, new FrameLayout.LayoutParams(-1, -1)); f.setLayoutParams(Ui.lp(Ui.dp(this, size), Ui.dp(this, size), 0)); return f; }
    private View mark(Engine.Step q, int size) { if (q.kind.equals("up")) { TextView t = Ui.text(this, "★" + (q.text.matches("\\d") ? q.text : "" + (tracker.state().tier + 1)), size * 0.4f, 0xFF1D1503, true); t.setGravity(Gravity.CENTER); t.setBackground(Ui.round(this, Ui.GOLD, size / 2f)); t.setLayoutParams(Ui.lp(Ui.dp(this, size), Ui.dp(this, size), 0)); return t; } return q.id.length() > 0 && !q.kind.equals("power") ? dot(q.id, size, verbTint(q.kind)) : Ui.icon(this, q.kind.equals("power") ? R.drawable.ic_power : R.drawable.ic_roll, size, 0x33FFFFFF, size / 2f); }
    private boolean slim(GameTracker.State s) {
        int g = Ui.dp(this, 5); pics.setPadding(g, g, g, g); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(Ui.dp(this, 32)); pics.addView(r, Ui.lp(-2, -2, 0)); GameTracker.Player next = null; for (GameTracker.Player p : s.players) if (p.next) next = p; boolean danger = false; String one = null;
        if (!live || !s.inGame || s.over || !s.battlegrounds) one = headline(s, next);
        else if (s.choosing) { GameTracker.HeroChoice b = null; double v = 9; for (GameTracker.HeroChoice h : GameTracker.open(s)) { Stats.Hero x = Stats.hero(h.cardId); if (x != null && x.avg < v) { v = x.avg; b = h; } } if (b == null) one = "Choix du héros"; else { r.addView(dot(b.cardId, 32, Ui.GOLD)); say(r, b.name, 14, Ui.TXT, 170, 8); say(r, String.format(Locale.FRANCE, "%.2f", v), 13, Ui.GOLD, 60, 8); } }
        else if (s.discover) { Advisor.Tip t = plan == null || plan.options.isEmpty() ? null : plan.options.get(0); if (t == null || t.score <= 0.3 && !ranked(plan.options)) one = "Choix libre"; else { r.addView(dot(t.cardId, 32, Ui.GOLD)); say(r, "Prends", 13, Ui.GOLD, 80, 8); say(r, t.name, 13, Ui.TXT, 150, 5); } }
        else if (s.inCombat) { SimView.Odds o = fight(s); if (o == null) one = "Combat" + (next == null ? "" : " contre " + next.name); else { TextView n = Ui.num(this, String.format(Locale.FRANCE, "%.0f %%", o.won), 18, o.won >= 50 ? Ui.GREEN : o.won >= 35 ? Ui.TXT : Ui.RED); LinearLayout.LayoutParams p = Ui.lp(-2, -2, 0); p.leftMargin = Ui.dp(this, 8); r.addView(n, p); r.addView(thin(o), thinAt()); say(r, o.die >= 1 ? String.format(Locale.FRANCE, "%.0f %% de risque d'élimination", o.die) : o.lost >= 1 ? String.format(Locale.FRANCE, "−%.0f PV si perdu", o.taken) : String.format(Locale.FRANCE, "+%.0f dégâts", o.dealt), 12, o.die >= 1 ? Ui.RED : Ui.DIM, 190, 10).setPadding(0, 0, Ui.dp(this, 8), 0); danger = o.die >= 10; } }
        else if (move != null && move.turn == s.turn && move.best != null) {
            danger = move.danger.length() > 0; List<Engine.Step> l = move.best.steps; SimView.Odds o = families(s).spot;
            if (l.isEmpty() && o != null && better(o)) { say(r, "Ordre", 13, Ui.GOLD, 80, 8); int i = 0; for (String id : o.order) { View v = dot(Engine.base(id), 28, 0); ((LinearLayout.LayoutParams) v.getLayoutParams()).leftMargin = Ui.dp(this, i++ == 0 ? 8 : 3); r.addView(v); } say(r, String.format(Locale.FRANCE, "%.0f → %.0f %%", o.won, o.betterWon), 13, Ui.GREEN, 110, 8).setPadding(0, 0, Ui.dp(this, 8), 0); }
            else if (l.isEmpty()) { say(r, "Place tes serviteurs", 13, Ui.TXT, 170, 8); if (o != null) say(r, String.format(Locale.FRANCE, "%.0f %%", o.won), 14, o.won >= 50 ? Ui.GREEN : o.won >= 35 ? Ui.TXT : Ui.RED, 60, 8).setPadding(0, 0, Ui.dp(this, 8), 0); }
            else { Engine.Step q = l.get(0); r.addView(mark(q, 32)); say(r, verb(q.kind), 13, verbTint(q.kind), 90, 8); String n = q.id.length() > 0 && !q.kind.equals("power") ? Stats.name(q.id) : null; if (n != null) say(r, n, 13, Ui.TXT, 120, 5);
                for (int i = 1; i < Math.min(5, l.size()); i++) { ImageView v = new ImageView(this); v.setImageResource(R.drawable.ic_next); v.setAlpha(0.45f); LinearLayout.LayoutParams p = Ui.lp(Ui.dp(this, 12), Ui.dp(this, 20), 0); p.leftMargin = Ui.dp(this, i == 1 ? 7 : 2); p.rightMargin = Ui.dp(this, 2); r.addView(v, p); View m = mark(l.get(i), 26); m.setContentDescription(Lang.tr(title(l.get(i)))); r.addView(m); }
                r.setContentDescription(Lang.tr(title(q))); }
            Tavern.Advice a = s.tier < 6 ? upAdvice(s) : null; if (a != null || danger) { View v = new View(this); v.setBackgroundColor(Ui.EDGE); LinearLayout.LayoutParams p = Ui.lp(Math.max(1, Ui.dp(this, 1)), Ui.dp(this, 18), 0); p.leftMargin = Ui.dp(this, 9); r.addView(v, p); }
            if (a != null) say(r, String.format(Locale.FRANCE, "▲ %.0f %%", a.percent), 12, TavernPanel.tint(a), 70, 8).setPadding(0, 0, Ui.dp(this, danger ? 0 : 8), 0); if (danger) say(r, s.hp + " PV", 12, Ui.RED, 70, 8).setPadding(0, 0, Ui.dp(this, 8), 0);
        } else one = "Tour " + Math.max(1, s.turn) + (next == null ? "" : ", contre " + next.name);
        if (one != null) say(r, one, 13, Ui.TXT, 260, 8).setPadding(0, 0, Ui.dp(this, 8), 0); return danger;
    }
    /** Barre de chances sans texte, pour la ligne fine. */
    private LinearLayout thin(SimView.Odds o) { LinearLayout b = Ui.box(this, LinearLayout.HORIZONTAL); double[] w = {o.won, o.tied, o.lost}; int[] c = {Ui.GREEN, 0xFF6B7380, Ui.RED}; boolean first = true; for (int i = 0; i < 3; i++) if (w[i] >= 1) { View v = new View(this); v.setBackground(Ui.round(this, c[i], 3)); LinearLayout.LayoutParams p = Ui.lp(0, Ui.dp(this, 6), (float) w[i]); p.leftMargin = first ? 0 : Ui.dp(this, 2); first = false; b.addView(v, p); } return b; }
    private LinearLayout.LayoutParams thinAt() { LinearLayout.LayoutParams p = Ui.lp(Ui.dp(this, 110), Ui.dp(this, 6), 0); p.leftMargin = Ui.dp(this, 10); return p; }
    private static String first(String t) { int i = t.indexOf(". "); return i > 0 ? t.substring(0, i + 1) : t; }
    /** En-tete du panneau ouvert. */
    private String status(GameTracker.State s, GameTracker.Player next) {
        if (tab == 5 && !small) return "Réglages";
        if (!live || !s.inGame || s.over || !s.battlegrounds || s.choosing || s.turn == 0) return s.choosing ? "Choix du héros" : headline(s, next); if (tab == 1) return "Compos jouables ici"; if (tab == 4) return "Toutes les cartes";
        int n = 0; for (GameTracker.Player p : s.players) if (!p.dead) n++; return "Tour " + s.turn + (tab == 0 ? ", " + n + " joueurs en vie" : ", " + s.gold + " or, " + s.hp + " PV");
    }
    /** Image carree, bordee de la couleur de l'action. */
    private FrameLayout tile(String id, int size, int tint) {
        FrameLayout f = new FrameLayout(this); int g = Ui.dp(this, tint == 0 ? 0 : 3); f.setPadding(g, g, g, g); if (tint != 0) f.setBackground(Ui.round(this, tint, 14)); ImageView v = pic(id, size); v.setBackground(Ui.round(this, 0xFF262C36, tint == 0 ? 13 : 11)); f.addView(v, new FrameLayout.LayoutParams(-1, -1)); f.setLayoutParams(Ui.lp(Ui.dp(this, size), Ui.dp(this, size), 0)); return f;
    }
    private View star(int tier, int size) { TextView t = Ui.text(this, "★" + tier, size * 0.36f, 0xFF1D1503, true); t.setGravity(Gravity.CENTER); t.setBackground(Ui.round(this, Ui.GOLD, 14)); t.setLayoutParams(Ui.lp(Ui.dp(this, size), Ui.dp(this, size), 0)); return t; }
    private static String verb(String k) { return k.equals("coin") ? "Joue" : k.equals("sell") ? "Vends" : k.equals("buy") ? "Achète" : k.equals("up") ? "Monte" : k.equals("power") ? "Pouvoir" : k.equals("freeze") ? "Gèle" : "Actualise"; }
    private static int verbTint(String k) { return k.equals("sell") ? Ui.RED : k.equals("buy") || k.equals("up") || k.equals("coin") ? Ui.GOLD : k.equals("freeze") ? 0xFF8FC4F2 : Ui.TXT; }
    private View art(Engine.Step q, int size) { return q.kind.equals("up") ? star(q.text.matches("\\d") ? Integer.parseInt(q.text) : tracker.state().tier + 1, size) : q.id.length() > 0 && !q.kind.equals("power") ? tile(q.id, size, verbTint(q.kind)) : Ui.icon(this, q.kind.equals("power") ? R.drawable.ic_power : R.drawable.ic_roll, size, Ui.HI, 14); }
    private void wide(View img, String a, int ca, String b, int cb) {
        LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL), c = Ui.box(this, LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER_VERTICAL); if (img != null) r.addView(img); c.setPadding(Ui.dp(this, img == null ? 6 : 12), 0, Ui.dp(this, 6), 0);
        for (int i = 0; i < 2; i++) { String x = i == 0 ? a : b; if (x.length() == 0) continue; TextView t = Ui.text(this, x, i == 0 ? 17 : 13, i == 0 ? ca : cb, i == 0); t.setMaxLines(i == 0 ? 1 : 2); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setMaxWidth(Ui.dp(this, 250)); c.addView(t, Ui.lp(-2, -2, 0)); } r.addView(c, Ui.lp(-2, -2, 0)); pics.addView(r, Ui.lp(-2, -2, 0));
    }
    /** Les actions du tour, dans l'ordre. Vrai si je suis en danger. */
    private boolean moves(GameTracker.State s) {
        List<Engine.Step> l = move.best.steps; boolean dead = s.hp > 0 && s.turn >= 5 && s.hp <= Engine.hit(s.turn), alert = move.danger.length() > 0; int real = 0; for (Engine.Step q : l) if (!q.kind.equals("roll")) real++;
        if (l.isEmpty()) { SimView.Odds o = families(s).spot; if (o != null && better(o)) { orderHead(pics, "Change l'ordre", o, wide()); order(pics, o.order, wide()); } else wide(null, "Place tes serviteurs", Ui.TXT, o == null ? "Plus rien d'utile à acheter" : String.format(Locale.FRANCE, "%.0f %% de victoire au prochain combat", o.won), o != null && o.won < 40 ? Ui.RED : Ui.DIM); }
        else if (real == 1 && l.get(0).kind.equals("up")) { Tavern.Advice a = upAdvice(s); wide(star(s.tier + 1, big()), "Monte maintenant", Ui.GOLD, a == null ? "Mieux que d'acheter ce tour" : String.format(Locale.FRANCE, "%.0f %% des joueurs montent ici", a.percent), Ui.DIM); }
        else {
            LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); int n = 0; r.setGravity(Gravity.TOP);
            for (Engine.Step q : l) { if (n == 6) break; if (n++ > 0) { ImageView v = new ImageView(this); v.setImageResource(R.drawable.ic_next); v.setAlpha(0.6f); LinearLayout.LayoutParams p = Ui.lp(Ui.dp(this, 16), Ui.dp(this, big()), 0); r.addView(v, p); }
                LinearLayout b = Ui.box(this, LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER_HORIZONTAL); b.addView(art(q, big())); TextView t = Ui.text(this, verb(q.kind), 12, verbTint(q.kind), true); t.setGravity(Gravity.CENTER); t.setMaxLines(1); LinearLayout.LayoutParams p = Ui.lp(-2, -2, 0); p.topMargin = Ui.dp(this, 3); b.addView(t, p); b.setContentDescription(title(q)); r.addView(b, Ui.lp(Ui.dp(this, big() + 8), -2, 0)); }
            pics.addView(r, Ui.lp(-2, -2, 0));
        }
        if (alert) { TextView t = Ui.text(this, dead ? s.hp + " PV : une défaite peut t'éliminer" : "Plateau en retard : joue la force", 13, Ui.RED, true); LinearLayout.LayoutParams p = Ui.lp(-2, -2, 0); p.topMargin = Ui.dp(this, 6); p.leftMargin = Ui.dp(this, 4); pics.addView(t, p); } return alert;
    }
    private static boolean better(SimView.Odds o) { return o.betterWon - o.won >= 3 && !o.order.isEmpty(); }
    private void orderHead(LinearLayout to, String t, SimView.Odds o, int width) {
        LinearLayout h = Ui.box(this, LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL); TextView n = Ui.text(this, t, 16, Ui.TXT, true); n.setMaxLines(1); n.setEllipsize(android.text.TextUtils.TruncateAt.END); h.addView(n, Ui.lp(0, -2, 1));
        if (better(o)) h.addView(Ui.num(this, String.format(Locale.FRANCE, "%.0f → ", o.won), 20, Ui.DIM)); double w = better(o) ? o.betterWon : o.won; h.addView(Ui.num(this, String.format(Locale.FRANCE, "%.0f %%", w), 20, w >= 50 ? Ui.GREEN : w >= 35 ? Ui.TXT : Ui.RED)); to.addView(h, Ui.lp(width == 0 ? -1 : Ui.dp(this, width), -2, 0));
    }
    /** Mes serviteurs dans l'ordre conseille, numerotes de gauche a droite. */
    private void order(LinearLayout to, List<String> ids, int width) {
        LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); int i = 0; for (String id : ids) { FrameLayout f = new FrameLayout(this); f.addView(tile(Engine.base(id), 44, 0), new FrameLayout.LayoutParams(-1, Ui.dp(this, width > 0 && phone() ? 34 : 44))); TextView n = Ui.text(this, "" + ++i, 12, Ui.TXT, true); n.setPadding(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0); n.setBackground(Ui.round(this, 0xFF12151A, 6)); FrameLayout.LayoutParams q = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); q.leftMargin = q.bottomMargin = Ui.dp(this, 3); f.addView(n, q); LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = i < ids.size() ? Ui.dp(this, 4) : 0; r.addView(f, p); }
        for (; i < 7; i++) r.addView(new View(this), Ui.lp(0, 1, 1)); LinearLayout.LayoutParams p = Ui.lp(width == 0 ? -1 : Ui.dp(this, width), -2, 0); p.topMargin = Ui.dp(this, 8); to.addView(r, p);
    }
    private String boardKey = "";
    /** « Vends » au-dessus de mes serviteurs a vendre. */
    private void sellMarks(GameTracker.State s) {
        List<Dots.Mark> r = new ArrayList<Dots.Mark>(); StringBuilder key = new StringBuilder(calibrate).append(roles);
        if (seen() && placed("board") && (scene.length() == 0 || scene.equals("GAMEPLAY")) && s.inGame && !s.discover && !s.choosing && roles && fresh(s) && move.best != null) { Set<Integer> used = new HashSet<Integer>(); for (Engine.Step q : move.best.steps) if (q.kind.equals("sell")) { int at = -1; for (int i = 0; i < s.board.size(); i++) if (!used.contains(i) && Engine.base(s.board.get(i).cardId).equals(q.id) && (at < 0 || s.board.get(i).atk + s.board.get(i).health < s.board.get(at).atk + s.board.get(at).health)) at = i; if (at < 0) continue; used.add(at); Dots.Mark m = new Dots.Mark(); m.slot = at; m.count = s.board.size(); m.label = "Vends"; m.sell = true; m.tint = Ui.RED; r.add(m); key.append(at).append('/').append(m.count).append(';'); } }
        if (key.toString().equals(boardKey)) return; boardKey = key.toString(); boardDots.test = calibrate.equals("board"); boardDots.set(r);
    }

    /** Section repliee par defaut. Renvoie la carte a remplir si elle est ouverte, sinon null. */
    private LinearLayout fold(final String t, String brief) {
        boolean on = folds.contains(t); LinearLayout c = card(Ui.CARD); c.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, on ? 14 : 4)); LinearLayout h = Ui.box(this, LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL); h.setMinimumHeight(Ui.dp(this, 44)); h.addView(Ui.text(this, t, 15, Ui.TXT, true)); TextView b = Ui.text(this, on ? "Fermer" : brief, 13, Ui.DIM, false); b.setMaxLines(1); b.setEllipsize(android.text.TextUtils.TruncateAt.END); b.setGravity(Gravity.RIGHT); b.setPadding(Ui.dp(this, 10), 0, 0, 0); h.addView(b, Ui.lp(0, -2, 1));
        h.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (!folds.remove(t)) folds.add(t); request(); } }); c.addView(h, Ui.lp(-1, -2, 0)); return on ? c : null;
    }
    // ---- bande des adversaires : portrait et chance de victoire, toucher pour voir le plateau
    private boolean rail; private LinearLayout peek; private int peekId;
    private final TextView[] clans = new TextView[8]; private final int[] clanIds = new int[8]; private final boolean[] clanOn = new boolean[8];
    static final int[] CLANS = {0xFFB6A3E0, 0xFFE0A56B, 0xFFE07A9A, 0xFFF07B62, 0xFF6BC4F0, 0xFFD98BC0, 0xFFB9C4D2, 0xFF8FD18A, 0xFF62D6C0, 0xFF8AA2F5, 0xFFF0C95A};
    private static int clanTint(String f) { int i = Arrays.asList(Stats.FAMILIES).indexOf(f); return i < 0 ? Ui.TXT : CLANS[i]; }
    private static String brief(String f) { return Lang.en() ? Lang.tr(f) : f.equals("Mort-vivant") ? "M.-vivant" : f.equals("Élémentaire") ? "Élém." : f; }
    /** Famille de chaque adversaire deja affronte, posee sur son portrait a gauche du jeu. Toucher montre son dernier plateau vu, glisser deplace toutes les pastilles. */
    private void rail(GameTracker.State s) {
        boolean on = rail && live && focused && s.inGame && !s.over && s.battlegrounds && !s.duos && !s.choosing && s.turn > 0 && (scene.length() == 0 || scene.equals("GAMEPLAY")); if (!on || !seen()) { for (int i = 0; i < 8; i++) clan(i, null); closePeek(); return; }
        for (int i = 0; i < 8; i++) clan(i, i < s.players.size() ? s.players.get(i) : null); if (peek != null) peek(s, peekId);
    }
    /** Centre et taille de la pastille du i-eme portrait. Telephone : mesure sur Galaxy S23. Tablette et Mac : mesure sur Galaxy Tab S9 FE, accrochee au bord gauche du portrait pour ne cacher ni le visage, ni les PV, ni le rang. */
    private float[] spot(int i, boolean next) {
        DisplayMetrics m = screen(); boolean tiny = phone(); float w = Ui.dp(this, tiny ? 42 : 56), h = Ui.dp(this, tiny ? 15 : 18), x = tiny ? -0.741f + (next ? 0.037f : 0) : -0.6112f - 0.0027f * i + (next ? 0.03f : 0) - 0.036f, y = tiny ? 0.159f + 0.0987f * i : 0.198f + 0.086f * i;
        return new float[]{m.widthPixels / 2f + (x + prefs.getFloat(tiny ? "clanx" : "clanx2", 0)) * m.heightPixels - (tiny ? 0 : w / 2), (y + prefs.getFloat(tiny ? "clany" : "clany2", 0)) * m.heightPixels, w, h};
    }
    /** Pastille de famille du i-eme portrait du classement. */
    private void clan(final int i, GameTracker.Player p) {
        String f = p == null || p.me || p.dead ? "" : Counters.family(p.board); if (f.length() > 0) { float[] z = spot(i, p.next); if (Dots.under(z[0], z[1], z[2] / 2, z[3] / 2)) f = ""; } if (f.length() == 0) { if (clanOn[i]) try { wm.removeView(clans[i]); } catch (Throwable ignored) { } clanOn[i] = false; return; }
        if (clans[i] == null) { TextView t = clans[i] = Ui.text(this, "", 9, Ui.TXT, true); t.setGravity(Gravity.CENTER); t.setMaxLines(1); t.setPadding(0, 0, 0, 0); t.setOnTouchListener(new View.OnTouchListener() { float dx, dy, sx, sy; boolean moved; public boolean onTouch(View v, MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { dx = e.getRawX(); dy = e.getRawY(); sx = prefs.getFloat(phone() ? "clanx" : "clanx2", 0); sy = prefs.getFloat(phone() ? "clany" : "clany2", 0); moved = false; }
            else if (e.getAction() == MotionEvent.ACTION_MOVE) { float mx = e.getRawX() - dx, my = e.getRawY() - dy; if (!moved && Math.hypot(mx, my) < Ui.dp(OverlayService.this, 8)) return true; moved = true; float h = screen().heightPixels; prefs.edit().putFloat(phone() ? "clanx" : "clanx2", Math.max(-0.12f, Math.min(1.2f, sx + mx / h))).putFloat(phone() ? "clany" : "clany2", Math.max(-0.12f, Math.min(0.15f, sy + my / h))).apply(); rail(tracker.state()); }
            else if (e.getAction() == MotionEvent.ACTION_UP && !moved) { int id = clanIds[i]; if (peek != null && peekId == id) closePeek(); else { closePeek(); peek(tracker.state(), id); } } return true; } }); }
        TextView t = clans[i]; clanIds[i] = p.playerId; boolean tiny = phone(); t.setTextSize(tiny ? 9 : 11); t.setText(brief(f)); t.setTextColor(clanTint(f)); t.setBackground(Ui.round(this, 0xE012151A, 7)); t.setContentDescription(p.name + " : " + Lang.tr(f)); float[] z = spot(i, p.next);
        WindowManager.LayoutParams q = new WindowManager.LayoutParams(Math.round(z[2]), Math.round(z[3]), 2038, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT); q.gravity = Gravity.TOP | Gravity.LEFT; q.x = Math.round(z[0] - z[2] / 2); q.y = Math.round(z[1] - z[3] / 2);
        try { if (clanOn[i]) wm.updateViewLayout(t, q); else { wm.addView(t, q); clanOn[i] = true; } } catch (Throwable e) { Hs.lastError = "familles : " + e; }
    }
    private void closePeek() { if (peek != null) try { wm.removeView(peek); } catch (Throwable ignored) { } peek = null; }
    private void peek(GameTracker.State s, int id) {
        GameTracker.Player p = null; for (GameTracker.Player x : s.players) if (x.playerId == id) p = x; if (p == null) { closePeek(); return; } boolean add = peek == null; peekId = id;
        if (add) { peek = Ui.box(this, LinearLayout.VERTICAL); int g = Ui.dp(this, 12); peek.setPadding(g, g, g, g); peek.setBackground(Ui.round(this, Ui.BG, 14)); peek.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closePeek(); } }); }
        peek.removeAllViews(); String f = Counters.family(p.board); peek.addView(Ui.text(this, p.name, 16, p.next ? Ui.GOLD : Ui.TXT, true)); if (f.length() > 0) peek.addView(Ui.text(this, f, 14, clanTint(f), true)); String up = p.ups.containsKey(p.tier) ? " (tour " + p.ups.get(p.tier) + ")" : ""; peek.addView(Ui.text(this, p.dead ? "Éliminé" : p.hp + " PV · Taverne ★" + p.tier + up, 13, Ui.DIM, false));
        if (p.board == null) peek.addView(Ui.text(this, "Jamais affronté : son plateau est inconnu.", 13, Ui.TXT, false), Ui.row(this, 8)); else { peek.addView(Ui.text(this, "Plateau vu au tour " + p.board.turn + (s.turn - p.board.turn >= 2 ? ", il a sûrement changé" : ""), 12, Ui.DIM, false), Ui.row(this, 6)); board(peek, p.board); }
        if (add) { DisplayMetrics m = screen(); int wide = Ui.dp(this, 400), x, y; x = Math.round(m.widthPixels / 2f - (phone() ? 0.63f : 0.56f) * m.heightPixels); y = Math.round(0.19f * m.heightPixels);
            WindowManager.LayoutParams w = new WindowManager.LayoutParams(wide, -2, 2038, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT); w.gravity = Gravity.TOP | Gravity.LEFT; w.x = x; w.y = y; try { wm.addView(peek, w); } catch (Throwable t) { peek = null; Hs.lastError = "adversaire : " + t; } }
    }
    // ---- cartes de la partie
    private int cardTier = 0; private String cardFam = "", cardTag = "";
    private void cardsTab(GameTracker.State s) {
        final SimView.Data d = s.inGame ? families(s) : new SimView.Data(); int now = s.inGame && s.tier > 0 ? s.tier : 1; final int tier = cardTier == 0 ? now : cardTier; back(); LinearLayout c = card(Ui.CARD);
        chips(c, "Niveau", Arrays.asList("★1", "★2", "★3", "★4", "★5", "★6"), "★" + tier, 6, new Pick() { public void on(String v) { cardTier = Integer.parseInt(v.substring(1)); openCard = ""; } });
        List<String> f = new ArrayList<String>(); f.add("Toutes"); f.addAll(d.complete ? d.tribes : Arrays.asList(Stats.FAMILIES)); f.add("Neutre"); f.add("Sorts"); chips(c, "Famille", f, cardFam.length() == 0 ? "Toutes" : cardFam, 4, new Pick() { public void on(String v) { cardFam = v.equals("Toutes") ? "" : v; openCard = ""; } });
        List<String> t = new ArrayList<String>(); t.add("Tous"); for (String[] x : Engine.TAGS) t.add(x[0]); chips(c, "Rôle", t, cardTag.length() == 0 ? "Tous" : cardTag, 4, new Pick() { public void on(String v) { cardTag = v.equals("Tous") ? "" : v; openCard = ""; } });
        List<String> l = new ArrayList<String>(); for (Engine.Card k : new ArrayList<Engine.Card>(Engine.cards.values())) { if (k.tier != tier || cardTag.length() > 0 && !k.tags.contains(cardTag)) continue; boolean all = k.fam.contains("Tous types"), in = k.fam.isEmpty() || all || !d.complete; for (String x : k.fam) if (d.tribes.contains(x)) in = true; if (!in) continue; if (cardFam.equals("Sorts") ? !k.spell : cardFam.equals("Neutre") ? k.spell || !k.fam.isEmpty() : cardFam.length() > 0 && !k.fam.contains(cardFam) && !all) continue; l.add(k.id); }
        if (l.isEmpty()) note("Aucune carte avec ces filtres.", Ui.GOLD); else { LinearLayout g = card(Ui.CARD); grid(g, l.size() + " cartes" + (d.complete ? " dans cette partie" : ""), l); }
    }
    private String rating = "";
    /** Session du jour et saisie de la cote apres la partie. */
    private void today() {
        final Session d = History.today(this); if (d == null) return; LinearLayout c = card(Ui.CARD); c.addView(Ui.text(this, "Aujourd'hui : " + d.line(), 14, Ui.GOLD, true)); final int n = d.games.size(); final org.json.JSONObject o = d.games.get(n - 1); final String sd = o.optString("seed"); int r = o.optInt("mmr"); String ch = Session.change(d.prior(n - 1), r);
        if (rating.equals(sd)) { c.addView(Rating.pad(this, sd, d.prior(n - 1), r, 6, new Rating.Done() { public void set(int v) { History.rate(OverlayService.this, sd, "mmr", v); rating = ""; request(); } }), Ui.row(this, 8)); return; }
        if (r > 0) { LinearLayout z = Ui.box(this, LinearLayout.HORIZONTAL); z.setGravity(Gravity.CENTER_VERTICAL); z.addView(Ui.num(this, "" + r, 22, Ui.TXT)); String all = d.change(), t = ch.length() > 0 ? ch + (all.length() > 0 && n > 1 ? " · " + all + " aujourd'hui" : "") : all.length() > 0 ? all + " aujourd'hui" : ""; TextView v = Ui.text(this, t, 13, Rating.tint(ch.length() > 0 ? ch : all), true); v.setPadding(Ui.dp(this, 10), 0, 0, 0); z.addView(v, Ui.lp(0, -2, 1)); c.addView(z, Ui.row(this, 6)); }
        c.addView(Ui.button(this, r > 0 ? "Modifier ma cote" : "Noter ma cote", new View.OnClickListener() { public void onClick(View v) { Rating.close(); rating = sd; request(); } }, false), Ui.row(this, 8));
    }
    private void open(Class<?> c, String seed) { Intent i = new Intent(this, c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); if (seed != null) i.putExtra("seed", seed); try { startActivity(i); small = true; size(); } catch (Throwable t) { Hs.lastError = "écran : " + t; } }
    private static String names(GameTracker.Board b) { StringBuilder x = new StringBuilder(); for (GameTracker.Minion m : b.minions) x.append(m.name); return x.toString(); }
    private void note(String t, int color) { TextView v = Ui.text(this, t, 13, color, false); v.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8)); body.addView(v); }
private LinearLayout card(int color) {
        LinearLayout l = Ui.box(this, LinearLayout.VERTICAL); l.setBackground(Ui.round(this, color, 16)); int p = Ui.dp(this, 14); l.setPadding(p, p, p, p);
        body.addView(l, Ui.row(this, 10)); return l;
    }
private ImageView pic(String card, int size) { ImageView v = new ImageView(this); v.setScaleType(ImageView.ScaleType.CENTER_CROP); v.setBackground(Ui.round(this, 0xFF262C36, 11)); v.setClipToOutline(true); v.setLayoutParams(Ui.lp(Ui.dp(this, size), Ui.dp(this, size), 0)); Ui.art(v, card); return v; }
    private ImageView face(String card, int size) { ImageView v = pic(card, size); v.setBackground(Ui.round(this, 0xFF262C36, size / 2f)); return v; }

    private void game(GameTracker.State s) {
        if (!s.inGame) { note("En attente d'une partie de Champs de bataille.", Ui.DIM); return; }
        if (!s.battlegrounds) { note("Ce mode de jeu n'est pas suivi.", Ui.DIM); return; }
        if (s.duos) note("Duos : suivi partiel, prévu pour le mode solo.", Ui.GOLD);
        if (s.choosing) { choices(s); familyPicker(s); return; }
        final SimView.Data d = families(s); GameTracker.Player next = null; for (GameTracker.Player p : s.players) if (p.next && !p.me && !p.dead && !s.over) next = p;
        if (next != null) {
            LinearLayout c = card(Ui.CARD), r = Ui.box(this, LinearLayout.HORIZONTAL), b = Ui.box(this, LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(face(next.cardId, 50)); b.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
            TextView n = Ui.text(this, "Prochain : " + next.name, 16, Ui.TXT, true); n.setMaxLines(1); n.setEllipsize(android.text.TextUtils.TruncateAt.END); b.addView(n); kin(b, next); b.addView(Ui.text(this, about(next), 13, Ui.DIM, false)); r.addView(b, Ui.lp(0, -2, 1));
            c.addView(r);
            if (next.board == null) c.addView(Ui.text(this, "Jamais affronté : son plateau est inconnu.", 13, Ui.DIM, false), Ui.row(this, 8)); else { board(c, next.board); c.addView(Ui.text(this, "Plateau vu au tour " + next.board.turn + (s.turn - next.board.turn >= 2 ? ", il a pu changer." : "."), 13, Ui.DIM, false), Ui.row(this, 6)); }
        }
        for (final GameTracker.Player p : s.players) {
            if (p == next) continue; final boolean show = open == p.playerId && p.board != null && !p.me; int ink = p.dead ? 0xFF9AA1AC : Ui.TXT; LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL), b = Ui.box(this, LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(Ui.dp(this, 58));
            TextView k = Ui.num(this, "" + p.place, 17, Ui.DIM); k.setMinWidth(Ui.dp(this, 24)); r.addView(k); ImageView f = face(p.cardId, 42); if (p.dead) f.setAlpha(0.4f); r.addView(f); b.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0); TextView n = Ui.text(this, p.name, 15, p.me ? Ui.GOLD : ink, true); n.setMaxLines(1); n.setEllipsize(android.text.TextUtils.TruncateAt.END); b.addView(n); if (!p.me && !p.dead) kin(b, p); b.addView(Ui.text(this, p.me ? "Toi, ★" + p.tier + ", " + Math.max(0, p.hp) + " PV" : p.dead ? "Éliminé" : about(p) + (p.board == null ? ", jamais affronté" : ""), 13, Ui.DIM, false)); r.addView(b, Ui.lp(0, -2, 1));
            body.addView(r, Ui.row(this, 2));
            if (!p.me && p.board != null) r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { open = show ? -1 : p.playerId; request(); } });
            if (show) { LinearLayout c = card(Ui.CARD); c.addView(Ui.text(this, "Plateau vu au tour " + p.board.turn, 13, Ui.DIM, false)); board(c, p.board); }
        }
        if (!s.over && s.tier < 6) { LinearLayout c = fold("Monter la taverne", "rythme et conseil"); if (c != null) upCard(s); }
        if (!s.over && !s.combats.isEmpty()) { LinearLayout c = fold("Combats passés", s.combats.size() + ""); if (c != null) combats(s); }
    }
    private static String about(GameTracker.Player p) { return "★" + p.tier + ", " + Math.max(0, p.hp) + " PV"; }
    /** Famille jouee, d'apres le dernier plateau vu. */
    private void kin(LinearLayout to, GameTracker.Player p) { String f = Counters.family(p.board); if (f.length() > 0) to.addView(Ui.text(this, f, 13, clanTint(f), true)); }
    /** Interrupteur : ligne entiere touchable. */
    private void toggle(LinearLayout to, String t, boolean on, View.OnClickListener l) { LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL); r.setMinimumHeight(Ui.dp(this, 48)); r.addView(Ui.text(this, t, 14, Ui.TXT, true), Ui.lp(0, -2, 1)); TextView v = Ui.text(this, on ? "Oui" : "Non", 13, on ? 0xFF12151A : Ui.DIM, true); v.setGravity(Gravity.CENTER); v.setMinWidth(Ui.dp(this, 52)); v.setMinHeight(Ui.dp(this, 30)); v.setBackground(Ui.round(this, on ? Ui.GREEN : Ui.HI, 15)); r.addView(v); r.setOnClickListener(l); to.addView(r, Ui.lp(-1, -2, 0)); }
    private void board(LinearLayout to, GameTracker.Board b) {
        if (b.minions.isEmpty()) { to.addView(Ui.text(this, "Plateau vide", 12, Ui.DIM, false), Ui.row(this, 6)); return; }
        LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL);
        for (GameTracker.Minion m : b.minions) {
            LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER_HORIZONTAL); c.setPadding(0, 0, Ui.dp(this, 3), 0);
            c.addView(thumb(m.cardId, 0, 44, m.golden), Ui.lp(-1, -2, 0)); c.setContentDescription(m.name + " " + m.atk + "/" + m.health);
            TextView st = Ui.num(this, m.atk + "/" + m.health, m.atk + m.health >= 1000 ? 11 : 13, Ui.TXT); st.setMaxLines(1); st.setGravity(Gravity.CENTER); c.addView(st);
                        if (m.keywords.length() > 0) { TextView w = Ui.text(this, m.keywords, 10, Ui.GOLD, false); w.setGravity(Gravity.CENTER); c.addView(w); }
            r.addView(c, Ui.lp(0, -2, 1));
        }
        for (int i = b.minions.size(); i < 7; i++) r.addView(new View(this), Ui.lp(0, 1, 1));
        to.addView(r, Ui.row(this, 8));
    }
    private void choices(GameTracker.State s) {
        List<GameTracker.HeroChoice> l = new ArrayList<GameTracker.HeroChoice>(s.choices);
        Collections.sort(l, new Comparator<GameTracker.HeroChoice>() { public int compare(GameTracker.HeroChoice a, GameTracker.HeroChoice b) {
            if (a.locked != b.locked) return a.locked ? 1 : -1; Stats.Hero x = Stats.hero(a.cardId), y = Stats.hero(b.cardId); return Double.compare(x == null ? 9 : x.avg, y == null ? 9 : y.avg); } });
        for (GameTracker.HeroChoice h : l) {
            Stats.Hero t = Stats.hero(h.cardId); LinearLayout r = card(Ui.CARD); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(pic(h.cardId, 48)); LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.setPadding(Ui.dp(this, 10), 0, 0, 0);
            c.addView(Ui.text(this, h.name, 15, Ui.TXT, true)); if (h.locked) { r.setAlpha(0.5f); c.addView(Ui.text(this, "Réservé au passe payant", 12, Ui.GOLD, false)); }
            c.addView(Ui.text(this, t == null ? "Pas de statistiques" : String.format(Locale.FRANCE, "Top 4 : %.0f %% · 1er : %.0f %%%s", t.top4, t.first, t.pick < 0 ? "" : String.format(Locale.FRANCE, " · choisi : %.0f %%", t.pick)), 12, Ui.DIM, false));
            r.addView(c, Ui.lp(0, -2, 1));
            if (t != null) { String q = Stats.tier(t.avg); r.addView(Ui.text(this, String.format(Locale.FRANCE, "%s  %.2f", q, t.avg), 16, tint(q), true)); }
            List<Stats.Comp> best = Stats.forHero(h.cardId, families(s)); StringBuilder b = new StringBuilder(); for (Stats.Comp k : best.subList(0, Math.min(3, best.size()))) b.append(b.length() > 0 ? ", " : "").append(k.name);
            if (b.length() > 0) c.addView(Ui.text(this, "Compos : " + b, 12, Ui.DIM, false));
        }
        calibration(heroDots, "hero", "Régler la position des notes", "4 pastilles blanches sont affichées. Place-les au-dessus des 4 héros.");
        note("Placement moyen, plus bas = mieux. Stats Firestone.", Ui.DIM);
    }
    private String shopKey = ""; private boolean roles = true;
    private void marks(GameTracker.State s) {
        List<Dots.Mark> r = new ArrayList<Dots.Mark>(); StringBuilder key = new StringBuilder().append(calibrate).append(live).append(roles);
        if (seen() && placed("shop") && (scene.length() == 0 || scene.equals("GAMEPLAY")) && s.inGame && !s.discover && !s.choosing) for (int i = 0; i < s.shop.size(); i++) {
            String id = s.shop.get(i).cardId; if (id.endsWith("_G")) id = id.substring(0, id.length() - 2);
            Dots.Mark m = new Dots.Mark(); m.slot = i; m.count = s.shop.size();
            Integer own = s.mine.get(id); if (own != null && own >= 2) { m.label = "×3"; m.tint = Ui.GOLD; }
            else { List<String> g = Engine.tags(id); if (roles && !g.isEmpty()) { m.label = g.get(0); m.tag = true; m.tint = tagTint(m.label); } }
            if (fresh(s) && move.best != null) for (Engine.Step q : move.best.steps) if (q.id.equals(id) && (q.kind.equals("buy") || q.kind.equals("freeze"))) { m.label = q.kind.equals("buy") ? own != null && own >= 2 ? "Achète ×3" : "Achète" : "Gèle"; m.tint = Ui.GOLD; m.tag = m.best = true; }
            for (Stats.Comp k : Stats.comps) { int c = pins.indexOf(k.id); if (c < 0) continue; boolean core = k.core.contains(id); if (core || k.addon.contains(id)) { m.colors.add(Dots.COLORS[c]); m.core.add(core); } }
            if (!m.colors.isEmpty() || m.label.length() > 0) { r.add(m); key.append(i).append(m.label).append('/').append(m.count).append(m.colors).append(m.core); }
        }
        if (key.toString().equals(shopKey)) return;
        shopKey = key.toString(); dots.test = calibrate.equals("shop"); dots.set(r);
    }
    private String heroKey = "";
    /** Note de chaque heros propose, au-dessus de sa carte. */
    private void heroMarks(GameTracker.State s) {
        List<Dots.Mark> r = new ArrayList<Dots.Mark>(); StringBuilder key = new StringBuilder().append(calibrate).append(s.choosing).append(live).append(focused);
        if (seen() && placed("hero") && s.choosing && s.battlegrounds) for (int i = 0; i < s.choices.size(); i++) {
            if (s.choices.get(i).locked && GameTracker.open(s) != s.choices) continue; Stats.Hero h = Stats.hero(s.choices.get(i).cardId); if (h == null) continue;
            Dots.Mark m = new Dots.Mark(); m.slot = i; m.count = s.choices.size(); String q = Stats.tier(h.avg);
            m.label = String.format(Locale.FRANCE, "%s  %.2f", q, h.avg); m.tint = tint(q); r.add(m); key.append(i).append(m.label);
        }
        if (key.toString().equals(heroKey)) return;
        heroKey = key.toString(); heroDots.test = calibrate.equals("hero"); heroDots.set(r);
    }
    /** Les options se distinguent assez pour donner un ordre. */
    private static boolean ranked(List<Advisor.Tip> l) { return l.size() > 1 && l.get(0).score - l.get(l.size() - 1).score >= 0.15; }
    private String pickKey = "";
    /** Classement des options proposees, au-dessus de chacune ; la meilleure porte son nom. */
    private void pickMarks(GameTracker.State s) {
        List<Dots.Mark> r = new ArrayList<Dots.Mark>(); StringBuilder key = new StringBuilder(calibrate);
        if (seen() && (placed("pick") || phone() && s.options.size() == 5) && s.discover && plan != null && s.options.size() > 1 && plan.options.size() == s.options.size() && (scene.length() == 0 || scene.equals("GAMEPLAY"))) {
            List<Advisor.Tip> l = plan.options; boolean clear = ranked(l);
            if (clear) for (int i = 0; i < s.options.size(); i++) {
                String id = s.options.get(i).cardId; if (id.endsWith("_G")) id = id.substring(0, id.length() - 2); int rank = -1; for (int j = 0; j < l.size(); j++) if (l.get(j).cardId.equals(id)) { rank = j; break; }
                if (rank < 0) continue;
                Dots.Mark m = new Dots.Mark(); m.slot = i; m.count = s.options.size(); String n = l.get(rank).name; int max = m.count <= 3 ? 18 : 12; if (n.length() > max) n = n.substring(0, max - 1).trim() + "…";
                m.label = rank > 0 ? (rank + 1) + "e" : m.count >= 5 ? "TOP" : "✓ " + n; m.tint = rank == 0 ? Ui.GREEN : Ui.DIM; r.add(m); key.append(i).append(m.label);
            }
        }
        if (key.toString().equals(pickKey)) return;
        pickKey = key.toString(); pickDots.test = calibrate.equals("pick"); pickDots.set(r);
    }
    private static int tint(String q) { return q.equals("S") ? Ui.GOLD : q.equals("A") ? Ui.GREEN : q.equals("D") ? Ui.RED : Ui.TXT; }

    // ---- simulateur
    private SimView.Odds fight(GameTracker.State s) { return sim.data.seed.equals(s.seed) ? sim.data.fights.get(s.turn) : null; }
    private static String shortOdds(SimView.Odds o) { return String.format(Locale.FRANCE, "V %.0f %%%s · É %.0f %% · D %.0f %%%s", o.won, o.won >= 1 ? String.format(Locale.FRANCE, " (+%.0f)", o.dealt) : "", o.tied, o.lost, o.lost >= 1 ? String.format(Locale.FRANCE, " (−%.0f)", o.taken) : ""); }
    private void damage(LinearLayout to, String when, String word, double avg, int lo, int hi, String more, int color) {
        android.text.SpannableString t = new android.text.SpannableString(Lang.tr(when + String.format(Locale.FRANCE, " : %.0f PV %s", avg, word) + (hi > lo ? " (le plus souvent " + lo + " à " + hi + ")" : "") + more + "."));
        t.setSpan(new android.text.style.ForegroundColorSpan(color), 0, Math.min(t.length(), Lang.tr(when).length()), 0); to.addView(Ui.text(this, t, 12, Ui.TXT, false), Ui.row(this, 3));
    }
    private void odds(LinearLayout to, SimView.Odds o, String source) {
        to.addView(Ui.bar(this, o.won, o.tied, o.lost), Ui.row(this, 10));
        if (o.won >= 1) damage(to, "Si tu gagnes", "infligés", o.dealt, o.dealtLo, o.dealtHi, "", Ui.GREEN);
        if (o.lost >= 1) { int hp = tracker.state().hp; double left = hp - o.taken; damage(to, "Si tu perds", "reçus", o.taken, o.takenLo, o.takenHi, hp <= 0 ? "" : left <= 0 ? ", tu serais éliminé" : String.format(Locale.FRANCE, ", il te resterait environ %.0f PV", left), Ui.RED); }
        if (o.die >= 1) to.addView(Ui.text(this, String.format(Locale.FRANCE, "Risque d'élimination : %.0f %%", o.die), 13, Ui.RED, true));
        String n = source + (o.approx ? (source.length() > 0 ? " " : "") + "Approximatif : une carte n'est pas gérée." : "");
        if (n.length() > 0) to.addView(Ui.text(this, n, 11, Ui.DIM, false));
    }

    // ---- bilan
    private volatile boolean asking; private volatile org.json.JSONObject lessons;
    private void reviews(final GameTracker.State s) {
        if (tab != 2 && !s.over || !s.inGame || s.inCombat || asking || !s.battlegrounds || s.duos || !live || sim.data.waiting > 0 || !sim.data.seed.equals(s.seed)) return;
        final String k = s.seed + s.turn + s.over + s.shop.size() + s.combats.size() + sim.data.fights.size() + Stats.version; if (k.equals(reviewKey)) return;
        asking = true;
        sim.report(new SimView.Text() { public void got(String json) {
            asking = false; if (json == null) return;
            review = Review.make(s, families(s), json); reviewKey = k; if (s.over) { History.attach(OverlayService.this, s.seed, review.text()); recorder.finish(s, sim.data); lessons = null; study(s.seed); } request();
        } });
    }
    /** Relit la partie finie avec le moteur, en arriere-plan, avant d'en tirer des conseils. */
    private void study(final String seed) { brain.execute(new Runnable() { public void run() { org.json.JSONObject g = History.game(OverlayService.this, seed); if (g == null) return; try { Replay r = new Replay(g); for (Replay.Frame f : r.frames) { if (instance == null) return; r.judge(f); } r.all(); History.game(OverlayService.this, seed, g); } catch (Throwable t) { Hs.lastError = "relecture : " + t; } lessons = g; request(); } }); }
    private void bilan(GameTracker.State s) {
        Review v = review; boolean mine = lessons != null && s.seed.equals(lessons.optString("seed"));
        if (s.over && mine) {
            LinearLayout h = card(Ui.CARD); h.addView(Ui.text(this, "En bref", 14, Ui.TXT, true)); h.addView(Ui.text(this, Coach.story(lessons), 13, Ui.TXT, false), Ui.row(this, 3)); List<Coach.Note> good = Coach.good(lessons), l = Coach.notes(lessons);
            if (!good.isEmpty()) { LinearLayout p = card(Ui.CARD); p.addView(Ui.text(this, "Ce qui a marché", 14, Ui.GREEN, true)); Home.notes(this, p, good, 2, Ui.DIM); }
            LinearLayout p = card(Ui.HI); p.addView(Ui.text(this, "À travailler", 14, Ui.GOLD, true)); if (l.isEmpty()) p.addView(Ui.text(this, "Rien de net à signaler sur cette partie.", 13, Ui.TXT, false), Ui.row(this, 3)); else Home.notes(this, p, l, 3, Ui.DIM);
        }
        if (v == null || !reviewKey.startsWith(s.seed) || !s.inGame) { if (!mine) note("Le bilan apparaîtra ici : chance en combat, chance en taverne et compos à ta portée.", Ui.DIM); return; }
        LinearLayout c = card(Ui.CARD); c.addView(Ui.text(this, "Chance en combat", 14, Ui.TXT, true)); c.addView(Ui.text(this, v.luck(), 13, v.z >= 0.6 ? Ui.GREEN : v.z <= -0.6 ? Ui.RED : Ui.TXT, false), Ui.row(this, 3));
        if (v.surprise.length() > 0) c.addView(Ui.text(this, v.surprise, 12, Ui.DIM, false), Ui.row(this, 3));
        if (!v.possible.isEmpty() && s.place != 1) { LinearLayout p = card(Ui.CARD); p.addView(Ui.text(this, "Compos à ta portée", 14, Ui.TXT, true)); p.addView(Ui.text(this, "Tu avais déjà une de leurs cartes clés.", 12, Ui.DIM, false)); for (Review.Comp x : v.possible.subList(0, Math.min(2, v.possible.size()))) reach(p, x, Review.detail(x) + "."); }
    }
    private void reach(LinearLayout to, Review.Comp x, String t) {
        to.addView(Ui.text(this, x.comp.name + String.format(Locale.FRANCE, "  %.2f", x.comp.avg), 13, Ui.TXT, true), Ui.row(this, 8)); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL);
        List<String> ids = new ArrayList<String>(x.seen); ids.addAll(x.never);
        for (int i = 0; i < 7; i++) { LinearLayout.LayoutParams q = Ui.lp(0, i < ids.size() ? -2 : 1, 1); q.rightMargin = Ui.dp(this, 3); View w = i < ids.size() ? thumb(ids.get(i), tierOf(ids.get(i)), 42, false) : new View(this); if (i >= x.seen.size()) w.setAlpha(0.35f); r.addView(w, q); }
        to.addView(r, Ui.row(this, 4)); to.addView(Ui.text(this, t, 12, Ui.DIM, false), Ui.row(this, 3));
    }
    private void pin(String id) {
        int i = pins.indexOf(id);
        if (i >= 0) pins.set(i, ""); else { i = pins.indexOf(""); if (i < 0) { Toast.makeText(this, Lang.tr("3 compos maximum : retire-en une d'abord"), Toast.LENGTH_SHORT).show(); return; } pins.set(i, id); }
        prefs.edit().putString("pins", pins.get(0) + "," + pins.get(1) + "," + pins.get(2)).apply(); request();
    }
    /** Bouton rond : couleur de la compo si elle est suivie, anneau gris sinon. */
    private View pinButton(final Stats.Comp k) {
        int c = pins.indexOf(k.id); FrameLayout f = new FrameLayout(this); View v = new View(this); android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL); if (c >= 0) d.setColor(Dots.COLORS[c]); else d.setStroke(Ui.dp(this, 2), Ui.DIM); v.setBackground(d);
        int z = Ui.dp(this, 20); f.addView(v, new FrameLayout.LayoutParams(z, z, Gravity.CENTER)); f.setContentDescription(Lang.tr(c >= 0 ? "Ne plus suivre " + k.name : "Suivre " + k.name));
        f.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { pin(k.id); } });
        f.setLayoutParams(Ui.lp(Ui.dp(this, 44), Ui.dp(this, 40), 0)); return f;
    }
    private void step(final Dots dots, LinearLayout to, String t, String desc, final float dx, final float dy, final float sc) {
        TextView b = Ui.button(this, t, new View.OnClickListener() { public void onClick(View v) { dots.move(dx, dy, sc); } }, false); b.setPadding(0, 0, 0, 0); b.setContentDescription(Lang.tr(desc));
        LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = Ui.dp(this, 4); to.addView(b, p);
    }
    private void heading(String t) { TextView v = Ui.text(this, t, 13, Ui.DIM, true); v.setPadding(Ui.dp(this, 4), Ui.dp(this, 14), 0, 0); body.addView(v); }
    /** La langue vient de changer. */
    void reword() { signature = upKey = shopKey = heroKey = pickKey = boardKey = ""; request(); }
    /** L'engrenage : tout ce qui se regle une fois, la version et la mise a jour. */
    private void settings(GameTracker.State s) {
        final Runnable again = new Runnable() { public void run() { request(); } };
        LinearLayout a = card(Ui.CARD); a.addView(Ui.text(this, Update.url.length() > 0 ? "Version " + Update.version + " disponible" : "BG Tracker " + Update.VERSION, 16, Ui.TXT, true));
        if (Update.url.length() > 0) { if (s.inGame && !s.over) a.addView(Ui.text(this, "Une partie est en cours : attends plutôt la fin, la mise à jour ferme le tracker.", 13, Ui.GOLD, false), Ui.row(this, 4)); Update.card(this, a, new Runnable() { public void run() { if (instance == null) return; request(); if (Update.ready() && !small) { small = true; size(); } } }); }
        else { if (Update.answer().length() > 0) a.addView(Ui.text(this, Update.answer(), 13, Ui.DIM, false), Ui.row(this, 4)); if (!Update.asking()) a.addView(Ui.button(this, "Vérifier les mises à jour", new View.OnClickListener() { public void onClick(View v) { Update.check(again, true); } }, false), Ui.row(this, 10)); }
        heading("Sur le jeu"); LinearLayout x = card(Ui.CARD); x.setPadding(Ui.dp(this, 14), Ui.dp(this, 2), Ui.dp(this, 14), Ui.dp(this, 2));
        toggle(x, "Étiquettes sur les cartes", roles, new View.OnClickListener() { public void onClick(View v) { roles = !roles; prefs.edit().putBoolean("roles", roles).apply(); request(); } });
        toggle(x, "Compteurs", counting, new View.OnClickListener() { public void onClick(View v) { counting = !counting; prefs.edit().putBoolean("counters", counting).apply(); request(); } });
        toggle(x, "Familles des adversaires", rail, new View.OnClickListener() { public void onClick(View v) { rail = !rail; prefs.edit().putBoolean("clans", rail).remove("clanx").remove("clanx2").remove("clany2").remove("clany").apply(); request(); } });
        heading("Position des pastilles");
        calibration(dots, "shop", "Taverne", "7 pastilles blanches sont affichées. Place-les au-dessus d'une taverne de 7 cartes. − et + changent l'écart.");
        calibration(boardDots, "board", "« Vends » sur ton plateau", "7 pastilles blanches sont affichées. Place-les au-dessus d'un plateau de 7 serviteurs. − et + changent l'écart.");
        calibration(pickDots, "pick", "Découvertes", "3 pastilles blanches sont affichées. Place-les au-dessus des 3 cartes d'une découverte.");
        calibration(heroDots, "hero", "Notes des héros", "4 pastilles blanches sont affichées. Place-les au-dessus des 4 héros.");
        LinearLayout l = fold("Que veulent dire les étiquettes ?", ""); if (l != null) for (String[] t : Engine.TAGS) l.addView(Ui.text(this, t[0] + " : " + t[1], 13, tagTint(t[0]), false), Ui.row(this, 4));
        body.addView(Ui.button(this, "Ouvrir l'accueil", new View.OnClickListener() { public void onClick(View v) { open(MainActivity.class, null); } }, false), Ui.row(this, 10));
    }
    private void calibration(final Dots d, final String what, String label, String help) {
        final boolean on = calibrate.equals(what); LinearLayout c = card(Ui.CARD);
        c.addView(Ui.button(this, on ? "Terminer le réglage" : label, new View.OnClickListener() { public void onClick(View v) { calibrate = on ? "" : what; if (on) prefs.edit().putBoolean("set_" + what, true).apply(); request(); } }, on));
        if (!on && !placed(what)) c.addView(Ui.text(this, "Étiquettes cachées ici tant que ce réglage n'est pas fait.", 12, Ui.GOLD, false), Ui.row(this, 6));
        if (!on) return;
        c.addView(Ui.text(this, help, 12, Ui.DIM, false), Ui.row(this, 6));
        LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL);
        step(d, r, "←", "À gauche", -0.005f, 0, 0); step(d, r, "→", "À droite", 0.005f, 0, 0); step(d, r, "↑", "Monter", 0, -0.005f, 0); step(d, r, "↓", "Descendre", 0, 0.005f, 0);
        { step(d, r, "−", "Resserrer", 0, 0, -0.01f); step(d, r, "+", "Écarter", 0, 0, 0.01f); }
        c.addView(r, Ui.row(this, 6));
        c.addView(Ui.button(this, "Position d'origine", new View.OnClickListener() { public void onClick(View v) { d.resetPosition(); } }, false), Ui.row(this, 6));
    }

    // ---- familles de la partie : cartes vues en taverne + choix du joueur
    private void spot(GameTracker.State s) {
        if (!s.seed.equals(famSeed)) {
            famSeed = s.seed; spotted.clear(); picked.clear();
            if (s.seed.length() > 0 && s.seed.equals(prefs.getString("famSeed", ""))) for (String f : prefs.getString("fam", "").split(",")) if (f.length() > 0) picked.add(f);
        }
        for (GameTracker.ShopCard c : s.shop) { Stats.Info x = Stats.info.get(c.cardId); if (x != null && x.tier > 0 && Arrays.asList(Stats.FAMILIES).contains(x.race)) spotted.add(x.race); }
    }
    private SimView.Data families(GameTracker.State s) {
        SimView.Data o = sim.data, d = new SimView.Data(); boolean same = o.seed.equals(s.seed);
        if (same) { d.seed = o.seed; d.foe = o.foe; d.preds = o.preds; d.fights = o.fights; d.waiting = o.waiting; if (o.spot != null && o.spot.turn == s.turn && !s.inCombat) { d.spot = o.spot; d.spotSeen = o.spotSeen; d.spotFoe = o.spotFoe; } }
        Set<String> f = new TreeSet<String>();
        if (picked.size() >= 5) f.addAll(picked); else { f.addAll(picked); f.addAll(spotted); if (same) f.addAll(o.tribes); }
        d.tribes.addAll(f); d.complete = f.size() >= 5; if (tracker.state().seed.equals(s.seed)) known = new HashSet<String>(f); return d;
    }
    private void familyPicker(GameTracker.State s) {
        SimView.Data d = families(s); LinearLayout c = card(Ui.CARD);
        c.addView(Ui.text(this, d.complete ? "Familles de la partie" : "Familles de la partie : " + d.tribes.size() + " sur 5", 14, Ui.TXT, true));
        c.addView(Ui.text(this, d.complete ? "Les compos des autres familles sont masquées." : "Touche les 5 familles annoncées par le jeu, sinon elles se remplissent toutes seules.", 12, Ui.DIM, false), Ui.row(this, 2));
        LinearLayout r = null; int n = 0;
        for (final String f : Stats.FAMILIES) {
            if (n++ % 4 == 0) { r = Ui.box(this, LinearLayout.HORIZONTAL); c.addView(r, Ui.row(this, 4)); }
            boolean on = d.tribes.contains(f); TextView t = Ui.text(this, f, 12, on ? 0xFF1D1503 : Ui.TXT, on); t.setGravity(Gravity.CENTER); t.setMaxLines(1); t.setMinHeight(Ui.dp(this, 40)); t.setBackground(Ui.round(this, on ? Ui.GOLD : Ui.HI, 8));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (!picked.remove(f)) { if (picked.size() >= 5) { Toast.makeText(OverlayService.this, Lang.tr("5 familles maximum"), Toast.LENGTH_SHORT).show(); return; } picked.add(f); }
                prefs.edit().putString("famSeed", famSeed).putString("fam", android.text.TextUtils.join(",", picked)).apply(); reviewKey = ""; request();
            } });
            LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = Ui.dp(this, 4); r.addView(t, p);
        }
        for (; n % 4 != 0; n++) { LinearLayout.LayoutParams p = Ui.lp(0, 1, 1); p.rightMargin = Ui.dp(this, 4); r.addView(new View(this), p); }
    }

    // ---- montee de taverne
    private String upKey = "";
    private Tavern.Advice upAdvice(GameTracker.State s) {
        if (!s.inGame || s.over || !s.battlegrounds || s.duos || s.choosing || s.inCombat || s.myHeroCard.length() == 0 || s.tierTurn == s.turn) return null;
        Tavern.Advice a = Tavern.advise(s.myHeroCard, s.turn, s.tier, s.hp, s.tierTurn); if (a == null) return null;
        SimView.Odds o = null; if (sim.data.seed.equals(s.seed)) for (GameTracker.Player p : s.players) if (p.next) o = sim.data.preds.get(p.playerId);
        Lobby.adjust(a, s, o); return a;
    }
    // ---- conseil : direction et cartes, avec les raisons
    private void think(GameTracker.State s) {
        if (!s.inGame || s.over || !s.battlegrounds || s.choosing || s.inCombat && s.options.isEmpty() || s.turn == 0 || s.myHeroCard.length() == 0) { if (plan != null && s.options.isEmpty()) plan.options.clear(); if (!s.inGame || s.over || s.choosing) { plan = null; planKey = wayId = ""; } return; }
        StringBuilder k = new StringBuilder(s.seed).append(s.turn).append(s.mine).append(s.golden).append(s.discover).append(pins).append(picked).append(spotted).append(Stats.version).append(sim.data.tribes);
        for (GameTracker.ShopCard c : s.shop) k.append(c.cardId).append(','); for (GameTracker.ShopCard c : s.options) k.append(c.cardId).append(';');
        if (k.toString().equals(planKey)) return;
        planKey = k.toString(); plan = Advisor.plan(s, families(s), pins, wayId); if (!plan.ways.isEmpty()) wayId = plan.ways.get(0).comp.id;
    }
    // ---- moteur de tour (calcul hors du thread d'affichage)
    private final java.util.concurrent.ExecutorService brain = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile Engine.Result move; private volatile String moveKey = ""; private String wantKey = "", openTag = "";
    private void compute(final GameTracker.State s) {
        if (!s.inGame || s.over || !s.battlegrounds || s.duos || s.choosing || s.inCombat || s.turn == 0 || s.myHeroCard.length() == 0 || !live || plan == null) { if (!s.discover) { move = null; wantKey = moveKey = ""; } return; }
        if (s.discover || s.shop.isEmpty() && s.gold + hand(s) == 0) return; final SimView.Data f = families(s); SimView.Buys b = sim.data.seed.equals(s.seed) ? sim.data.buys : null; f.buys = b != null && b.turn == s.turn ? b : null;
        StringBuilder k = new StringBuilder(s.seed).append(s.turn).append('/').append(s.gold).append('/').append(s.tier).append(s.upCost).append(s.rollCost).append(s.powerCost).append(s.handMinions).append(hand(s)).append(s.hp).append(f.tribes).append(pins).append(Stats.version); for (GameTracker.ShopCard c : s.shop) k.append(c.cardId).append(c.cost); for (GameTracker.Minion m : s.board) k.append(m.cardId).append(m.atk).append(m.health);
        if (f.buys != null) k.append(f.buys.foe).append(f.buys.cards.keySet()).append(Math.round(f.buys.base.won)); if (f.spot != null && s.turn >= 9) k.append("s").append(Math.round(f.spot.won / 5)); final String key = k.toString(); if (key.equals(wantKey)) return; wantKey = key; final Advisor.Plan p = plan; final Tavern.Advice a = upAdvice(s);
        brain.execute(new Runnable() { public void run() { if (!key.equals(wantKey)) return; try { move = Engine.solve(s, f, p, a); } catch (Throwable t) { move = null; Hs.lastError = "moteur : " + t; } moveKey = key; request(); } });
    }
    static int tagTint(String t) { return t.equals("Éco") || t.equals("Jeton") ? Ui.GOLD : t.equals("Repop") ? 0xFFC98CFF : t.equals("Scaling") || t.equals("Moteur") ? Ui.GREEN : t.equals("Pioche") ? 0xFF7DBBFF : t.equals("Scam") || t.equals("Cleave") ? Ui.RED : 0xFFC9D1DF; }
    /** Etiquettes d'une carte ; toucher une etiquette affiche ce qu'elle veut dire. */
    private void tags(LinearLayout to, final String id) {
        List<String> l = Engine.tags(id); if (l.isEmpty()) return; LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL);
        for (final String t : l) { TextView v = Ui.text(this, t, 10, tagTint(t), true); v.setPadding(Ui.dp(this, 5), Ui.dp(this, 1), Ui.dp(this, 5), Ui.dp(this, 1)); v.setBackground(Ui.round(this, 0x5912151A, 8)); LinearLayout.LayoutParams p = Ui.lp(-2, -2, 0); p.rightMargin = Ui.dp(this, 4); r.addView(v, p);
            v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { openTag = openTag.equals(id + t) ? "" : id + t; request(); } }); }
        to.addView(r, Ui.row(this, 3)); for (String t : l) if (openTag.equals(id + t)) to.addView(Ui.text(this, t + " : " + Engine.meaning(t) + ".", 12, Ui.DIM, false), Ui.row(this, 2));
    }
    private static String gold(int n) { return n + " or"; }
    private String title(Engine.Step q) { return q.kind.equals("coin") ? "Joue " + q.text : q.kind.equals("sell") ? "Vends " + q.text : q.kind.equals("buy") ? "Achète " + q.text + " (" + gold(q.cost) + ")" : q.kind.equals("up") ? "Monte en taverne ★" + q.text + " (" + gold(q.cost) + ")" : q.kind.equals("power") ? "Utilise " + (q.text.length() > 0 ? q.text : "ton pouvoir") + (q.cost > 0 ? " (" + gold(q.cost) + ")" : "") : q.kind.equals("freeze") ? "Gèle la taverne pour " + q.text : "Actualise avec tes " + gold(q.cost) + " restants"; }
    private static String brief(Engine.Line l) { List<String> r = new ArrayList<String>(); for (Engine.Step q : l.steps) r.add(q.kind.equals("coin") ? "jouer " + q.text : q.kind.equals("up") ? "monter en ★" + q.text : q.kind.equals("buy") ? "acheter " + q.text : q.kind.equals("sell") ? "vendre " + q.text : q.kind.equals("power") ? "pouvoir" : q.kind.equals("freeze") ? "geler" : "actualiser"); return Engine.join(r, ", "); }
    private boolean fresh(GameTracker.State s) { return move != null && move.turn == s.turn && moveKey.equals(wantKey) && !s.inCombat; }
    /** Meilleur ordre avant le combat, contre le dernier plateau connu du prochain adversaire. */
private void spot(GameTracker.State s, SimView.Data d) {
        SimView.Odds o = d.spot; if (o == null) return; String foe = "ton adversaire"; for (GameTracker.Player p : s.players) if (p.playerId == d.spotFoe) foe = p.name; LinearLayout c = card(Ui.CARD); orderHead(c, "Prochain : " + foe, o, 0); if (better(o)) order(c, o.order, 0);
        c.addView(Ui.text(this, (better(o) ? "Dans cet ordre, contre" : o.won > 97 ? "Rien à changer, contre" : o.order.isEmpty() ? "Je cherche un meilleur ordre, contre" : o.won < 10 ? "Aucun ordre n'aide vraiment, contre" : "Ton ordre est déjà bon, contre") + " son plateau du tour " + d.spotSeen + (s.turn - d.spotSeen >= 1 ? ", vieilli jusqu'à ce tour. C'est une estimation." : "."), 13, Ui.DIM, false), Ui.row(this, 8));
    }
private void engine(GameTracker.State s) {
        Engine.Result e = move; if (e == null || e.best == null || e.turn != s.turn) { note("Calcul du meilleur coup…", Ui.DIM); return; }
        goal(e.aim); if (e.danger.length() > 0) body.addView(Ui.text(this, e.danger, 14, Ui.RED, true), Ui.row(this, 4)); if (e.best.steps.isEmpty()) body.addView(Ui.text(this, "Plus rien d'utile à acheter. Place tes serviteurs.", 17, Ui.TXT, true), Ui.row(this, 8));
        for (Engine.Step q : e.best.steps) {
            final String k = q.kind + q.id; boolean on = k.equals(openTip); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL), b = Ui.box(this, LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(art(q, phone() ? 40 : 56)); b.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
            String v = q.kind.equals("up") ? "Monte" : verb(q.kind), n = q.kind.equals("up") ? "en ★" + q.text : q.kind.equals("roll") ? "avec " + q.cost + " or" : q.kind.equals("power") ? ": " + (q.text.length() > 0 ? q.text : "ton héros") : q.text; android.text.SpannableString t = new android.text.SpannableString((v = Lang.tr(v)) + " " + Lang.tr(n)); t.setSpan(new android.text.style.ForegroundColorSpan(verbTint(q.kind)), 0, v.length(), 0); b.addView(Ui.text(this, t, phone() ? 14 : 16, Ui.TXT, true));
            String w = q.why; if (q.kind.equals("roll")) { int m = s.rollCost == 0 ? 0 : Math.max(0, (q.cost - 3) / s.rollCost); w = q.cost < 3 ? "Gèle si une bonne carte sort." : "Garde 3 or pour acheter" + (m > 0 ? " : " + m + " fois au maximum." : "."); }
            if (w.length() > 0) { TextView y = Ui.text(this, on ? w : first(w), phone() ? 12 : 13, Ui.DIM, false); if (!on) { y.setMaxLines(2); y.setEllipsize(android.text.TextUtils.TruncateAt.END); } b.addView(y, Ui.row(this, 1)); } Stats.Info x = Stats.info.get(q.id); if (on && x != null) { tags(b, q.id); if (x.text.length() > 0) b.addView(Ui.text(this, x.text, 13, Ui.TXT, false), Ui.row(this, 4)); }
            r.addView(b, Ui.lp(0, -2, 1)); if (q.cost > 0 && !q.kind.equals("roll")) r.addView(Ui.num(this, q.cost + " or", phone() ? 14 : 16, Ui.DIM)); r.setOnClickListener(new View.OnClickListener() { public void onClick(View z) { openTip = k.equals(openTip) ? "" : k; request(); } }); body.addView(r, Ui.row(this, phone() ? 7 : 10));
        }
        if (e.scale != null && !e.scale.big.isEmpty()) body.addView(Ui.text(this, "Ne vends pas " + names(e.scale.big) + " : c'est le gros de ta force.", 14, Ui.GREEN, true), Ui.row(this, 12));
        spot(s, families(s)); List<Engine.Hunt> find = new ArrayList<Engine.Hunt>(); if (e.scale != null) for (Engine.Hunt h : e.scale.cards) if (h.chance > 0) find.add(h); if (find.isEmpty()) find.addAll(e.hunts);
        if (!find.isEmpty() && s.gold > 0) {
            body.addView(Ui.text(this, "À chercher en actualisant", 14, Ui.DIM, true), Ui.row(this, 16)); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); Engine.Hunt seen = null;
            for (int i = 0; i < 4; i++) { if (i >= find.size()) { r.addView(new View(this), Ui.lp(0, 1, 1)); continue; } final Engine.Hunt h = find.get(i); final String k = "hunt" + h.id; if (k.equals(openTip)) seen = h; LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.addView(thumb(h.id, tierOf(h.id), 60, false), Ui.lp(-1, -2, 0)); String nm = Stats.name(h.id); TextView n = Ui.text(this, nm == null ? h.id : nm, 12, Ui.TXT, false); n.setMaxLines(2); n.setEllipsize(android.text.TextUtils.TruncateAt.END); c.addView(n, Ui.row(this, 3)); c.addView(Ui.num(this, String.format(Locale.FRANCE, "%.0f %%", h.all), 16, Ui.GOLD));
                c.setOnClickListener(new View.OnClickListener() { public void onClick(View z) { openTip = k.equals(openTip) ? "" : k; request(); } }); LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = i < 3 ? Ui.dp(this, 8) : 0; r.addView(c, p); }
            body.addView(r, Ui.row(this, 8)); if (seen != null) { LinearLayout c = card(Ui.CARD); Stats.Info x = Stats.info.get(seen.id); c.addView(Ui.text(this, Stats.name(seen.id), 15, Ui.TXT, true)); tags(c, seen.id); if (x != null && x.text.length() > 0) c.addView(Ui.text(this, x.text, 13, Ui.TXT, false), Ui.row(this, 4)); String y = seen.link.length() > 0 ? seen.link : seen.why; c.addView(Ui.text(this, (y.length() > 0 ? y + ". " : "") + (seen.gain >= 1 ? String.format(Locale.FRANCE, "Environ +%.0f de stats par tour. ", seen.gain) : "") + "Encore " + seen.left + " en réserve.", 13, Ui.DIM, false), Ui.row(this, 4)); }
        }
        cap(s, e.scale); LinearLayout h = fold("Rappels", e.curve); if (h == null) return; if (e.curve.length() > 0) h.addView(Ui.text(this, "Rythme prévu : " + e.curve + ".", 13, Ui.TXT, false), Ui.row(this, 3));
        if (e.other != null && !e.other.steps.isEmpty()) { double g = e.best.value - e.other.value; h.addView(Ui.text(this, (g < 0.5 ? "Presque aussi bien : " : g < 1.5 ? "Un peu moins bien : " : "Nettement moins bien : ") + brief(e.other) + ".", 13, Ui.TXT, false), Ui.row(this, 6)); }
        for (String n : e.notes) h.addView(Ui.text(this, n, 13, Ui.TXT, false), Ui.row(this, 8)); if (!e.eco.isEmpty()) { List<String> l = new ArrayList<String>(); for (Engine.Card c : e.eco) l.add(c.id); grid(h, "Cartes qui rendent de l'or", l); }
    }
    // ---- objectif de croissance
    private static String big(double v) { return v >= 10000 ? String.format(Locale.FRANCE, "%.0fk", v / 1000) : v >= 1000 ? String.format(Locale.FRANCE, "%.1fk", v / 1000) : String.format(Locale.FRANCE, "%.0f", v); }
    private static int pace(Engine.Aim a) { return a.now >= 0.8 * a.pace ? Ui.GREEN : a.now >= 0.35 * a.pace ? Ui.GOLD : Ui.RED; }
    private static String face(Engine.Aim a) { return a.phase == 2 ? a.main : a.id; }
    /** Toujours en haut : le moteur a trouver ou a nourrir, et ma croissance comparee a celle des autres. */
    private void goal(final Engine.Aim a) {
        if (a == null || a.title.length() == 0) return; boolean on = openTip.equals("aim"); LinearLayout c = card(Ui.HI), r = Ui.box(this, LinearLayout.HORIZONTAL), b = Ui.box(this, LinearLayout.VERTICAL); r.setGravity(Gravity.CENTER_VERTICAL); if (face(a).length() > 0) r.addView(dot(face(a), phone() ? 36 : 44, Ui.GOLD)); b.setPadding(Ui.dp(this, face(a).length() > 0 ? 12 : 0), 0, 0, 0); b.addView(Ui.text(this, "Objectif", 12, Ui.GOLD, true)); b.addView(Ui.text(this, a.title, phone() ? 14 : 16, Ui.TXT, true));
        if (a.phase < 3) { double k = Math.max(0.02, Math.min(1, a.now / a.pace)); LinearLayout z = Ui.box(this, LinearLayout.HORIZONTAL); z.setBackground(Ui.round(this, 0xFF12151A, 3)); View f = new View(this); f.setBackground(Ui.round(this, pace(a), 3)); z.addView(f, Ui.lp(0, Ui.dp(this, 6), (float) k)); z.addView(new View(this), Ui.lp(0, Ui.dp(this, 6), (float) (1.0001 - k))); b.addView(z, Ui.row(this, 6)); b.addView(Ui.text(this, "Toi +" + big(a.now) + " par tour, les autres environ +" + big(a.pace) + ".", 12, pace(a), false), Ui.row(this, 3)); }
        r.addView(b, Ui.lp(0, -2, 1)); c.addView(r); if (a.how.length() > 0) c.addView(Ui.text(this, a.how, 13, Ui.TXT, false), Ui.row(this, 6));
        if (on) { if (a.more.length() > 0) c.addView(Ui.text(this, a.more, 13, Ui.TXT, false), Ui.row(this, 4)); if (a.phase < 3) c.addView(Ui.text(this, "Repère : environ " + big(a.later) + " de stats sur le plateau au tour " + a.until + ".", 12, Ui.DIM, false), Ui.row(this, 4)); if (a.find.size() > 0 && a.phase < 3) { LinearLayout l = Ui.box(this, LinearLayout.HORIZONTAL); for (int i = 0; i < 4; i++) { LinearLayout t = Ui.box(this, LinearLayout.VERTICAL); if (i < a.find.size()) { Engine.Hunt h = a.find.get(i); t.addView(thumb(h.id, tierOf(h.id), 48, false)); String n = Stats.name(h.id); TextView u = Ui.text(this, n == null ? h.id : n, 11, Ui.TXT, false); u.setMaxLines(2); t.addView(u, Ui.row(this, 2)); t.addView(Ui.text(this, h.chance > 0 ? String.format(Locale.FRANCE, "%.0f %%", h.all) : "dès ★" + tierOf(h.id), 12, Ui.GOLD, true)); } LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = i < 3 ? Ui.dp(this, 6) : 0; l.addView(t, p); } c.addView(l, Ui.row(this, 8)); } }
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openTip = openTip.equals("aim") ? "" : "aim"; request(); } });
    }
    /** Milieu de partie : ou j'en suis, vers quoi aller, quoi chercher. Ouvert d'office du tour 5 a la fin. */
    private void cap(GameTracker.State s, Engine.Scale q) {
        if (q == null) return; LinearLayout c = fold(q.end ? "Fin de partie" : "Compo et cartes à garder", q.level == 1 ? "en avance" : q.level == 2 ? "dans le rythme" : q.level == 3 ? "en retard" : "loin derrière"); if (c == null) return;
        if (!q.end) c.addView(Ui.text(this, q.todo, 13, Ui.TXT, false), Ui.row(this, 3)); c.addView(Ui.text(this, q.status, 12, q.level >= 4 ? Ui.RED : q.level == 3 ? Ui.GOLD : Ui.GREEN, false), Ui.row(this, 4));
        for (int i = 0; i < Math.min(2, q.goals.size()); i++) { Engine.Goal g = q.goals.get(i); if (q.end && g.have == 0) continue; c.addView(Ui.text(this, (i > 0 ? "Sinon : " : g.have > 0 ? "Compo la plus proche : " : "Piste, rien de sûr : ") + g.name + ", " + g.have + " clé" + (g.have > 1 ? "s" : "") + " sur " + g.all, 13, i == 0 ? Ui.TXT : Ui.DIM, true), Ui.row(this, 10)); if (i > 0) continue;
            LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); for (int k = 0; k < 5; k++) { LinearLayout b = Ui.box(this, LinearLayout.VERTICAL); if (k < g.find.size()) { Engine.Hunt h = g.find.get(k); b.addView(thumb(h.id, tierOf(h.id), 44, false)); TextView t = Ui.text(this, h.chance > 0 ? String.format(Locale.FRANCE, "%.0f %%", h.all) : "★" + tierOf(h.id), 11, Ui.DIM, true); t.setGravity(Gravity.CENTER); b.addView(t); } LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = Ui.dp(this, 4); r.addView(b, p); } c.addView(r, Ui.row(this, 5)); }
        if (!q.keep.isEmpty()) c.addView(Ui.text(this, "Garde : " + names(q.keep), 12, Ui.GREEN, false), Ui.row(this, 8)); if (!q.drop.isEmpty()) c.addView(Ui.text(this, "Lâche en premier : " + names(q.drop), 12, Ui.TXT, false), Ui.row(this, 3));
    }
    private static String names(List<String> l) { List<String> r = new ArrayList<String>(); for (String i : l) { String n = Stats.name(i); r.add(n == null ? i : n); } return Engine.join(r, ", "); }
    /** Assemblages trouves par le graphe, y compris avec les cartes chrono. */
    private void combos(int max) {
        Engine.Result e = move; if (e == null || e.combos.isEmpty() && e.wish.isEmpty()) return; LinearLayout c = card(Ui.CARD); c.addView(Ui.text(this, "Combos possibles", 14, Ui.GOLD, true)); c.addView(Ui.text(this, "Trouvés en reliant ce que chaque carte produit et attend. Pas de statistiques de victoire derrière.", 12, Ui.DIM, false), Ui.row(this, 2));
        for (int i = 0; i < Math.min(max, e.combos.size()); i++) { Graph.Combo k = e.combos.get(i); c.addView(Ui.text(this, k.name + "  · tu en as " + k.held.size() + " sur " + k.cards.size(), 13, k.held.size() >= 2 ? Ui.GREEN : Ui.TXT, true), Ui.row(this, 12)); if (k.chain.length() > 0) c.addView(Ui.text(this, k.chain, 12, Ui.TXT, false), Ui.row(this, 2));
            LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); for (int j = 0; j < 7; j++) { LinearLayout b = Ui.box(this, LinearLayout.VERTICAL); if (j < k.cards.size()) { String id = k.cards.get(j); boolean has = k.held.contains(id); Graph.Node n = Graph.nodes.get(id); b.addView(thumb(id, n == null || n.chrono ? 0 : n.tier, 40, false)); TextView t = Ui.text(this, has ? "à toi" : "cherche", 10, has ? Ui.GREEN : Ui.DIM, true); t.setGravity(Gravity.CENTER); t.setMaxLines(1); b.addView(t); } LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = Ui.dp(this, 3); r.addView(b, p); } c.addView(r, Ui.row(this, 5)); if (!k.add.isEmpty()) c.addView(Ui.text(this, "Il manque : " + names(k.add), 12, Ui.DIM, false), Ui.row(this, 3)); }
        if (!e.wish.isEmpty()) { c.addView(Ui.text(this, "Chrono du tour " + (e.turn < 6 ? 6 : 9) + " : à prendre si on te les propose", 13, 0xFFC98CFF, true), Ui.row(this, 12)); grid(c, "", e.wish); }
    }
    private void ideas() {
        Engine.Result e = move; if (e == null || e.ideas.isEmpty()) return; LinearLayout c = card(Ui.CARD); c.addView(Ui.text(this, "Pistes du moteur", 14, Ui.GOLD, true)); c.addView(Ui.text(this, "En plus des compos connues : croisements de familles et de mécaniques possibles dans cette partie. Pas de statistiques de victoire derrière.", 12, Ui.DIM, false), Ui.row(this, 2));
        for (Engine.Idea i : e.ideas) { c.addView(Ui.text(this, i.name + (i.have > 0 ? "  · tu en as " + i.have : ""), 13, i.have > 0 ? Ui.GREEN : Ui.TXT, true), Ui.row(this, 8)); grid(c, "", i.cards); }
    }
    private void advice(GameTracker.State s) {
        if ((!s.inGame || s.over) && Update.url.length() > 0) { LinearLayout l = card(Ui.CARD); l.addView(Ui.text(this, "Version " + Update.version + " disponible", 14, Ui.GOLD, true)); l.addView(Ui.text(this, "Touche pour mettre à jour", 13, Ui.DIM, false)); l.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { tab = 5; scroll.scrollTo(0, 0); request(); } }); }
        if (!s.inGame) { today(); game(s); LinearLayout l = card(Ui.CARD); l.addView(Ui.text(this, "Apprendre : tutos et exercices", 14, Ui.GOLD, true)); l.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { open(LearnActivity.class, null); } }); return; }
        if (s.over && s.battlegrounds && !s.duos) { today(); final String sd = s.seed; body.addView(Ui.button(this, "Revoir la partie", new View.OnClickListener() { public void onClick(View v) { open(ReplayActivity.class, sd); } }, true), Ui.row(this, 8)); bilan(s); combats(s); return; }
        if (!s.battlegrounds || s.choosing || s.duos) { game(s); return; }
        if (s.inCombat) { if (fight(s) != null) { LinearLayout l = card(Ui.CARD); l.addView(Ui.text(this, "Combat en cours", 16, Ui.TXT, true)); odds(l, fight(s), ""); } else note("Combat en cours. Les conseils reviennent à la taverne.", Ui.DIM); }
        Advisor.Plan p = plan; if (p == null || p.ways.isEmpty()) { note(Stats.comps.isEmpty() ? "Chargement des compos…" : "Le conseil arrive au premier tour.", Ui.DIM); return; }
        if (!p.options.isEmpty()) tips("Choix à faire" + (s.source.length() > 0 ? " : " + s.source : ""), p.options, p.options.size());
        else if (!s.inCombat && !Engine.cards.isEmpty() && live) engine(s);
        else if (!p.shop.isEmpty() && !s.inCombat) {
            if (p.shop.get(0).score >= 0.8) { int n = 0; for (Advisor.Tip t : p.shop) if (t.score >= 0.5 && n < 3) n++; tips("À prendre en taverne", p.shop, n); }
            else { LinearLayout c = card(Ui.CARD); Tavern.Advice a = upAdvice(s); c.addView(Ui.text(this, "Rien d'indispensable en vente", 14, Ui.TXT, true)); c.addView(Ui.text(this, a != null && a.score >= 55 ? "C'est plutôt le moment de monter la taverne." : "Aucune carte ne fait avancer tes compos : actualise si tu as l'or.", 12, Ui.DIM, false), Ui.row(this, 2)); }
        }
    }
    private void tips(String title, List<Advisor.Tip> l, int n) {
        LinearLayout c = card(Ui.HI); c.addView(Ui.text(this, title, 14, Ui.GOLD, true));
        for (int i = 0; i < Math.min(n, l.size()); i++) {
            final Advisor.Tip t = l.get(i); LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); FrameLayout f = thumb(t.cardId, tierOf(t.cardId), 48, t.triple); r.addView(f, Ui.lp(Ui.dp(this, 52), -2, 0));
            LinearLayout b = Ui.box(this, LinearLayout.VERTICAL); b.setPadding(Ui.dp(this, 10), 0, 0, 0); b.addView(Ui.text(this, (i + 1) + ". " + t.name, 14, i == 0 ? Ui.GREEN : Ui.TXT, true)); tags(b, t.cardId); b.addView(Ui.text(this, android.text.TextUtils.join(" ", t.why), 12, Ui.TXT, false), Ui.row(this, 1));
            Stats.Info x = Stats.info.get(t.cardId); if (t.cardId.equals(openTip) && x != null && x.text.length() > 0) b.addView(Ui.text(this, "Effet : " + x.text, 12, Ui.DIM, false), Ui.row(this, 3));
            r.addView(b, Ui.lp(0, -2, 1)); r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openTip = t.cardId.equals(openTip) ? "" : t.cardId; request(); } }); c.addView(r, Ui.row(this, 8));
        }
    }

    /** Icone au-dessus du bouton de montee : pourcentage du moment, et graphique quand on la touche. */
    private void upMark(GameTracker.State s) {
        boolean on = live && focused && s.inGame && !s.over && s.battlegrounds && !s.duos && !s.choosing && !s.inCombat && s.turn > 0 && s.tier > 0 && s.tier < 6 && (scene.length() == 0 || scene.equals("GAMEPLAY"));
        if (!on) { up.hide(); chart.close(); upKey = ""; return; } if (phone()) { up.hide(); upKey = ""; if (chart.open()) chart.update(s, upAdvice(s)); return; } // telephone : le pourcentage est dans la ligne
        Tavern.Advice a = upAdvice(s); String t = a == null ? "▲" : String.format(Locale.FRANCE, "▲ %.0f %%", a.percent); int c = a == null ? Ui.DIM : TavernPanel.tint(a);
        if (!upKey.equals(t + c)) { upKey = t + c; upText.setText(Lang.tr(t)); upText.setTextColor(c); android.graphics.drawable.GradientDrawable d = Ui.round(this, Ui.GLASS, 22); d.setStroke(Ui.dp(this, 1), c); upText.setBackground(d); }
        if (a == null) up.hide(); else up.show("up"); if (chart.open()) chart.update(s, a);
    }
    private void upCard(GameTracker.State s) {
        String curve = s.myHeroCard.length() == 0 ? "" : Tavern.curve(s.myHeroCard); if (curve.length() == 0) return;
        Tavern.Advice a = upAdvice(s); LinearLayout c = card(Ui.CARD);
        if (a != null) {
            String t = TavernPanel.title(a, s.tier + 1);
            c.addView(Ui.text(this, t, 14, TavernPanel.tint(a), true));
            c.addView(Ui.text(this, String.format(Locale.FRANCE, "%.0f %% des joueurs %s montent au tour %d.", a.percent, a.heroData ? "avec ton héros" : "(tous héros)", s.turn), 12, Ui.TXT, false), Ui.row(this, 2)); for (String w : a.why) c.addView(Ui.text(this, "• " + w, 12, Ui.TXT, false), Ui.row(this, 2));
            if (a.verdict.equals("level") || a.verdict.equals("hold")) c.addView(Ui.text(this, String.format(Locale.FRANCE, "Écart de placement : %.2f en faveur de %s.", Math.abs(a.delta), a.delta < 0 ? "monter" : "attendre"), 12, Ui.DIM, false));
        }
        c.addView(Ui.text(this, "Rythme habituel : " + curve, 12, Ui.DIM, false), Ui.row(this, 2)); c.addView(Ui.text(this, "Voir le graphique", 13, Ui.GOLD, true), Ui.row(this, 6));
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { { GameTracker.State s = tracker.state(); chart.toggle(s, upAdvice(s)); } } });
    }

    /** Photo carree avec les etoiles de taverne dans le coin. */
    private FrameLayout thumb(String card, int tier, int height, boolean golden) {
        FrameLayout f = new FrameLayout(this); int g = Ui.dp(this, 2); f.setPadding(g, g, g, g); if (golden) f.setBackground(Ui.round(this, Ui.GOLD, 12)); else f.setPadding(0, 0, 0, 0);
        f.addView(pic(card, height), new FrameLayout.LayoutParams(-1, Ui.dp(this, golden ? height - 4 : height)));
        if (tier > 0) {
            TextView t = Ui.text(this, "★" + tier, 11, Ui.GOLD, true); t.setMaxLines(1); t.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0); t.setBackground(Ui.round(this, 0xE612151A, 6));
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT); at.leftMargin = at.topMargin = Ui.dp(this, 4); f.addView(t, at);
        }
        return f;
    }
    private static int tierOf(String id) { Stats.Info x = Stats.info.get(id); return x == null ? 0 : x.tier; }
    private static String stars(int n) { StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) b.append('★'); return b.toString(); }

    private void grid(LinearLayout to, String label, List<String> ids) {
        if (ids.isEmpty()) return;
        if (label.length() > 0) to.addView(Ui.text(this, label, 12, Ui.DIM, true), Ui.row(this, 10)); boolean detail = false;
        for (int i = 0; i < ids.size(); i += 5) {
            LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL);
            for (int j = i; j < i + 5; j++) {
                if (j >= ids.size()) { r.addView(new View(this), Ui.lp(0, 1, 1)); continue; }
                final String id = ids.get(j); Stats.Info x = Stats.info.get(id); if (id.equals(openCard)) detail = true;
                LinearLayout c = Ui.box(this, LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER_HORIZONTAL); int p = Ui.dp(this, 2); c.setPadding(p, p, p, p);
                if (id.equals(openCard)) c.setBackground(Ui.round(this, 0xFF3A424E, 8));
                c.addView(thumb(id, x == null ? 0 : x.tier, 58, false), Ui.lp(-1, -2, 0));
                if (x != null && x.atk + x.hp > 0) { TextView st = Ui.text(this, x.atk + "/" + x.hp, 12, Ui.TXT, true); st.setGravity(Gravity.CENTER); c.addView(st); }
                TextView n = Ui.text(this, x == null ? id : x.name, 11, Ui.TXT, false); n.setMaxLines(2); n.setGravity(Gravity.CENTER); n.setEllipsize(android.text.TextUtils.TruncateAt.END); c.addView(n);
                c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openCard = id.equals(openCard) ? "" : id; request(); } });
                r.addView(c, Ui.lp(0, -2, 1));
            }
            to.addView(r, Ui.row(this, 4));
            if (detail) {
                detail = false; Stats.Info x = Stats.info.get(openCard); if (x == null) continue;
                LinearLayout d = Ui.box(this, LinearLayout.VERTICAL); d.setBackground(Ui.round(this, 0xFF262C36, 8)); int p = Ui.dp(this, 10); d.setPadding(p, p, p, p);
                d.addView(Ui.text(this, x.name, 14, Ui.TXT, true));
                String l = stars(x.tier) + (x.race.length() > 0 ? (x.tier > 0 ? "  " : "") + x.race : ""); if (l.length() > 0) d.addView(Ui.text(this, l, 13, Ui.GOLD, false));
                tags(d, openCard); if (x.text.length() > 0) d.addView(Ui.text(this, x.text, 13, Ui.TXT, false), Ui.row(this, 4));
                to.addView(d, Ui.row(this, 4));
            }
        }
    }
    private static double owned(Stats.Comp k, GameTracker.State s) { int n = 0; for (String id : k.core) if (s.mine.containsKey(id) || s.golden.contains(id)) n++; return k.core.isEmpty() ? 0 : n / (double) k.core.size(); }
    private boolean kept(Stats.Comp k) { return (filterFam.length() == 0 || k.tribe.equals(filterFam) || filterFam.equals("Neutre") && k.tribe.length() == 0) && (filterLevel.length() == 0 || k.level.equals(filterLevel)); }
    private interface Pick { void on(String v); }
    private void chips(LinearLayout to, String label, List<String> values, String current, int perRow, final Pick pick) {
        to.addView(Ui.text(this, label, 12, Ui.DIM, true), Ui.row(this, 8)); LinearLayout r = null; int n = 0;
        for (final String v : values) {
            if (n++ % perRow == 0) { r = Ui.box(this, LinearLayout.HORIZONTAL); to.addView(r, Ui.row(this, 4)); }
            boolean on = v.equals(current); TextView t = Ui.text(this, v, 12, on ? 0xFF1D1503 : Ui.TXT, on); t.setGravity(Gravity.CENTER); t.setMaxLines(1); t.setMinHeight(Ui.dp(this, 40)); t.setBackground(Ui.round(this, on ? Ui.GOLD : Ui.HI, 8));
            t.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { pick.on(v); request(); } }); LinearLayout.LayoutParams p = Ui.lp(0, -2, 1); p.rightMargin = Ui.dp(this, 4); r.addView(t, p);
        }
        for (; n % perRow != 0; n++) { LinearLayout.LayoutParams p = Ui.lp(0, 1, 1); p.rightMargin = Ui.dp(this, 4); r.addView(new View(this), p); }
    }
    private void filterCard(SimView.Data d, boolean play) {
        LinearLayout c = card(Ui.CARD);
        List<String> f = new ArrayList<String>(); f.add("Toutes"); f.addAll(d.complete ? d.tribes : Arrays.asList(Stats.FAMILIES)); f.add("Neutre");
        chips(c, "Famille", f, filterFam.length() == 0 ? "Toutes" : filterFam, 4, new Pick() { public void on(String v) { filterFam = v.equals("Toutes") ? "" : v; } });
        chips(c, "Difficulté", Arrays.asList("Toutes", "Facile", "Moyen", "Difficile"), filterLevel.length() == 0 ? "Toutes" : filterLevel, 4, new Pick() { public void on(String v) { filterLevel = v.equals("Toutes") ? "" : v; } });
        final List<String> o = Arrays.asList("Mon héros", "Placement", "Mes cartes"); if (play) chips(c, "Trier par", o, o.get(sort), 3, new Pick() { public void on(String v) { sort = o.indexOf(v); } });
    }
    private void back() { TextView b = Ui.button(this, "Retour aux compos", new View.OnClickListener() { public void onClick(View v) { tab = 1; openCard = ""; scroll.scrollTo(0, 0); request(); } }, false); body.addView(b, Ui.row(this, 4)); }
    /** La compo la plus proche : cartes que j'ai, cartes qui manquent et chance de les voir ce tour. */
    private void closest(GameTracker.State s) {
        Engine.Goal g = null; if (move != null && move.scale != null) for (Engine.Goal x : move.scale.goals) if (x.have > 0 && g == null) g = x; Stats.Comp k = null; if (g != null) for (Stats.Comp x : Stats.comps) if (x.name.equals(g.name)) k = x; Advisor.Way w = plan == null || plan.ways.isEmpty() ? null : plan.ways.get(0); if (k == null && w != null) k = w.comp; if (k == null) return; for (Advisor.Way x : plan == null ? new ArrayList<Advisor.Way>() : plan.ways) if (x.comp == k) w = x;
        int have = 0; for (String id : k.core) if (s.mine.containsKey(id) || s.golden.contains(id)) have++; LinearLayout c = card(Ui.CARD), h = Ui.box(this, LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL); h.addView(Ui.text(this, k.name, 17, Ui.TXT, true), Ui.lp(0, -2, 1)); h.addView(Ui.text(this, have + " clé" + (have > 1 ? "s" : "") + " sur " + k.core.size(), 14, have > 0 ? Ui.GREEN : Ui.DIM, true)); c.addView(h);
        LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); int n = Math.max(4, Math.min(5, k.core.size())); for (int i = 0; i < n; i++) { if (i >= k.core.size()) { r.addView(new View(this), Ui.lp(0, 1, 1)); continue; } String id = k.core.get(i); boolean mine = s.mine.containsKey(id) || s.golden.contains(id); double p = 0; if (g != null && g.name.equals(k.name)) for (Engine.Hunt x : g.find) if (x.id.equals(id)) p = x.all;
            LinearLayout b = Ui.box(this, LinearLayout.VERTICAL); FrameLayout f = tile(id, 56, mine ? Ui.GREEN : 0); if (!mine) f.setAlpha(0.6f); b.addView(f, Ui.lp(-1, Ui.dp(this, 56), 0)); String nm = Stats.name(id); TextView t = Ui.text(this, nm == null ? id : nm, 12, Ui.TXT, false); t.setMaxLines(2); t.setEllipsize(android.text.TextUtils.TruncateAt.END); b.addView(t, Ui.row(this, 3)); b.addView(Ui.text(this, mine ? "À toi" : p > 0 ? String.format(Locale.FRANCE, "%.0f %%", p) : "★" + tierOf(id), 13, mine ? Ui.GREEN : Ui.GOLD, true)); LinearLayout.LayoutParams q = Ui.lp(0, -2, 1); q.rightMargin = i < n - 1 ? Ui.dp(this, 7) : 0; r.addView(b, q); }
        c.addView(r, Ui.row(this, 10)); c.addView(Ui.text(this, (w != null && w.comp == k ? (w.firm ? "Va vers cette compo : " : "Piste, reste flexible : ") + android.text.TextUtils.join(", ", w.why) : "Compo la plus proche de ton plateau") + ".", 13, Ui.DIM, false), Ui.row(this, 8)); final String id = k.id; c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openComp = id.equals(openComp) ? "" : id; request(); } });
    }
    private void comps() {
        List<Stats.Comp> l = Stats.comps;
        if (l.isEmpty()) { note(Stats.error.length() > 0 ? "Compos indisponibles. Vérifie la connexion." : "Chargement des compos…", Ui.DIM); return; }
        List<Stats.Comp> shown = new ArrayList<Stats.Comp>(); // compos suivies en premier
        for (String id : pins) for (Stats.Comp k : l) if (k.id.equals(id)) shown.add(k);
        GameTracker.State g = tracker.state(); boolean play = g.inGame && !g.over && g.battlegrounds && g.myHeroCard.length() > 0 && !g.choosing; int hidden = 0, advised = 0;
        SimView.Data d = play ? families(g) : new SimView.Data();
        { LinearLayout r = Ui.box(this, LinearLayout.HORIZONTAL); int act = (filterFam.length() > 0 ? 1 : 0) + (filterLevel.length() > 0 ? 1 : 0); TextView a = Ui.button(this, filters ? "Fermer les filtres" : act > 0 ? "Filtres (" + act + ")" : "Filtrer", new View.OnClickListener() { public void onClick(View v) { filters = !filters; request(); } }, false), b = Ui.button(this, "Toutes les cartes", new View.OnClickListener() { public void onClick(View v) { tab = 4; openCard = ""; scroll.scrollTo(0, 0); request(); } }, false); LinearLayout.LayoutParams q = Ui.lp(0, -2, 1); q.rightMargin = Ui.dp(this, 8); r.addView(a, q); r.addView(b, Ui.lp(0, -2, 1)); body.addView(r, Ui.row(this, 4)); }
        if (filters) filterCard(d, play); if (play && !d.complete) familyPicker(g); if (play && !filters) closest(g);
        for (Stats.Comp k : l) if (!Review.available(k, d)) hidden++;
        List<Stats.Comp> pool = new ArrayList<Stats.Comp>(play && sort != 1 ? Stats.forHero(g.myHeroCard, d) : l);
        if (play && sort == 2) { final GameTracker.State q = g; Collections.sort(pool, new Comparator<Stats.Comp>() { public int compare(Stats.Comp a, Stats.Comp b) { return Double.compare(owned(b, q), owned(a, q)); } }); }
        if (filterFam.length() + filterLevel.length() > 0) for (Iterator<Stats.Comp> i = shown.iterator(); i.hasNext();) if (!kept(i.next())) i.remove();
        for (Stats.Comp k : pool) if (shown.size() < 18 && !shown.contains(k) && Review.available(k, d) && kept(k)) shown.add(k);
        if (shown.isEmpty()) note("Aucune compo ne correspond à ces filtres.", Ui.GOLD);
        if (play) note((sort == 1 ? "Triées par placement." : sort == 2 ? "Triées selon tes cartes." : "Triées pour " + g.myHero + ".") + (d.complete ? " " + hidden + " compos masquées." : ""), Ui.DIM);
        for (final Stats.Comp k : shown) {
            final boolean show = k.id.equals(openComp); LinearLayout c = card(show ? 0xFF232932 : Ui.CARD); c.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, show ? 12 : 8));
            LinearLayout h = Ui.box(this, LinearLayout.VERTICAL), r = Ui.box(this, LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
            if (!show) { LinearLayout z = Ui.box(this, LinearLayout.HORIZONTAL); for (int i = 0; i < Math.min(2, k.core.size()); i++) { ImageView v = pic(k.core.get(i), 40); LinearLayout.LayoutParams q = Ui.lp(Ui.dp(this, 30), Ui.dp(this, 42), 0); q.rightMargin = Ui.dp(this, 3); z.addView(v, q); } z.setPadding(0, 0, Ui.dp(this, 9), 0); r.addView(z); }
            LinearLayout nb = Ui.box(this, LinearLayout.VERTICAL); if (show && k.power.length() > 0) {
                TextView b = Ui.text(this, k.power, 13, 0xFF1D1503, true); b.setGravity(Gravity.CENTER); b.setPadding(Ui.dp(this, 7), Ui.dp(this, 1), Ui.dp(this, 7), Ui.dp(this, 1));
                b.setBackground(Ui.round(this, k.power.startsWith("S") ? Ui.GOLD : k.power.startsWith("A") ? Ui.GREEN : Ui.DIM, 5));
                LinearLayout.LayoutParams bp = Ui.lp(-2, -2, 0); bp.rightMargin = Ui.dp(this, 8); r.addView(b, bp);
            }
            nb.addView(Ui.text(this, k.name, 15, Ui.TXT, true)); r.addView(nb, Ui.lp(0, -2, 1)); r.addView(Ui.num(this, String.format(Locale.FRANCE, "%.2f", k.avg), 17, Ui.TXT)); r.addView(pinButton(k)); h.addView(r);
            boolean tip = play && advised < 3 && Review.seen(k, d) && !pins.contains(k.id); if (tip) advised++; if (!show) { int have = 0; for (String id : k.core) if (g.mine.containsKey(id) || g.golden.contains(id)) have++; nb.addView(Ui.text(this, (tip ? "Conseillée pour ton héros" : k.tribe + (k.level.length() > 0 ? ", " + k.level.toLowerCase(Locale.FRANCE) : "")) + (play && have > 0 ? ", " + have + " clé" + (have > 1 ? "s" : "") + " sur " + k.core.size() : ""), 13, play && have > 0 ? Ui.GREEN : tip ? Ui.GOLD : Ui.DIM, false)); }
            StringBuilder b = new StringBuilder(k.tribe);
            if (k.level.length() > 0) b.append(b.length() > 0 ? " · " : "").append(k.level);
            if (k.top4 >= 0) b.append(b.length() > 0 ? " · " : "").append(String.format(Locale.FRANCE, "Top 4 : %.0f %% · 1er : %.0f %%", k.top4, k.first));
            if (show && b.length() > 0) h.addView(Ui.text(this, b, 13, Ui.DIM, false), Ui.row(this, 2));
            if (play && d.tribes.size() > 0 && !Review.seen(k, d)) { h.addView(Ui.text(this, "Famille pas encore vue", 12, Ui.RED, false)); c.setAlpha(0.65f); }
            c.addView(h);
            if (play && show) { int have = 0; StringBuilder miss = new StringBuilder(); for (String id : k.core) if (g.mine.containsKey(id) || g.golden.contains(id)) have++; else { String nn = Stats.name(id); miss.append(miss.length() > 0 ? ", " : "").append(nn == null ? id : nn); }
                h.addView(Ui.text(this, "Tu as " + have + " cartes clés sur " + k.core.size() + (show && miss.length() > 0 ? ". Il manque : " + miss : ""), 12, have > 0 ? Ui.GREEN : Ui.DIM, false), Ui.row(this, 2)); }
            if (show) {
                grid(c, "Cartes clés", k.core); grid(c, "Compléments", k.addon); grid(c, "À faire tourner", k.cycle);
                if (k.tip.length() > 0) { c.addView(Ui.text(this, "Quand s'engager", 12, Ui.DIM, true), Ui.row(this, 10)); c.addView(Ui.text(this, k.tip, 13, Ui.TXT, false), Ui.row(this, 2)); }
            }
            (show ? h : c).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openComp = show ? "" : k.id; openCard = ""; request(); } });
        }
        if (play) { LinearLayout x = fold("Pistes du moteur", "combos et croisements"); if (x != null) { combos(4); ideas(); } }
        if (play && d.complete) { LinearLayout x = fold("Familles de la partie", android.text.TextUtils.join(", ", d.tribes)); if (x != null) familyPicker(g); }
        note("Le chiffre est la place moyenne : plus bas, c'est mieux. Touche le rond d'une compo (3 au maximum) pour repérer ses cartes en taverne. Stats Firestone.", Ui.DIM);
    }
    private void combats(GameTracker.State s) {
        if (s.combats.isEmpty()) { note("Aucun combat pour l'instant.", Ui.DIM); return; }
        for (int i = s.combats.size() - 1; i >= 0; i--) {
            GameTracker.Combat x = s.combats.get(i); LinearLayout r = card(Ui.CARD); r.setOrientation(LinearLayout.HORIZONTAL);
            r.addView(Ui.text(this, "T" + x.turn + "  " + x.opponent + (sim.data.seed.equals(s.seed) && sim.data.fights.get(x.turn) != null ? "\nPrévu : " + shortOdds(sim.data.fights.get(x.turn)) : ""), 14, Ui.TXT, false), Ui.lp(0, -2, 1));
            r.addView(Ui.text(this, x.result > 0 ? "Gagné, +" + x.damage : x.result < 0 ? "Perdu, −" + x.damage : "Égalité", 14, x.result > 0 ? Ui.GREEN : x.result < 0 ? Ui.RED : Ui.DIM, true));
        }
    }
    static String place(int p) { return p == 1 ? "1er" : p + "e"; }
}
