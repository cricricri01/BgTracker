package fr.perso.bgtracker;
import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO;
/** Bandes blanches : verifie sur des vignettes prises dans une vraie capture. */
public class TrimTest { public static void main(String[] a) throws Exception { BufferedImage i = ImageIO.read(new File("journaux/image.jpg")); int[] xs = {55, 257, 460, 663, 866, 1069, 1272}; BufferedImage o = new BufferedImage(1290, 160, 1);
 for (int k = 0; k < 7; k++) { int w = 183, h = 122, x = xs[k] + 1, y = 335; int[] p = i.getRGB(x, y, w, h, null, 0, w); int[] r = Screen.bounds(p, w, h); System.out.println(k + " " + java.util.Arrays.toString(r)); o.getGraphics().drawImage(i.getSubimage(x + r[0], y + r[1], r[2], r[3]), k * 184, 0, 180, 160, null); } ImageIO.write(o, "png", new File("/tmp/trim.png")); } }
