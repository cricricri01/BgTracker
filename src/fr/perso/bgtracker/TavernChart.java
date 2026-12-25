package fr.perso.bgtracker;

/** Barres : part des joueurs qui montent a chaque tour. Le dessin passe par Pen pour pouvoir etre verifie hors Android. */
class TavernChart {
    interface Pen { void bar(float l, float t, float r, float b, float radius, int color); void line(float x1, float y1, float x2, float y2, float w, int color); void text(String s, float x, float y, float size, int color, boolean bold, int align); }
    static final int FIRST = 2, LAST = 12, BAR = 0xFF7C8FA8, NOW = 0xFFFFC65C, MARK = 0xFFF4F2EE, INK = 0xFFF4F2EE, SOFT = 0xFFB4BAC4, GRID = 0xFF333B47;

    /** hero / all : 0 a 1 par tour (index = tour), -1 = pas de donnee. d = densite. */
    static void paint(Pen p, float w, float h, float d, double[] hero, double[] all, int now, int picked) {
        float left = 44 * d, right = w - 6 * d, top = 20 * d, base = h - 22 * d, step = (right - left) / (LAST - FIRST + 1), bw = Math.min(24 * d, step - 4 * d);
        for (int i = 0; i <= 2; i++) { float y = base - (base - top) * i / 2; p.line(left, y, right, y, i == 0 ? 1.5f * d : d, GRID); p.text(i * 50 + (i == 2 ? " %" : ""), left - 5 * d, y + 4 * d, 11 * d, SOFT, false, 1); }
        int best = -1; for (int t = FIRST; t <= LAST; t++) if (hero[t] >= 0 && (best < 0 || hero[t] > hero[best])) best = t;
        for (int t = FIRST; t <= LAST; t++) {
            float cx = left + step * (t - FIRST + 0.5f); double v = hero[t]; boolean on = t == now;
            if (t == picked) p.bar(cx - step / 2 + d, top - 14 * d, cx + step / 2 - d, h, 4 * d, 0xFF262C36);
            float y = base; if (v >= 0) { y = base - (float) (v * (base - top)); if (v > 0.004) p.bar(cx - bw / 2, y, cx + bw / 2, base, 4 * d, on ? NOW : BAR); }
            float label = y; if (all[t] >= 0) { float a = base - (float) (all[t] * (base - top)); p.line(cx - bw / 2 - 2 * d, a, cx + bw / 2 + 2 * d, a, 4 * d, 0xFF12151A); p.line(cx - bw / 2 - 2 * d, a, cx + bw / 2 + 2 * d, a, 2 * d, MARK); label = Math.min(y, a); }
            if (v >= 0 && (on || t == best || t == picked)) p.text(Math.round(v * 100) + " %", cx, label - 5 * d, 11 * d, INK, true, 0);
            if (v < 0 && all[t] < 0) p.text("–", cx, base - 5 * d, 11 * d, SOFT, false, 0);
            p.text(String.valueOf(t), cx, base + 15 * d, on ? 13 * d : 12 * d, on ? INK : SOFT, on, 0);
        }
    }
    static int turnAt(float x, float w, float d) { float left = 44 * d, right = w - 6 * d; int t = FIRST + (int) Math.floor((x - left) / ((right - left) / (LAST - FIRST + 1))); return t < FIRST || t > LAST ? -1 : t; }
}
