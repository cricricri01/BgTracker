package fr.perso.bgtracker;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;

/** Saisie de la cote sur un pave de chiffres : marche aussi dans le panneau pose sur le jeu, ou le clavier ne s'ouvre pas. */
class Rating {
    interface Done { void set(int value); }
    static int tint(String change) { return change.startsWith("+") ? Ui.GREEN : change.startsWith("−") ? Ui.RED : Ui.TXT; }
    private static String typed = "", place = "";
    /** key : ce que l'on note, pour garder les chiffres tapes si l'ecran se redessine. */
    static LinearLayout pad(final Context c, String key, final int before, int value, final int cols, final Done done) {
        final boolean[] sure = {false};
        if (!place.equals(key)) { place = key; typed = value > 0 ? "" + value : ""; } LinearLayout l = Ui.box(c, LinearLayout.VERTICAL); final TextView big = Ui.num(c, "", 30, Ui.TXT), sub = Ui.text(c, "", 13, Ui.DIM, true); big.setGravity(Gravity.CENTER); sub.setGravity(Gravity.CENTER); l.addView(big, Ui.lp(-1, -2, 0)); l.addView(sub, Ui.lp(-1, -2, 0));
        final Runnable show = new Runnable() { public void run() { big.setText(typed.length() > 0 ? typed : "–"); int n = typed.length() > 0 ? Integer.parseInt(typed) : 0; boolean full = before > 0 && n > 0 && (sure[0] || typed.length() >= ("" + before).length()); String d = full ? Session.change(before, n) : ""; sub.setText(Lang.tr(before <= 0 ? "Le chiffre affiché par Hearthstone" : !full ? "Avant : " + before : Math.abs(n - before) > 300 ? d + (sure[0] ? " : touche encore OK pour confirmer" : " : gros écart, vérifie le chiffre") : d + " depuis " + before)); sub.setTextColor(full ? Math.abs(n - before) > 300 ? Ui.GOLD : tint(d) : Ui.DIM); } }; show.run();
        String[] k = cols == 3 ? new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK"} : new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "⌫", "OK"}; LinearLayout r = null; for (int i = 0; i < 12; i++) { if (i % cols == 0) { r = Ui.box(c, LinearLayout.HORIZONTAL); l.addView(r, Ui.row(c, i == 0 ? 10 : 6)); } final String x = k[i]; TextView t = Screen.small(c, x, new View.OnClickListener() { public void onClick(View v) { if (x.equals("OK")) { if (typed.length() == 0) return; int n = Integer.parseInt(typed); if (before > 0 && Math.abs(n - before) > 300 && !sure[0]) { sure[0] = true; show.run(); return; } place = ""; done.set(n); } else { sure[0] = false; if (x.equals("⌫")) typed = typed.length() > 0 ? typed.substring(0, typed.length() - 1) : ""; else if (typed.length() < 5) typed = typed.equals("0") ? x : typed + x; show.run(); } } }); t.setTextSize(18); if (x.equals("⌫")) t.setContentDescription(Lang.tr("Effacer")); if (i == 11) { t.setTextColor(0xFF12151A); t.setBackground(Ui.round(c, Ui.GOLD, 14)); } LinearLayout.LayoutParams q = Ui.lp(0, -2, 1); if (i % cols < cols - 1) q.rightMargin = Ui.dp(c, 6); r.addView(t, q); }
        return l;
    }
    static void close() { place = ""; }

    /** Courbe des dernieres cotes : une ligne, la derniere valeur marquee, les bornes ecrites a gauche. */
    static class Curve extends View {
        private final int[] v; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Curve(Context c, int[] v) { super(c); this.v = v; }
        @Override protected void onDraw(Canvas g) {
            float d = Ui.dp(getContext(), 100) / 100f, w = getWidth(), h = getHeight(), left = 46 * d, right = w - 10 * d, top = 12 * d, base = h - 12 * d; int lo = v[0], hi = v[0]; for (int x : v) { lo = Math.min(lo, x); hi = Math.max(hi, x); } float span = Math.max(1, hi - lo);
            p.setTypeface(Ui.font(getContext(), 0)); p.setTextSize(12 * d); p.setTextAlign(Paint.Align.RIGHT); p.setStyle(Paint.Style.FILL); p.setColor(Ui.DIM); g.drawText("" + hi, left - 8 * d, top + 4 * d, p); if (hi > lo) g.drawText("" + lo, left - 8 * d, base + 4 * d, p);
            p.setStrokeWidth(d); p.setColor(0xFF333B47); g.drawLine(left, top, right, top, p); g.drawLine(left, base, right, base, p); p.setColor(Ui.GREEN); p.setStrokeWidth(2 * d); float px = 0, py = 0; for (int i = 0; i < v.length; i++) { float x = left + (right - left) * i / Math.max(1, v.length - 1), y = hi > lo ? base - (base - top) * (v[i] - lo) / span : (top + base) / 2; if (i > 0) g.drawLine(px, py, x, y, p); px = x; py = y; }
            p.setColor(Ui.CARD); g.drawCircle(px, py, 6 * d, p); p.setColor(Ui.GOLD); g.drawCircle(px, py, 4 * d, p);
        }
    }
}
