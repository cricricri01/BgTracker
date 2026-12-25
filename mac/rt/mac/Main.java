package mac;
import android.app.*; import android.content.*; import fr.perso.bgtracker.*; import java.awt.*; import java.awt.event.*; import java.io.*; import java.nio.file.*;
public class Main {
  public static android.app.Application APP; private static Activity home; private static OverlayService over; private static TrayIcon tray;
  public static void main(String[] a) throws Exception {
    System.setProperty("apple.awt.application.name", "BG Tracker"); System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua"); System.setProperty("apple.laf.useScreenMenuBar", "true"); APP = new App(); APP.onCreate();
    EventQueue.invokeLater(new Runnable() { public void run() { desk(); show(); } });
  }
  private static void desk() {
    try { Desktop d = Desktop.getDesktop(); if (d.isSupported(Desktop.Action.APP_EVENT_REOPENED)) d.addAppEventListener(new java.awt.desktop.AppReopenedListener() { public void appReopened(java.awt.desktop.AppReopenedEvent e) { show(); } }); if (d.isSupported(Desktop.Action.APP_QUIT_HANDLER)) d.setQuitHandler(new java.awt.desktop.QuitHandler() { public void handleQuitRequestWith(java.awt.desktop.QuitEvent e, java.awt.desktop.QuitResponse r) { quit(); } }); } catch (Throwable t) { System.err.println("evenements : " + t); }
    try { if (!SystemTray.isSupported()) return; int z = 44; java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(z, z, 2); Graphics2D g = i.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.scale(z / 24.0, z / 24.0); Icons.draw(g, R.drawable.ic_stat); g.dispose(); tray = new TrayIcon(i, "BG Tracker"); tray.setImageAutoSize(true); PopupMenu m = new PopupMenu();
      item(m, "Ouvrir BG Tracker", new Runnable() { public void run() { show(); } }); item(m, "Démarrer ou arrêter le tracker", new Runnable() { public void run() { service(new Intent(APP, OverlayService.class), over == null); show(); } }); item(m, "Quitter", new Runnable() { public void run() { quit(); } }); tray.setPopupMenu(m); SystemTray.getSystemTray().add(tray); } catch (Throwable t) { System.err.println("barre des menus : " + t); }
  }
  private static void item(PopupMenu m, String s, final Runnable r) { MenuItem i = new MenuItem(s); i.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { new android.os.Handler().post(r); } }); m.add(i); }
  static void show() { if (home == null) { home = new MainActivity(); home.launch(new Intent(APP, MainActivity.class), new Dimension(720, 860), true); } else home.front(); front(); }
  private static void front() { try { Desktop.getDesktop().requestForeground(true); } catch (Throwable ignored) { } }
  /** Ouvre l'installateur de macOS puis quitte : l'appli va etre remplacee. */
  public static void install(File f) { try { new ProcessBuilder(System.getProperty("bg.open", "/usr/bin/open"), f.getPath()).start(); } catch (IOException e) { throw new RuntimeException(e); } new android.os.Handler().postDelayed(new Runnable() { public void run() { quit(); } }, 2500); }
  static void quit() { new File(APP.getFilesDir(), "cocoa.essai").delete(); if (over != null) stop(over); System.exit(0); }
  public static boolean closing(Activity a) { if (a != home) return false; if (over == null) quit(); a.hide(); return true; }
  public static void closed(Activity a) { if (a == home) { home = null; if (over == null) quit(); } else if (home != null && home.window().isVisible()) home.front(); }
  public static void open(Context c, Intent i) {
    if (Intent.ACTION_VIEW.equals(i.action)) { try { new ProcessBuilder(System.getProperty("bg.open", "/usr/bin/open"), i.data.toString()).start(); } catch (IOException e) { throw new RuntimeException(e); } return; }
    if ("chooser".equals(i.action)) { i = i.inner; Object t = i.x.get(Intent.EXTRA_TEXT); if (t != null) { ((ClipboardManager) APP.getSystemService("clip")).setPrimaryClip(ClipData.newPlainText("", "" + t)); android.widget.Toast.makeText(APP, "Texte copié", 0).show(); } if (i.x.containsKey(Intent.EXTRA_STREAM)) save(); return; }
    try { Class<?> k = i.to; if (k == MainActivity.class) { show(); return; } Activity a = (Activity) k.getDeclaredConstructor().newInstance(); a.launch(i, k == SyncActivity.class ? new Dimension(720, 760) : new Dimension(1180, 780), false); front(); } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
  }
  private static void save() { FileDialog d = new FileDialog((Frame) null, "Enregistrer mes parties", FileDialog.SAVE); d.setFile(ShareProvider.NAME); d.setVisible(true); if (d.getFile() == null) return; String m = "Fichier enregistré"; try { Files.copy(ShareProvider.file(APP).toPath(), Paths.get(d.getDirectory(), d.getFile()), StandardCopyOption.REPLACE_EXISTING); } catch (IOException e) { m = "Enregistrement impossible"; } android.widget.Toast.makeText(APP, m, 0).show(); }
  public static void service(Intent i, boolean on) { if (i.to != OverlayService.class) return; if (!on) { if (over != null) stop(over); return; } if (over == null) { over = new OverlayService(); Cocoa.accessory = true; over.onCreate(); } if (over != null) over.onStartCommand(i, 0, 1); }
  public static void stop(Service s) { if (over != s) return; over = null; Cocoa.accessory = false; s.onDestroy(); Cocoa.floatAll(); }
}
