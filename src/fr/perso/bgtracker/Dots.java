package fr.perso.bgtracker;

import android.content.*;
import android.graphics.*;
import android.util.DisplayMetrics;
import android.view.*;
import java.util.*;

/** Pastilles au-dessus des cartes en vente. La fenetre laisse passer les touches. */
class Dots extends View {
    static final int[] COLORS = {0xFF5CE08A, 0xFF5AA9FF, 0xFFC98CFF};
    // Mesures en fraction de la hauteur d'ecran : la taverne est centree et proportionnelle a la hauteur.
    static final float CENTER = 0.503f, T_CENTER = 0.5007f, STEP = 0.1285f, TOP = 0.267f; // taverne, mesuree sur Galaxy Tab S9 FE, 2304 x 1440 : juste au-dessus de l'etoile de niveau, sans cacher le prix
    static final float HERO_STEP = 0.315f, HERO_TOP = 0.27f; // choix du heros
    static final float PICK_STEP = 0.30f, PICK_TOP = 0.235f; // decouverte et autres choix
    static final float BOARD_TOP = 0.466f; // mon plateau : bord haut des serviteurs, reglable
    // Telephone (interface plus grosse), mesure sur des captures de Galaxy S23, 2340 x 1080
    static final float P_CENTER = 0.4972f, P_STEP = 0.1803f, P_TOP = 0.241f, P_BOARD = 0.503f, P_PICK_CENTER = 0.4987f, P_PICK = 0.1889f, P_PICK_TOP = 0.241f;
    static final int SHOP = 0, HERO = 1, PICK = 2, BOARD = 3;
    private final float gap, top; private final boolean phone; private final int kind; private final String key; private final int most;
    static class Mark { int slot, count; String label = ""; boolean tag, best, sell; int tint; List<Integer> colors = new ArrayList<Integer>(); List<Boolean> core = new ArrayList<Boolean>(); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG); private final int[] loc = new int[2];
    private final SharedPreferences prefs; private final WindowManager wm; private boolean shown;
    private List<Mark> marks = new ArrayList<Mark>(); boolean test;

    Dots(Context c, WindowManager w, SharedPreferences p, int kind) { super(c); wm = w; prefs = p; this.kind = kind; DisplayMetrics q = c.getResources().getDisplayMetrics(); phone = (!Ui.MAC || System.getProperty("bg.phone") != null) && Math.min(q.widthPixels, q.heightPixels) < 500 * q.density; boolean mine = phone && (kind == SHOP || kind == BOARD); gap = mine ? P_STEP : kind == HERO ? HERO_STEP : kind == PICK ? PICK_STEP : STEP; top = mine ? kind == SHOP ? P_TOP : P_BOARD : kind == HERO ? HERO_TOP : kind == PICK ? PICK_TOP : kind == BOARD ? BOARD_TOP : TOP; key = mine ? kind == SHOP ? "ms" : "mb" : kind == HERO ? "h" : kind == PICK ? "p" : kind == BOARD ? "b" : "s2"; most = kind == HERO ? 4 : kind == PICK ? 3 : 7; paint.setTextAlign(Paint.Align.CENTER); paint.setTypeface(Ui.font(c, 1)); }

    private float x(int slot, int count, float w, float h, float dx, float scale) { if (five(count)) return w * P_PICK_CENTER + (slot - 2) * h * P_PICK; return w * (gap == P_STEP ? P_CENTER : gap == STEP ? T_CENTER : CENTER) + (slot - (count - 1) / 2f) * h * (gap != PICK_STEP || count <= 3 ? gap : count == 4 ? 0.25f : 0.13f) * scale + dx * h; }
    /** Taverne chronodistordue (cinq cartes) sur telephone : position mesuree. */
    private boolean five(int count) { return phone && kind == PICK && count == 5 && !test; }
    private float y(float h, float dy) { return !marks.isEmpty() && five(marks.get(0).count) ? h * P_PICK_TOP : h * (top + dy); }

