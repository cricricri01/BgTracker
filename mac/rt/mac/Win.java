package mac;
import java.awt.*; import java.io.File; import java.lang.foreign.*; import java.lang.invoke.*; import java.util.*;
/** Ce que Java ne propose pas sous Windows. Chaque appel peut echouer sans gener le reste de l'appli. */
public class Win {
  public static final boolean ON = System.getProperty("os.name").startsWith("Windows"); public static volatile String state = "non essayé"; public static volatile File game;
  private static final Map<String, MethodHandle> H = new HashMap<>(); private static final AddressLayout P = ValueLayout.ADDRESS; private static final ValueLayout.OfInt I = ValueLayout.JAVA_INT; private static final ValueLayout.OfLong L = ValueLayout.JAVA_LONG; private static final MemorySegment NUL = MemorySegment.NULL;
  private static synchronized MethodHandle h(String dll, String f, MemoryLayout r, MemoryLayout... a) { MethodHandle m = H.get(f); if (m == null) H.put(f, m = Linker.nativeLinker().downcallHandle(SymbolLookup.libraryLookup(dll, Arena.global()).find(f).get(), FunctionDescriptor.of(r, a))); return m; }
  private static MemorySegment w(Arena a, String s) { MemorySegment m = a.allocate(2L * s.length() + 2, 2); for (int i = 0; i < s.length(); i++) m.set(ValueLayout.JAVA_CHAR, 2L * i, s.charAt(i)); return m; }

