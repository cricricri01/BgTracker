package android.view;
import android.graphics.drawable.*; import java.awt.*; import java.util.*;
/** Base de l'affichage Mac : memes methodes que sur Android, dessin par Java2D. Tout se passe sur le fil d'affichage. */
public class View {
  public static class MeasureSpec { public static final int AT_MOST = 1 << 31, EXACTLY = 1 << 30, UNSPECIFIED = 0; public static int makeMeasureSpec(int a, int b) { return a; } }
  public static final int VISIBLE = 0, GONE = 8, INVISIBLE = 4, SYSTEM_UI_FLAG_IMMERSIVE_STICKY = 4096, SYSTEM_UI_FLAG_FULLSCREEN = 4, SYSTEM_UI_FLAG_HIDE_NAVIGATION = 2, SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN = 1024, SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION = 512;
  public interface OnClickListener { void onClick(View v); } public interface OnTouchListener { boolean onTouch(View v, MotionEvent e); }
  public static boolean DIRTY; protected static void dirty() { DIRTY = true; }
  protected final android.content.Context cx; public int pl, pt, pr, pb, minW, minH, mw, mh, x, y, sx, sy; public ViewGroup.LayoutParams lp; public ViewGroup parent; public Host host; public Drawable bg; int bc; public float al = 1; int vis; Object tag; public OnClickListener click; public OnTouchListener touch; public String desc = ""; protected boolean clip;
  public View(android.content.Context c) { cx = c; }
  public android.content.Context getContext() { return cx; } public void setPadding(int a, int b, int c, int d) { pl = a; pt = b; pr = c; pb = d; dirty(); } public void setBackground(Drawable d) { bg = d; dirty(); } public void setBackgroundColor(int c) { bc = c; dirty(); } public void setMinimumHeight(int h) { minH = h; dirty(); } public void setMinimumWidth(int w) { minW = w; dirty(); }
  public void setLayoutParams(ViewGroup.LayoutParams p) { lp = p; dirty(); } public ViewGroup.LayoutParams getLayoutParams() { return lp; } public void setOnClickListener(OnClickListener l) { click = l; } public void setOnTouchListener(OnTouchListener l) { touch = l; } public void setAlpha(float a) { al = a; dirty(); } public void setVisibility(int v) { if (vis != v) { vis = v; dirty(); } } public int getVisibility() { return vis; }
  public void setTag(Object o) { tag = o; } public Object getTag() { return tag; } public void setContentDescription(CharSequence s) { desc = "" + s; } public void setFitsSystemWindows(boolean b) { } public void setSystemUiVisibility(int f) { } public WindowInsets onApplyWindowInsets(WindowInsets i) { return i; } public void setHorizontalScrollBarEnabled(boolean b) { } public void setClipToOutline(boolean b) { clip = b; }
  public void scrollTo(int a, int b) { sx = Math.max(0, a); sy = Math.max(0, b); dirty(); } public final int getScrollX() { return sx; } public boolean post(Runnable r) { return new android.os.Handler().post(r); } public void invalidate() { dirty(); } public final int getWidth() { return mw; } public final int getHeight() { return mh; }
  public void getLocationOnScreen(int[] a) { int px = 0, py = 0; View v = this; while (true) { px += v.x; py += v.y; if (v.parent == null) break; v = v.parent; } if (v.host != null) { px += v.host.left(); py += v.host.top(); } a[0] = px; a[1] = py; }
  protected void onDraw(android.graphics.Canvas c) { } protected void onMeasure(int a, int b) { } protected void setMeasuredDimension(int a, int b) { }
  /** mode : -1 libre, 0 au plus, 1 exact */
  public void measure(int w, int wm, int h, int hm) { content(w, wm, h, hm); mw = wm == 1 ? w : wm == 0 ? Math.min(w, Math.max(minW, mw)) : Math.max(minW, mw); mh = hm == 1 ? h : hm == 0 ? Math.min(h, Math.max(minH, mh)) : Math.max(minH, mh); }
  protected void content(int w, int wm, int h, int hm) { mw = pl + pr; mh = pt + pb; } public void layout() { }
  public void paint(Graphics2D g) { if (vis != 0 || mw <= 0 || mh <= 0) return; Graphics2D q = (Graphics2D) g.create(x, y, mw, mh); if (al < 1) q.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, al * alpha(q))); if (bc != 0) { q.setColor(new Color(bc, true)); q.fillRect(0, 0, mw, mh); } if (bg != null) bg.paint(q, mw, mh); self(q); onDraw(new android.graphics.Canvas(q)); q.dispose(); }
  private static float alpha(Graphics2D g) { return g.getComposite() instanceof AlphaComposite ? ((AlphaComposite) g.getComposite()).getAlpha() : 1; }
  protected void self(Graphics2D g) { }
  /** La vue touchable la plus profonde sous ce point (coordonnees locales). */
  public View at(int px, int py) { return vis == 0 && px >= 0 && py >= 0 && px < mw && py < mh && (click != null || touch != null) ? this : null; }
  public View scroller(int px, int py) { return null; }
}