    void set(List<Mark> m) {
        marks = m; boolean want = test || !m.isEmpty();
        if (want) { place(); invalidate(); } else hide();
    }
    void move(float dx, float dy, float scale) {
        prefs.edit().putFloat(key + "dx", prefs.getFloat(key + "dx", 0) + dx).putFloat(key + "dy", prefs.getFloat(key + "dy", 0) + dy).putFloat(key + "scale", prefs.getFloat(key + "scale", 1) + scale).apply();
        if (shown) { place(); invalidate(); }
    }
    void resetPosition() { prefs.edit().remove(key + "dx").remove(key + "dy").remove(key + "scale").apply(); if (shown) { place(); invalidate(); } }
    private DisplayMetrics screen() { DisplayMetrics m = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(m); return m; }
    /** Bande fine, juste a la hauteur des pastilles. Opacite 0.8 : maximum pour qu'Android laisse passer les touches. */
    private void place() {
        DisplayMetrics m = screen(); int band = Math.round(m.heightPixels * 0.06f);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(m.widthPixels, band, 2038,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT; p.x = 0; p.y = Math.round(y(m.heightPixels, prefs.getFloat(key + "dy", 0)) - band / 2f); p.alpha = 0.8f;
        try { if (shown) wm.updateViewLayout(this, p); else { wm.addView(this, p); shown = true; } } catch (Throwable t) { Hs.lastError = "pastilles : " + t; }
    }
    void hide() { if (shown) try { wm.removeView(this); } catch (Throwable ignored) { } shown = false; }

    /** Place du panneau a l'ecran : aucune etiquette ne se dessine par-dessus. */
    static final Rect cover = new Rect();
    static boolean under(float x, float y, float w, float h) { return !cover.isEmpty() && x + w > cover.left && x - w < cover.right && y + h > cover.top && y - h < cover.bottom; }
    @Override protected void onDraw(Canvas c) {
        DisplayMetrics m = screen(); getLocationOnScreen(loc); float h = m.heightPixels, r = h * 0.0145f;
        float dx = prefs.getFloat(key + "dx", 0), scale = prefs.getFloat(key + "scale", 1), cy = y(h, prefs.getFloat(key + "dy", 0)) - loc[1];
        if (test) { for (int i = 0; i < most; i++) dot(c, x(i, most, m.widthPixels, h, dx, scale) - loc[0], cy, r, 0xFFFFFFFF, true); return; }
        for (Mark k : marks) { float half = k.colors.isEmpty() ? h * 0.03f : (k.colors.size() + 0.5f) * r * 1.15f; if (under(x(k.slot, k.count, m.widthPixels, h, dx, scale), cy + loc[1], half, r)) continue;
            float cx = x(k.slot, k.count, m.widthPixels, h, dx, scale) - loc[0] - (k.colors.size() - 1) * r * 1.15f;
            if (k.label.length() > 0) { String word = Lang.tr(k.label);
                boolean act = k.best || k.sell; paint.setTextSize(h * (act ? 0.019f : k.tag ? 0.0145f : 0.022f)); float pad = act ? r * 0.8f : k.tag ? r * 0.55f : r, tall = r * (act ? 1.15f : k.tag ? 0.85f : 1.35f), w = paint.measureText(word) / 2 + pad, mid = k.colors.isEmpty() ? x(k.slot, k.count, m.widthPixels, h, dx, scale) - loc[0] : cx - r * 1.4f - w;
                paint.setStyle(Paint.Style.FILL); paint.setColor(k.best ? Ui.GOLD : k.sell ? 0xFF12151A : k.tag ? 0xA612151A : 0xFF12151A); c.drawRoundRect(new RectF(mid - w, cy - tall, mid + w, cy + tall), tall, tall, paint);
                if (k.sell) { paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(h * 0.002f); paint.setColor(Ui.RED); c.drawRoundRect(new RectF(mid - w, cy - tall, mid + w, cy + tall), tall, tall, paint); paint.setStyle(Paint.Style.FILL); }
                paint.setColor(k.best ? 0xFF1D1503 : k.tint); if (k.tag && !act) paint.setShadowLayer(h * 0.003f, 0, 0, 0xFF000000); c.drawText(word, mid, cy + h * (act ? 0.0067f : k.tag ? 0.0051f : 0.0078f), paint); paint.clearShadowLayer();
            }
            for (int i = 0; i < k.colors.size(); i++) dot(c, cx + i * r * 2.3f, cy, r, k.colors.get(i), k.core.get(i));
        }
    }
    /** Pleine = carte cle ; anneau = complement. */
    private void dot(Canvas c, float x, float y, float r, int color, boolean core) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xFF12151A); c.drawCircle(x, y, r * 1.18f, paint);
        paint.setColor(color);
        if (core) c.drawCircle(x, y, r * 0.95f, paint);
        else { paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(r * 0.38f); c.drawCircle(x, y, r * 0.72f, paint); }
    }
}
