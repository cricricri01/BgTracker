package fr.perso.bgtracker;
import java.io.*; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*; import java.util.regex.*;
/** Acces aux journaux de Hearthstone sur Mac : de simples fichiers dans le dossier du jeu. */
class Hs {
  static volatile String lastError = ""; interface Sink { void line(String l); void file(String path); void idle(); void scene(String mode); void focus(boolean game); }
  static File dir() { String s = mac.Main.APP.getSharedPreferences("mac", 0).getString("dir", System.getProperty("bg.hs", "/Applications/Hearthstone")); return new File(s); } static void dir(String s) { mac.Main.APP.getSharedPreferences("mac", 0).edit().putString("dir", s).apply(); }
  static File conf() { return new File(System.getProperty("bg.conf", System.getProperty("user.home") + "/Library/Preferences/Blizzard/Hearthstone"), "log.config"); }
  static boolean granted() { return dir().isDirectory(); }
  private static String text(File f) { try { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); } catch (IOException e) { return ""; } } private static boolean has(String t, String s) { return Pattern.compile("(?m)^\\[" + s + "\\]").matcher(t).find(); }
  static String check() { String c = text(conf()); return (granted() ? "D\n" : "") + (has(c, "Power") && has(c, "LoadingScreen") ? "L\n" : "") + (text(new File(dir(), "client.config")).contains("FileSizeLimit") ? "S" : ""); }
  private static void add(File f, String s) throws IOException { if (s.length() == 0) return; f.getParentFile().mkdirs(); Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND); }
  /** N'ajoute que ce qui manque : ne remplace jamais un reglage existant. */
  static String prepare() throws IOException { if (!granted()) return "dossier du jeu introuvable"; String c = text(conf()); add(conf(), (has(c, "Power") ? "" : "\n[Power]\nLogLevel=1\nFilePrinting=true\nConsolePrinting=false\nScreenPrinting=false\nVerbose=true\n") + (has(c, "LoadingScreen") ? "" : "\n[LoadingScreen]\nLogLevel=1\nFilePrinting=true\nConsolePrinting=false\nScreenPrinting=false\n")); File k = new File(dir(), "client.config"); if (!text(k).contains("FileSizeLimit")) add(k, "\n[Log]\nFileSizeLimit.Int=-1\n"); return "OK"; }
  /** Du plus ancien au plus recent. */
  static List<File> logs(final String name) { List<File> l = new ArrayList<>(); File[] d = new File(dir(), "Logs").listFiles(); if (d != null) for (File x : d) { File f = x.isDirectory() ? new File(x, name) : x.getName().equals(name) ? x : null; if (f != null && f.isFile()) l.add(f); } final Map<File, Long> t = new HashMap<>(); for (File f : l) t.put(f, f.lastModified()); l.sort(new Comparator<File>() { public int compare(File a, File b) { return Long.compare(t.get(a), t.get(b)); } }); return l; }
  static void readAll(Sink s) throws Exception { for (File f : logs("Power.log")) { s.file(f.getPath()); try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) { String l; while ((l = r.readLine()) != null) s.line(l); } } s.idle(); }
  /** Fichiers du jeu, en lecture seule. Sur Mac le dossier contient aussi le jeu lui-meme : on ne liste que la racine et les journaux. */
  static final Scan.Source SCAN = new Scan.Source() {
    public String files() { StringBuilder b = new StringBuilder(); list(dir(), "", b, 0); return b.toString(); }
    private void list(File d, String at, StringBuilder b, int deep) { File[] l = d.listFiles(); if (l != null) for (File f : l) if (f.isFile()) b.append(f.length()).append(' ').append(at).append(f.getName()).append('\n'); else if (deep < 3 && (deep > 0 || f.getName().equals("Logs"))) list(f, at + f.getName() + "/", b, deep + 1); }
    public void read(String path, Scan.Lines to) throws Exception { if (path.contains("..")) throw new IOException("nom refusé"); try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(new File(dir(), path)), StandardCharsets.UTF_8))) { String l; while ((l = r.readLine()) != null && to.line(l)) { } } }
  };
  static class Reader extends Thread {
    private final Sink sink; private volatile boolean stop; private File cur; private long at; private final ByteArrayOutputStream line = new ByteArrayOutputStream(512); private String scene = "";
    Reader(android.content.Context c, Sink s) { super("journal"); setDaemon(true); sink = s; } void quit() { stop = true; interrupt(); }
    @Override public void run() { byte[] b = new byte[1 << 16]; int k = 0; while (!stop) { try { boolean more = step(b); if (more) continue; screen(); if (k++ % 5 == 0) sink.focus(front()); lastError = granted() ? "" : "Dossier de Hearthstone introuvable"; sink.idle(); } catch (Throwable t) { lastError = "lecture : " + t; } try { Thread.sleep(450); } catch (InterruptedException e) { } } }
    private boolean step(byte[] b) throws IOException { List<File> l = logs("Power.log"); if (l.isEmpty()) return false; File f = l.get(l.size() - 1); long n = f.length(); if (!f.equals(cur) || n < at) { cur = f; at = 0; line.reset(); sink.file(f.getPath()); } if (n <= at) return false;
      try (RandomAccessFile r = new RandomAccessFile(f, "r")) { r.seek(at); int k; while (!stop && at < n && (k = r.read(b, 0, (int) Math.min(b.length, n - at))) > 0) { at += k; int from = 0; for (int i = 0; i < k; i++) if (b[i] == '\n') { line.write(b, from, i - from); from = i + 1; String s = line.toString("UTF-8"); line.reset(); sink.line(s.endsWith("\r") ? s.substring(0, s.length() - 1) : s); } line.write(b, from, k - from); } } return !stop && f.length() > at; }
    private String seen = ""; private void screen() { List<File> l = logs("LoadingScreen.log"); if (l.isEmpty()) return; File f = l.get(l.size() - 1); String k = f + " " + f.length(); if (k.equals(seen)) return; seen = k; Matcher m = Pattern.compile("currMode=([A-Z_]+)").matcher(text(f)); String s = ""; while (m.find()) s = m.group(1); if (!s.equals(scene)) sink.scene(scene = s); }
  }
  static String out(String... c) { try { Process p = new ProcessBuilder(c).redirectErrorStream(true).start(); p.getOutputStream().close(); String s = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim(); p.waitFor(); return s; } catch (Exception e) { return ""; } }
  static volatile String front = "";
  /** Le jeu (ou notre propre fenetre) est-il au premier plan ? Dans le doute, oui. */
  static boolean front() { String a = out(System.getProperty("bg.lsapp", "/usr/bin/lsappinfo"), "front"); if (!a.startsWith("ASN:")) return true; String i = out(System.getProperty("bg.lsapp", "/usr/bin/lsappinfo"), "info", a); if (i.length() == 0) return true; return front(i, ProcessHandle.current().pid()); }
  static boolean front(String i, long me) { String n = i.split("\n")[0]; Matcher m = Pattern.compile("bundleID=\"([^\"]*)\"").matcher(i), p = Pattern.compile("\\bpid = (\\d+)").matcher(i); String b = m.find() ? m.group(1) : ""; front = n + " " + b; return (n + b).toLowerCase(Locale.ROOT).contains("hearthstone") || p.find() && Long.parseLong(p.group(1)) == me; }
}
