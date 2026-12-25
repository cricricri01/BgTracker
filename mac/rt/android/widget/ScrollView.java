package android.widget; import android.view.*;
public class ScrollView extends FrameLayout {
  private int full, cap = -1; private boolean fill; public ScrollView(android.content.Context c) { super(c); } public void setFillViewport(boolean b) { fill = b; } @Override protected void onMeasure(int w, int h) { cap = h; }
  @Override public void measure(int w, int wm, int h, int hm) { cap = -1; onMeasure(0, -1); int top = hm == -1 ? cap >= 0 ? cap : Integer.MAX_VALUE : cap >= 0 ? Math.min(cap, h) : h; int b = 0; for (View v : ch) { if (v.getVisibility() == 8) continue; kid(v, w - pl - pr, wm == -1 ? 0 : wm, 0, -1); b = v.mh; } full = b + pt + pb; mw = w; mh = hm == 1 ? h : Math.min(top, full); if (fill && full < mh) for (View v : ch) v.measure(v.mw, 1, mh - pt - pb, 1); sy = Math.max(0, Math.min(sy, full - mh)); }
  @Override public View scroller(int px, int py) { View v = super.scroller(px, py); return v != null ? v : getVisibility() == 0 && px >= 0 && py >= 0 && px < mw && py < mh && full > mh ? this : null; }
  @Override protected void self(java.awt.Graphics2D g) { super.self(g); if (full > mh + 1) { int h = Math.max(24, mh * mh / full), y = (int) ((long) (mh - h) * sy / Math.max(1, full - mh)); g.setColor(new java.awt.Color(255, 255, 255, 60)); g.fillRoundRect(mw - 5, y, 4, h, 4, 4); } }
}
