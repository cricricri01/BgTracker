package fr.perso.bgtracker;

import android.app.Activity;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Elements communs aux ecrans plein format. */
class Screen {
    static final int BACK = 0xFF12151A;
    static int tint(int level) { return level == 1 ? Ui.GREEN : level == 2 ? Ui.TXT : level == 3 ? Ui.GOLD : level == 4 ? Ui.RED : Ui.DIM; }
    static LinearLayout panel(Context c, String title) { LinearLayout l = Ui.box(c, LinearLayout.VERTICAL); int p = Ui.dp(c, 14); l.setPadding(p, p, p, p); l.setBackground(Ui.round(c, Ui.CARD, 18)); if (title.length() > 0) l.addView(Ui.text(c, title, 16, Ui.TXT, true)); return l; }
    static TextView small(Context c, String s, View.OnClickListener l) { TextView t = Ui.text(c, s, 14, Ui.TXT, true); t.setGravity(Gravity.CENTER); t.setMaxLines(1); t.setMinHeight(Ui.dp(c, 48)); t.setBackground(Ui.round(c, Ui.HI, 14)); t.setOnClickListener(l); return t; }
    /** Carte : image, nom, stats, etiquette principale. */
    static LinearLayout card(final Context c, Replay.Card k, boolean lit, int size, View.OnClickListener tap) {
        LinearLayout l = Ui.box(c, LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER_HORIZONTAL); int p = Ui.dp(c, 3); l.setPadding(p, p, p, p); if (lit) l.setBackground(Ui.round(c, Ui.GOLD, 14));
        FrameLayout f = new FrameLayout(c); int g = Ui.dp(c, k.golden ? 2 : 0); f.setPadding(g, g, g, g); if (k.golden) f.setBackground(Ui.round(c, Ui.GOLD, 13)); ImageView v = new ImageView(c); v.setScaleType(ImageView.ScaleType.CENTER_CROP); v.setBackground(Ui.round(c, 0xFF262C36, 11)); v.setClipToOutline(true); v.setContentDescription(k.name); Ui.art(v, k.id); f.addView(v, new FrameLayout.LayoutParams(-1, size));
        Stats.Info x = Stats.info.get(Engine.base(k.id)); if (x != null && x.tier > 0) { TextView t = Ui.text(c, "★" + x.tier, 12, Ui.GOLD, true); t.setPadding(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0); t.setBackground(Ui.round(c, 0xE612151A, 6)); FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT); at.leftMargin = at.topMargin = Ui.dp(c, 5); f.addView(t, at); }
        l.addView(f, Ui.lp(-1, -2, 0)); int ink = lit ? 0xFF1D1503 : Ui.TXT; TextView s = Ui.text(c, k.spell ? "Sort" : k.atk + "/" + k.hp, 13, ink, true); s.setMaxLines(1); s.setGravity(Gravity.CENTER); l.addView(s);
        TextView n = Ui.text(c, k.name, 11, ink, false); n.setMaxLines(2); n.setMinLines(2); n.setGravity(Gravity.CENTER); n.setEllipsize(android.text.TextUtils.TruncateAt.END); l.addView(n);
        List<String> t = Engine.tags(k.id); if (!t.isEmpty()) { TextView m = Ui.text(c, t.get(0), 9, lit ? ink : OverlayService.tagTint(t.get(0)), true); m.setMaxLines(1); m.setGravity(Gravity.CENTER); l.addView(m); } if (tap != null) l.setOnClickListener(tap); return l;
    }
    private static boolean white(int[] p, int from, int step, int n) { int ok = 0; for (int i = 0; i < n; i++) { int c = p[from + i * step]; if ((c >>> 24) > 200 && (c >> 16 & 255) > 232 && (c >> 8 & 255) > 232 && (c & 255) > 232) ok++; } return ok >= n * 0.98; }
    /** x, y, largeur, hauteur utiles. */
    static int[] bounds(int[] p, int w, int h) {
        int l = 0, r = 0, t = 0, b = 0, mw = w * 2 / 5, mh = h * 2 / 5; while (l < mw && white(p, l, w, h)) l++; while (r < mw && white(p, w - 1 - r, w, h)) r++; while (t < mh && white(p, t * w, 1, w)) t++; while (b < mh && white(p, (h - 1 - b) * w, 1, w)) b++;
        if (l == mw || r == mw || t == mh || b == mh) return new int[]{0, 0, w, h}; int e = Math.max(2, w / 64); if (l > 0) l += e; if (r > 0) r += e; if (t > 0) t += e; if (b > 0) b += e; return new int[]{l, t, w - l - r, h - t - b}; // e : le bord flou de la bande
    }
    static LinearLayout frame(Activity a) { LinearLayout r = Ui.box(a, LinearLayout.VERTICAL); r.setBackgroundColor(BACK); return r; }
    /** Enveloppe qui garde le contenu hors des barres du systeme quand elles sont visibles. */
    static class Safe extends FrameLayout {
        Safe(Context c) { super(c); setBackgroundColor(BACK); }
        @Override public WindowInsets onApplyWindowInsets(WindowInsets i) { setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom()); return i.consumeSystemWindowInsets(); }
    }
    static View safe(Activity a, View v) { Safe s = new Safe(a); s.addView(v, new FrameLayout.LayoutParams(-1, -1)); return s; }
    /** Plein ecran : barres d'etat et de raccourcis cachees, un glissement depuis le bord les ramene un instant. */
    static void full(Activity a) {
        try { View d = a.getWindow().getDecorView(); d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION); } catch (Throwable t) { Hs.lastError = "plein écran : " + t; }
        if (android.os.Build.VERSION.SDK_INT >= 30) try { // classes absentes du SDK de compilation
            Object c = Window.class.getMethod("getInsetsController").invoke(a.getWindow()); if (c == null) return; Class<?> k = Class.forName("android.view.WindowInsetsController");
            k.getMethod("setSystemBarsBehavior", int.class).invoke(c, 2); k.getMethod("hide", int.class).invoke(c, Class.forName("android.view.WindowInsets$Type").getMethod("systemBars").invoke(null));
        } catch (Throwable t) { Hs.lastError = "plein écran : " + t; }
    }
    /** Cache le panneau flottant tant qu'un ecran plein format est devant, sauf en ecran partage. */
    static void front(Activity a, boolean on) {
        boolean split = false; if (on && android.os.Build.VERSION.SDK_INT >= 24) try { split = (Boolean) Activity.class.getMethod("isInMultiWindowMode").invoke(a); } catch (Throwable ignored) { }
        OverlayService o = OverlayService.instance; if (o != null) o.veil(on && !split);
    }
    static LinearLayout header(final Activity a, String title) {
        LinearLayout h = Ui.box(a, LinearLayout.HORIZONTAL); h.setGravity(Gravity.CENTER_VERTICAL); ImageView b = Ui.icon(a, R.drawable.ic_back, 48, Ui.HI, 24); b.setContentDescription(Lang.tr("Retour")); b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { a.onBackPressed(); } }); h.addView(b);
        TextView t = Ui.text(a, title, 20, Ui.TXT, true); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setPadding(Ui.dp(a, 14), 0, 0, 0); h.addView(t, Ui.lp(0, -2, 1)); return h;
    }
}
