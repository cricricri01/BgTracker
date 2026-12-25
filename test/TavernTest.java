package fr.perso.bgtracker;
import java.awt.*; import java.awt.geom.*; import java.awt.image.*; import java.nio.file.*; import java.util.*;
public class TavernTest { public static void main(String[] a) throws Exception {
  final String H = "TB_BaconShop_HERO_56_SKIN_A";
  for (String f : a) { Tavern.parse(new String(Files.readAllBytes(Paths.get(f)), "UTF-8")); System.out.println(f + " cas=" + Tavern.cells.size() + " " + Tavern.curve(H));
    for (int[] q : new int[][]{{2, 1, 38, 0}, {4, 2, 35, 2}, {5, 2, 30, 2}, {6, 3, 24, 4}, {7, 3, 20, -1}, {9, 6, 20, 8}}) { Tavern.Advice r = Tavern.advise(H, q[0], q[1], q[2], q[3]); System.out.println(" tour " + q[0] + " taverne " + q[1] + " : " + (r == null ? "rien" : String.format("%.0f %% heros=%b %s %.2f", r.percent, r.heroData, r.verdict, r.delta))); } }
  Tavern.parse(new String(Files.readAllBytes(Paths.get(a[0])), "UTF-8")); double[] m = Tavern.rates(Tavern.heroes.get(Stats.base(H)), 2, 34), all = Tavern.rates(Tavern.all, 2, 34); System.out.println(Arrays.toString(m));
  float d = 2f; int w = (int) (412 * d), h = (int) (180 * d); BufferedImage im = new BufferedImage(w, h, 1); final Graphics2D g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(new Color(0x141A26)); g.fillRect(0, 0, w, h);
  TavernChart.paint(new TavernChart.Pen() {
    public void bar(float l, float t, float r, float b, float o, int c) { g.setColor(new Color(c, true)); o = Math.min(o, b - t); g.fill(new RoundRectangle2D.Float(l, t, r - l, b - t, 2 * o, 2 * o)); g.fill(new Rectangle2D.Float(l, t + o, r - l, b - t - o)); }
    public void line(float x, float y, float u, float v, float k, int c) { g.setColor(new Color(c, true)); g.setStroke(new BasicStroke(k)); g.draw(new Line2D.Float(x, y, u, v)); }
    public void text(String s, float x, float y, float z, int c, boolean b, int al) { g.setColor(new Color(c, true)); g.setFont(new Font("SansSerif", b ? 1 : 0, 1).deriveFont(z)); int q = g.getFontMetrics().stringWidth(s); g.drawString(s, al == 0 ? x - q / 2f : x - q, y); }
  }, w, h, d, m, all, 5, 7); javax.imageio.ImageIO.write(im, "png", new java.io.File("/tmp/chart.png")); } }
