package mac;
import java.awt.*;
/** Zone du jeu : tout l'ecran, ou sous Windows la fenetre du jeu quand elle est plus petite ou sur un autre ecran. Les panneaux se placent par rapport a elle. */
public class Screen {
  private static volatile Rectangle game;
  public static Rectangle area() { Rectangle g = game; if (g != null) return g; Dimension s = Toolkit.getDefaultToolkit().getScreenSize(); return new Rectangle(0, 0, s.width, s.height); }
  /** Vrai si la zone a change. */
  static boolean set(Rectangle r) { if (r.equals(area())) return false; game = r; return true; }
}
