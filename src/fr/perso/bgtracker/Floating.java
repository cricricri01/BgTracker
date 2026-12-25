package fr.perso.bgtracker;

import android.content.*;
import android.graphics.PixelFormat;
import android.util.DisplayMetrics;
import android.view.*;

/** Petit bouton flottant, deplacable au doigt ; position memorisee par cle. */
class Floating {
    final View v; float tapY; private final Context c; private final WindowManager wm; private final SharedPreferences prefs; private final Runnable tap; private final int w, h;
    private WindowManager.LayoutParams p; private boolean shown; private String key = "";
    /** cx, cy : centre de depart ; cx est un decalage par rapport au milieu, les deux en fraction de la hauteur. */
    private final float cx, cy;
    Floating(Context ctx, WindowManager m, SharedPreferences s, View view, int width, int height, float x, float y, Runnable onTap) {
        c = ctx; wm = m; prefs = s; v = view; w = width; h = height; cx = x; cy = y; tap = onTap;
        v.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy; int sx, sy; boolean moved;
            public boolean onTouch(View z, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { dx = e.getRawX(); dy = e.getRawY(); sx = p.x; sy = p.y; moved = false; }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    float mx = e.getRawX() - dx, my = e.getRawY() - dy; if (!moved && Math.hypot(mx, my) < Ui.dp(c, 8)) return true;
                    moved = true; DisplayMetrics m = metrics(); p.x = Math.max(0, Math.min(sx + (int) mx, m.widthPixels - w)); p.y = Math.max(0, Math.min(sy + (int) my, m.heightPixels - h));
                    try { wm.updateViewLayout(v, p); } catch (Throwable ignored) { }
                } else if (e.getAction() == MotionEvent.ACTION_UP) {
                    if (!moved) { tapY = e.getY(); tap.run(); return true; }
                    DisplayMetrics m = metrics(); prefs.edit().putFloat("bx" + key, p.x / (float) m.widthPixels).putFloat("by" + key, p.y / (float) m.heightPixels).apply();
                }
                return true;
            }
        });
    }
    private DisplayMetrics metrics() { DisplayMetrics m = new DisplayMetrics(); wm.getDefaultDisplay().getRealMetrics(m); return m; }
    /** Cle vide = cacher. */
    void show(String k) {
        if (k.length() == 0) { hide(); return; }
        if (shown && k.equals(key)) return;
        key = k; DisplayMetrics m = metrics();
        p = new WindowManager.LayoutParams(w, h, 2038, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT; float x = prefs.getFloat("bx" + k, -1), y = prefs.getFloat("by" + k, -1);
        p.x = x >= 0 ? Math.round(x * m.widthPixels) : Math.round(m.widthPixels / 2f + cx * m.heightPixels - w / 2f); p.y = y >= 0 ? Math.round(y * m.heightPixels) : Math.max(0, Math.round(cy * m.heightPixels - h / 2f));
        try { if (shown) wm.updateViewLayout(v, p); else { wm.addView(v, p); shown = true; } } catch (Throwable t) { Hs.lastError = "bouton : " + t; }
    }
    void hide() { if (shown) try { wm.removeView(v); } catch (Throwable ignored) { } shown = false; }
}
