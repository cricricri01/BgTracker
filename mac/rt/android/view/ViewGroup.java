package android.view;
import java.util.*;
public abstract class ViewGroup extends View {
  public static class LayoutParams { public int width, height; public static final int MATCH_PARENT = -1, WRAP_CONTENT = -2; public LayoutParams(int w, int h) { width = w; height = h; } }
  public static class MarginLayoutParams extends LayoutParams { public int leftMargin, topMargin, rightMargin, bottomMargin; public MarginLayoutParams(int w, int h) { super(w, h); } }
  public final List<View> ch = new ArrayList<>(); public ViewGroup(android.content.Context c) { super(c); } protected abstract LayoutParams def(); protected abstract void place();
  public void addView(View v) { addView(v, -1, v.lp instanceof MarginLayoutParams ? v.lp : v.lp != null ? new android.widget.FrameLayout.LayoutParams(v.lp.width, v.lp.height) : def()); } public void addView(View v, LayoutParams p) { addView(v, -1, p); } public void addView(View v, int i, LayoutParams p) { if (v.parent != null) throw new IllegalStateException("deja place"); v.lp = p; v.parent = this; if (i < 0) ch.add(v); else ch.add(i, v); dirty(); }
  public void removeView(View v) { if (ch.remove(v)) v.parent = null; dirty(); } public void removeAllViews() { for (View v : ch) v.parent = null; ch.clear(); dirty(); } public int getChildCount() { return ch.size(); } public View getChildAt(int i) { return ch.get(i); }
  private static final MarginLayoutParams ZERO = new MarginLayoutParams(0, 0); protected static MarginLayoutParams m(View v) { return v.lp instanceof MarginLayoutParams ? (MarginLayoutParams) v.lp : ZERO; }
  protected static void kid(View v, int w, int wm, int h, int hm) { int lw = v.lp.width, lh = v.lp.height, a, am, b, bm; if (lw >= 0) { a = lw; am = 1; } else if (lw == -1 && wm == 1) { a = w; am = 1; } else { a = w; am = wm == -1 ? -1 : 0; } if (lh >= 0) { b = lh; bm = 1; } else if (lh == -1 && hm == 1) { b = h; bm = 1; } else { b = h; bm = hm == -1 ? -1 : 0; } v.measure(Math.max(0, a), am, Math.max(0, b), bm); }
  @Override protected void self(java.awt.Graphics2D g) { for (View v : ch) v.paint(g); } @Override public void layout() { place(); for (View v : ch) v.layout(); }
  @Override public View at(int px, int py) { if (vis != 0 || px < 0 || py < 0 || px >= mw || py >= mh) return null; for (int i = ch.size() - 1; i >= 0; i--) { View v = ch.get(i), r = v.at(px - v.x, py - v.y); if (r != null) return r; } return super.at(px, py); }
  @Override public View scroller(int px, int py) { if (vis != 0 || px < 0 || py < 0 || px >= mw || py >= mh) return null; for (int i = ch.size() - 1; i >= 0; i--) { View v = ch.get(i), r = v.scroller(px - v.x, py - v.y); if (r != null) return r; } return null; }
}
