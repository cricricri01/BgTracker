package android.content;
import java.io.*;
public abstract class Context {
  public static final String NSD_SERVICE = "nsd", WINDOW_SERVICE = "window", NOTIFICATION_SERVICE = "n", CLIPBOARD_SERVICE = "clip"; private static final android.content.res.AssetManager A = new android.content.res.AssetManager(); private static final android.view.WindowManager W = new android.view.WindowManager(); private static final android.net.nsd.NsdManager N = new android.net.nsd.NsdManager();
  static File home() { return new File(System.getProperty("bg.home", System.getProperty("user.home") + "/Library/Application Support/BG Tracker")); } private static File dir(String n) { File f = new File(home(), n); f.mkdirs(); return f; }
  public File getFilesDir() { return dir("files"); } public File getCacheDir() { return dir("cache"); } public android.content.res.AssetManager getAssets() { return A; } public android.content.res.Resources getResources() { return new android.content.res.Resources(null); } public Context getApplicationContext() { return mac.Main.APP; } public String getPackageName() { return "fr.perso.bgtracker"; } public ContentResolver getContentResolver() { return new ContentResolver(); }
  public Object getSystemService(String s) { return s.equals(WINDOW_SERVICE) ? W : s.equals(NSD_SERVICE) ? N : s.equals(CLIPBOARD_SERVICE) ? new ClipboardManager() : null; } public SharedPreferences getSharedPreferences(String n, int m) { return SharedPreferences.get(new File(dir("prefs"), n + ".json")); }
  public void startActivity(Intent i) { mac.Main.open(this, i); } public ComponentName startService(Intent i) { mac.Main.service(i, true); return null; } public boolean stopService(Intent i) { mac.Main.service(i, false); return true; }
}
