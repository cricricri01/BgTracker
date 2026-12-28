package fr.perso.bgtracker;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

class Ui {
    static final int BG = 0xF0161A20, /* verre : on voit le jeu a travers */ GLASS = 0xBE161B22, EDGE = 0x2EFFFFFF, CARD = 0xFF1D222A, HI = 0xFF2A313B, TXT = 0xFFF4F2EE, DIM = 0xFFB4BAC4, GOLD = 0xFFFFC65C, GREEN = 0xFF7FD6C2, RED = 0xFFFF9A76;
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static final boolean WIN = "Windows".equals(android.os.Build.MODEL), MAC = WIN || "Mac".equals(android.os.Build.MODEL); // MAC : version ordinateur, Mac ou Windows
    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c); t.setText(s instanceof android.text.SpannableString ? s : Lang.tr(s)); t.setTextSize(sp); t.setTextColor(color);
        t.setTypeface(font(c, bold ? 1 : 0)); return t;
    }
    private static final Typeface[] FONTS = new Typeface[3];
    /** Barlow (licence OFL, assets/barlow-OFL.txt) : 0 texte, 1 gras, 2 chiffres etroits. */
    static synchronized Typeface font(Context c, int i) { if (FONTS[i] == null) try { FONTS[i] = Typeface.createFromAsset(c.getAssets(), i == 0 ? "barlow.ttf" : i == 1 ? "barlow_bold.ttf" : "barlow_num.ttf"); } catch (Throwable t) { FONTS[i] = i == 0 ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD; } return FONTS[i]; }
    static TextView num(Context c, CharSequence s, float sp, int color) { TextView t = text(c, s, sp, color, true); t.setTypeface(font(c, 2)); return t; }
    static ImageView icon(Context c, int res, int size, int back, float r) { ImageView v = new ImageView(c); int p = dp(c, size * 0.24f); v.setPadding(p, p, p, p); v.setImageResource(res); v.setBackground(round(c, back, r)); v.setLayoutParams(lp(dp(c, size), dp(c, size), 0)); return v; }
    /** Barre gagne / egalite / perdu avec les pourcentages dedans. */
    static LinearLayout bar(Context c, double won, double tied, double lost) {
        LinearLayout l = box(c, LinearLayout.HORIZONTAL); double[] v = {won, tied, lost}; int[] col = {GREEN, 0xFF6B7380, RED}; String[] w = {" % gagné", "", " % perdu"};
        for (int i = 0; i < 3; i++) { if (v[i] < 1) continue; TextView t = text(c, v[i] >= 24 && i != 1 ? Math.round(v[i]) + w[i] : "", 13, 0xFF12151A, true); t.setMaxLines(1); t.setGravity(Gravity.CENTER_VERTICAL | (i == 2 ? Gravity.RIGHT : Gravity.LEFT)); t.setPadding(dp(c, 8), 0, dp(c, 8), 0); t.setMinHeight(dp(c, 26)); t.setBackground(round(c, col[i], 7)); LinearLayout.LayoutParams p = lp(0, dp(c, 26), (float) v[i]); p.rightMargin = i < 2 ? dp(c, 2) : 0; l.addView(t, p); } return l;
    }
    static GradientDrawable round(Context c, int color, float r) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(c, r)); return d; }
    static GradientDrawable glass(Context c, float r) { GradientDrawable d = round(c, GLASS, r); d.setStroke(Math.max(1, dp(c, 1)), EDGE); return d; }
    static LinearLayout box(Context c, int orientation) { LinearLayout l = new LinearLayout(c); l.setOrientation(orientation); return l; }
    static LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }
    static LinearLayout.LayoutParams row(Context c, float top) { LinearLayout.LayoutParams p = lp(-1, -2, 0); p.topMargin = dp(c, top); return p; }
    static TextView button(Context c, String s, View.OnClickListener l, boolean main) {
        TextView t = text(c, s, 15, main ? 0xFF1D1503 : TXT, true); t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12)); t.setMinHeight(dp(c, 48));
        t.setBackground(round(c, main ? GOLD : HI, 14)); t.setOnClickListener(l); return t;
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(120);
    private static final Set<String> MISSING = Collections.synchronizedSet(new HashSet<String>());
    /** Certaines illustrations ont des bandes blanches sur les bords : on les coupe. */
    private static Bitmap trim(Bitmap b) { int w = b.getWidth(), h = b.getHeight(); int[] p = new int[w * h]; b.getPixels(p, 0, w, 0, 0, w, h); int[] r = Screen.bounds(p, w, h); return r[2] == w && r[3] == h ? b : Bitmap.createBitmap(b, r[0], r[1], r[2], r[3]); }
    static void art(final ImageView v, String cardId) {
        String b = Stats.base(cardId); final String id = b.endsWith("_G") ? b.substring(0, b.length() - 2) : b;
        v.setTag(id); Bitmap m = MEM.get(id);
        if (m != null) { v.setImageBitmap(m); return; }
        if (id.length() == 0 || !id.matches("[A-Za-z0-9_]+") || MISSING.contains(id)) return;
        final File f = new File(v.getContext().getCacheDir(), id + ".jpg");
        POOL.execute(new Runnable() { public void run() {
            try {
                if (!f.exists()) {
                    File t = new File(f.getPath() + "." + Thread.currentThread().getId()); InputStream in;
                    try { in = Stats.open("https://art.hearthstonejson.com/v1/256x/" + id + ".jpg"); }
                    catch (IOException e) { if (!String.valueOf(e.getMessage()).startsWith("HTTP 4")) throw e; in = Stats.open("https://art.hearthstonejson.com/v1/render/latest/frFR/256x/" + id + ".png"); }
                    OutputStream o = new FileOutputStream(t);
                    try { byte[] q = new byte[8192]; int n; while ((n = in.read(q)) > 0) o.write(q, 0, n); } finally { o.close(); in.close(); }
                    Stats.swap(t, f);
                }
                BitmapFactory.Options op = new BitmapFactory.Options(); op.inSampleSize = 2;
                final Bitmap raw = BitmapFactory.decodeFile(f.getPath(), op), x = raw == null ? null : trim(raw);
                if (x == null) { f.delete(); MISSING.add(id); return; }
                MEM.put(id, x);
                MAIN.post(new Runnable() { public void run() { if (id.equals(v.getTag())) v.setImageBitmap(x); } });
            } catch (FileNotFoundException e) { MISSING.add(id);
            } catch (IOException e) { if (String.valueOf(e.getMessage()).startsWith("HTTP 4")) MISSING.add(id);
            } catch (Throwable ignored) { }
        } });
    }
}