  /** Le jeu ou BG Tracker est-il devant ? Note au passage le dossier du jeu et la place de sa fenetre. Dans le doute, oui. */
  public static boolean front() {
    try (Arena a = Arena.ofConfined()) {
      MemorySegment w = (MemorySegment) h("user32", "GetForegroundWindow", P).invokeExact(); if (w.address() == 0) return true; MemorySegment p = a.allocate(8, 8); int t = (int) h("user32", "GetWindowThreadProcessId", I, P, P).invokeExact(w, p); int pid = p.get(I, 0); if (pid == ProcessHandle.current().pid()) { if (((long) h("user32", "GetWindowLongPtrW", L, P, I).invokeExact(w, -20) & 8) != 0) return true; /* un de nos panneaux, toujours au-dessus : on est encore dans le jeu */ was = false; state = "BG Tracker"; return false; }
      String exe = exe(a, pid); state = exe.length() == 0 ? "processus " + pid : exe; if (exe.length() == 0) return true; File f = new File(exe); if (!f.getName().equalsIgnoreCase("Hearthstone.exe")) return was = false; if (!was) { was = true; new android.os.Handler().postDelayed(new Runnable() { public void run() { android.view.Host.raiseAll(); } }, 400); } game = f.getParentFile(); place(a, w); return true;
    } catch (Throwable t) { state = "échec : " + t; return true; }
  }
  private static String exe(Arena a, int pid) throws Throwable {
    MemorySegment q = (MemorySegment) h("kernel32", "OpenProcess", P, I, I, I).invokeExact(0x1000, 0, pid); if (q.address() == 0) return ""; try { MemorySegment b = a.allocate(2048, 2), n = a.allocate(4, 4); n.set(I, 0, 1000); if ((int) h("kernel32", "QueryFullProcessImageNameW", I, P, I, P, P).invokeExact(q, 0, b, n) == 0) return ""; StringBuilder s = new StringBuilder(); for (int i = 0; i < n.get(I, 0); i++) s.append(b.get(ValueLayout.JAVA_CHAR, 2L * i)); return s.toString(); } finally { int z = (int) h("kernel32", "CloseHandle", I, P).invokeExact(q); }
  }
  private static boolean was; private static void place(Arena a, MemorySegment w) throws Throwable {
    if ((int) h("user32", "IsIconic", I, P).invokeExact(w) != 0) return; MemorySegment r = a.allocate(16, 4), o = a.allocate(8, 4); if ((int) h("user32", "GetClientRect", I, P, P).invokeExact(w, r) == 0 || (int) h("user32", "ClientToScreen", I, P, P).invokeExact(w, o) == 0) return;
    Rectangle g = logical(new Rectangle(o.get(I, 0), o.get(I, 4), r.get(I, 8), r.get(I, 12))); if (g.width < 480 || g.height < 320 || !Screen.set(g)) return; new android.os.Handler().post(new Runnable() { public void run() { Main.moved(); } });
  }
  /** Pixels de l'ecran vers unites Java : chaque ecran garde son origine et a sa propre echelle. */
  private static Rectangle logical(Rectangle p) {
    Rectangle best = p; long top = 0; for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) { GraphicsConfiguration c = d.getDefaultConfiguration(); Rectangle b = c.getBounds(); double k = c.getDefaultTransform().getScaleX(); Rectangle q = new Rectangle(b.x, b.y, (int) Math.round(b.width * k), (int) Math.round(b.height * k)).intersection(p); long s = q.isEmpty() ? 0 : (long) q.width * q.height; if (s <= top) continue; top = s; best = new Rectangle((int) Math.round(b.x + (p.x - b.x) / k), (int) Math.round(b.y + (p.y - b.y) / k), (int) Math.round(p.width / k), (int) Math.round(p.height / k)); } return best;
  }
  private static MemorySegment hwnd(Window w) throws Exception { Object acc = Class.forName("sun.awt.AWTAccessor").getMethod("getComponentAccessor").invoke(null); Object peer = Class.forName("sun.awt.AWTAccessor$ComponentAccessor").getMethod("getPeer", Component.class).invoke(acc, w); if (peer == null) return NUL; java.lang.reflect.Method m = Class.forName("sun.awt.windows.WComponentPeer").getMethod("getHWnd"); m.setAccessible(true); return MemorySegment.ofAddress((Long) m.invoke(peer)); }
  public static volatile String panels = "";
  /** Au-dessus du jeu ; les etiquettes laissent en plus passer les clics. */
  public static void raise(Window w, boolean through) {
    if (!ON) return; try { MemorySegment x = hwnd(w); if (x.address() == 0) return;
      if (through) { long s = (long) h("user32", "GetWindowLongPtrW", L, P, I).invokeExact(x, -20); if ((s & 0x20) == 0) { long z = (long) h("user32", "SetWindowLongPtrW", L, P, I, L).invokeExact(x, -20, s | 0x20); } }
      int z = (int) h("user32", "SetWindowPos", I, P, P, I, I, I, I, I).invokeExact(x, MemorySegment.ofAddress(-1), 0, 0, 0, 0, 0x13); panels = "ok";
    } catch (Throwable t) { panels = "échec : " + t; }
  }
  public static void focus(Window w) { if (!ON) return; try { MemorySegment x = hwnd(w); if (x.address() != 0) { int z = (int) h("user32", "SetForegroundWindow", I, P).invokeExact(x); } } catch (Throwable t) { panels = "échec : " + t; } }
  /** Ouvre un lien ou un programme comme un double-clic ; verb "runas" demande l'accord de l'administrateur. */
  public static boolean open(String verb, String what, String args) { try (Arena a = Arena.ofConfined()) { MemorySegment p = args == null ? NUL : w(a, args); MemorySegment r = (MemorySegment) h("shell32", "ShellExecuteW", P, P, P, P, P, P, I).invokeExact(NUL, w(a, verb), w(a, what), p, NUL, args == null ? 1 : 0); return r.address() > 32; } catch (Throwable t) { System.err.println("ouverture : " + t); return false; } }
  /** Dossier du jeu : celui du jeu lance, sinon celui note par l'installateur de Blizzard, sinon l'emplacement habituel. */
  private static File found; public static File dir() {
    if (game != null) return game; if (found != null) return found; String pf = System.getenv("ProgramFiles(x86)"); File f = new File(pf == null ? "C:\\Program Files (x86)" : pf, "Hearthstone"); if (new File(f, "Hearthstone.exe").isFile()) return found = f;
    try { Process p = new ProcessBuilder("reg", "query", "HKLM\\SOFTWARE\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\Hearthstone", "/v", "InstallLocation").redirectErrorStream(true).start(); p.getOutputStream().close(); String s = new String(p.getInputStream().readAllBytes(), System.getProperty("native.encoding", "UTF-8")); int i = s.indexOf("REG_SZ"); if (i > 0) { File g = new File(s.substring(i + 6).trim().split("[\r\n]")[0]); if (g.isDirectory()) return found = g; } } catch (Exception ignored) { } return found = f;
  }
  static File data() { String d = System.getenv("APPDATA"); return new File(d == null ? System.getProperty("user.home") : d, "BG Tracker"); }
}
