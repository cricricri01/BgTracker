package android.widget;
import android.graphics.Bitmap; import android.graphics.drawable.GradientDrawable; import java.awt.*; import java.awt.geom.*;
public class ImageView extends android.view.View {
  public enum ScaleType { CENTER_CROP, FIT_CENTER } Bitmap b; int res; public ImageView(android.content.Context c) { super(c); } public void setScaleType(ScaleType s) { } public void setImageBitmap(Bitmap x) { b = x; dirty(); } public void setImageResource(int i) { res = i; dirty(); }
  @Override protected void content(int w, int wm, int h, int hm) { mw = pl + pr + (res != 0 ? 24 : 0); mh = pt + pb + (res != 0 ? 24 : 0); }
  @Override protected void self(Graphics2D g) {
    if (b != null) { int r = clip && bg instanceof GradientDrawable ? Math.round(((GradientDrawable) bg).r) : 0; double k = Math.max(mw / (double) b.i.getWidth(), mh / (double) b.i.getHeight()); int w = (int) Math.ceil(mw / k), h = (int) Math.ceil(mh / k), x = Math.max(0, (b.i.getWidth() - w) / 2), y = Math.max(0, (b.i.getHeight() - h) / 2); java.awt.image.BufferedImage q = b.i.getSubimage(x, y, Math.min(w, b.i.getWidth() - x), Math.min(h, b.i.getHeight() - y)); TexturePaint p = new TexturePaint(q, new Rectangle2D.Double(0, 0, mw, mh)); g.setPaint(p); g.fill(new RoundRectangle2D.Double(0, 0, mw, mh, 2 * r, 2 * r)); return; }
    if (res == 0) return; double s = Math.min(mw - pl - pr, mh - pt - pb) / 24.0; if (s <= 0) return; g.translate(pl + (mw - pl - pr - 24 * s) / 2, pt + (mh - pt - pb - 24 * s) / 2); g.scale(s, s); fr.perso.bgtracker.Icons.draw(g, res);
  }
}
