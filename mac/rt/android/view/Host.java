package android.view;
import java.awt.*; import java.awt.event.*; import java.util.*; import java.util.List; import javax.swing.*;
/** Une vraie fenetre qui affiche un arbre de vues : panneau flottant (JWindow) ou ecran (JFrame). */
public class Host extends JComponent {
  public static final List<Host> ALL = new ArrayList<>(); public final View root; public final java.awt.Window win; public WindowManager.LayoutParams lp; public Runnable resized;
  private View down, scroll; private Point start; private int sy0, sx0; private boolean moved;
  public Host(View v, java.awt.Window w) {
    root = v; win = w; v.host = this; setOpaque(false); ALL.add(this);
    MouseAdapter m = new MouseAdapter() {
      public void mousePressed(MouseEvent e) { down = root.at(e.getX(), e.getY()); scroll = root.scroller(e.getX(), e.getY()); start = e.getLocationOnScreen(); moved = false; if (scroll != null) { sy0 = scroll.sy; sx0 = scroll.sx; } if (down != null && down.touch != null) send(0, e); done(); }
      public void mouseDragged(MouseEvent e) { Point p = e.getLocationOnScreen(); if (start == null) return; if (p.distance(start) > 7) moved = true; if (down != null && down.touch != null) send(2, e); else if (moved && scroll != null) { if (scroll instanceof android.widget.HorizontalScrollView) scroll.scrollTo(sx0 + start.x - p.x, 0); else scroll.scrollTo(0, sy0 + start.y - p.y); } done(); }
      public void mouseReleased(MouseEvent e) { View d = down; down = null; if (d != null) { if (d.touch != null) { down = d; send(1, e); down = null; } else if (!moved && d.click != null) d.click.onClick(d); } start = null; done(); }
      public void mouseWheelMoved(MouseWheelEvent e) { View s = root.scroller(e.getX(), e.getY()); if (s == null) return; double k = e.getPreciseWheelRotation() * 14; if (s instanceof android.widget.HorizontalScrollView) s.scrollTo((int) Math.round(s.sx + k), 0); else s.scrollTo(0, (int) Math.round(s.sy + k)); done(); }
      public void mouseMoved(MouseEvent e) { setCursor(Cursor.getPredefinedCursor(root.at(e.getX(), e.getY()) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR)); }
    };
    addMouseListener(m); addMouseMotionListener(m); addMouseWheelListener(m);
  }
  private void send(int a, MouseEvent e) { int[] at = new int[2]; Point p = e.getLocationOnScreen(); down.getLocationOnScreen(at); down.touch.onTouch(down, new MotionEvent(a, p.x - ox() - at[0], p.y - oy() - at[1], p.x - ox(), p.y - oy())); }
  /** Origine de la zone du jeu, pour les panneaux flottants. */
  private int ox() { return lp == null ? 0 : mac.Screen.area().x; } private int oy() { return lp == null ? 0 : mac.Screen.area().y; }
  int left() { try { return getLocationOnScreen().x - ox(); } catch (Throwable t) { return win.getX() - ox(); } } int top() { try { return getLocationOnScreen().y - oy(); } catch (Throwable t) { return win.getY() - oy(); } }
  /** Recalcule tailles et positions, puis redessine. */
  public void refresh() {
    if (lp == null) { int w = getWidth(), h = getHeight(); if (w <= 0 || h <= 0) return; root.measure(w, 1, h, 1); root.x = root.y = 0; root.layout(); repaint(); return; }
    if (root.getVisibility() != 0) { if (win.isVisible()) win.setVisible(false); return; }
    Dimension s = mac.Screen.area().getSize(); root.lp = root.lp == null ? new ViewGroup.LayoutParams(lp.width, lp.height) : root.lp; root.measure(lp.width >= 0 ? lp.width : s.width, lp.width >= 0 ? 1 : lp.width == -1 ? 1 : 0, lp.height >= 0 ? lp.height : s.height, lp.height >= 0 ? 1 : 0); root.x = root.y = 0; root.layout();
    boolean mid = (lp.gravity & 7) == 1, vm = (lp.gravity & 112) == 16; Rectangle r = new Rectangle(mid ? (s.width - root.mw) / 2 + lp.x : (lp.gravity & 7) == 5 ? s.width - root.mw - lp.x : lp.x, vm ? (s.height - root.mh) / 2 + lp.y : lp.y, Math.max(1, root.mw), Math.max(1, root.mh)); r.translate(ox(), oy()); if (!r.equals(win.getBounds())) win.setBounds(r); if (!win.isVisible()) { win.setVisible(true); mac.Cocoa.floatAll(); mac.Win.raise(win, (lp.flags & 16) != 0); } repaint();
  }
  /** Le jeu vient de repasser devant. */
  public static void raiseAll() { for (Host h : new ArrayList<>(ALL)) if (h.lp != null && h.win.isVisible()) mac.Win.raise(h.win, (h.lp.flags & 16) != 0); }
  public static void done() { if (!View.DIRTY) return; View.DIRTY = false; for (Host h : new ArrayList<>(ALL)) try { h.refresh(); } catch (Throwable t) { t.printStackTrace(); } View.DIRTY = false; }
  @Override public void doLayout() { if (lp == null) { if (resized != null) resized.run(); refresh(); } }
  @Override protected void paintComponent(Graphics g0) { Graphics2D g = (Graphics2D) g0; g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE); if (lp != null && lp.alpha < 1) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, lp.alpha)); root.paint(g); }
  public void close() { ALL.remove(this); root.host = null; win.dispose(); }
}
