package android.view;
import java.awt.*; import javax.swing.*;
public class WindowManager {
  public static class LayoutParams extends ViewGroup.LayoutParams { public static final int TYPE_PHONE = 2002, FLAG_NOT_FOCUSABLE = 8, FLAG_NOT_TOUCHABLE = 16, FLAG_LAYOUT_IN_SCREEN = 256, FLAG_LAYOUT_NO_LIMITS = 512, FLAG_KEEP_SCREEN_ON = 128, FLAG_NOT_TOUCH_MODAL = 32; public int x, y, gravity = 51, flags, type; public float alpha = 1; public LayoutParams(int w, int h, int t, int f, int p) { super(w, h); type = t; flags = f; } }
  public static class Display { public int getRotation() { return 1; } public void getRealMetrics(android.util.DisplayMetrics m) { Dimension s = Toolkit.getDefaultToolkit().getScreenSize(); m.widthPixels = s.width; m.heightPixels = s.height; } }
  public Display getDefaultDisplay() { return new Display(); }
  public void addView(View v, LayoutParams p) { if (v.host != null) throw new IllegalStateException("deja affichee"); JWindow w = new JWindow(); w.setName("bandeau"); w.setAlwaysOnTop(true); w.setFocusableWindowState(false); w.setType(java.awt.Window.Type.POPUP); w.setBackground(new Color(0, 0, 0, 0)); w.getRootPane().putClientProperty("Window.shadow", false); Host h = new Host(v, w); h.lp = p; w.setContentPane(h); h.refresh(); }
  public void updateViewLayout(View v, LayoutParams p) { if (v.host == null) throw new IllegalArgumentException("pas affichee"); v.host.lp = p; v.host.refresh(); }
  public void removeView(View v) { if (v.host != null) v.host.close(); }
}
