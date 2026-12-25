package android.widget; import android.view.*;
public class HorizontalScrollView extends FrameLayout {
  private int full; public HorizontalScrollView(android.content.Context c) { super(c); }
  @Override public void measure(int w, int wm, int h, int hm) { int a = 0, b = 0; for (View v : ch) { kid(v, 0, -1, h, hm == 1 ? 0 : hm); a = v.mw; b = Math.max(b, v.mh); } full = a + pl + pr; mw = wm == 1 ? w : Math.min(w, full); mh = hm == 1 ? h : b + pt + pb; sx = Math.max(0, Math.min(sx, full - mw)); }
  @Override public View scroller(int px, int py) { return full > mw && px >= 0 && py >= 0 && px < mw && py < mh ? this : null; }
}
