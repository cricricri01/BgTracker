package fr.perso.bgtracker;

import android.content.pm.PackageManager;
import java.io.*;
import rikka.shizuku.Shizuku;

/** Acces au dossier de Hearthstone, par la connexion integree (Direct) ou par Shizuku. */
class Hs {
    static final String PKG = "com.blizzard.wtcg.hearthstone";
    static final String DIR = "/sdcard/Android/data/" + PKG + "/files";
    static volatile String lastError = "";

    interface Sink { void line(String l); void file(String path); void idle(); void scene(String mode); void focus(boolean game); }

    /** Commande lancee avec les droits du debogage. */
    static class Cmd { final InputStream in; private final Process p; Cmd(InputStream i, Process q) { in = i; p = q; } void close() { try { in.close(); } catch (Throwable ignored) { } try { if (p != null) p.destroy(); } catch (Throwable ignored) { } } }
    static Cmd open(String cmd) throws Exception { Adb.Link l = Direct.link; if (l != null && l.alive) return new Cmd(l.open("exec:" + cmd), null); Process p = Shizuku.newProcess(new String[]{"sh", "-c", cmd}, null, null); return new Cmd(p.getInputStream(), p); }
    static boolean shizuku() { try { return Shizuku.pingBinder() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; } catch (Throwable t) { return false; } }
    static boolean running() { try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; } }
    static boolean granted() {
        return Direct.on() || shizuku();
    }
    static String run(String cmd) throws Exception {
        Cmd p = open(cmd + " 2>&1");
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
            InputStream in = p.in;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8").trim();
        } finally { p.close(); }
    }
    /** D = dossier du jeu, L = journal active, S = limite de taille levee. */
    static String check() throws Exception {
        return run("{ cd " + DIR + " && echo D; grep -q '^\\[Power\\]' log.config && grep -q '^\\[LoadingScreen\\]' log.config && echo L; grep -q 'FileSizeLimit' client.config && echo S; } 2>/dev/null; true");
    }
    /** N'ajoute que ce qui manque : ne remplace jamais un reglage existant. */
    static String prepare() throws Exception {
        return run("{ cd " + DIR + " || exit 1; "
                + "grep -q '^\\[Power\\]' log.config || printf '\\n[Power]\\nLogLevel=1\\nFilePrinting=true\\nConsolePrinting=false\\nScreenPrinting=false\\nVerbose=true\\n' >> log.config; "
                + "grep -q '^\\[LoadingScreen\\]' log.config || printf '\\n[LoadingScreen]\\nLogLevel=1\\nFilePrinting=true\\nConsolePrinting=false\\nScreenPrinting=false\\n' >> log.config; "
                + "grep -q 'FileSizeLimit' client.config || printf '\\n[Log]\\nFileSizeLimit.Int=-1\\n' >> client.config; echo OK; }");
    }

    /** Relit tous les journaux encore presents, du plus ancien au plus recent. */
    static void readAll(Sink sink) throws Exception {
        for (String f : run("ls -tr " + DIR + "/Logs/*/Power.log 2>/dev/null").split("\\s+")) {
            if (!f.endsWith("/Power.log")) continue; sink.file(f); Cmd p = open("cat '" + f + "'");
            try { BufferedReader r = new BufferedReader(new InputStreamReader(p.in, "UTF-8")); String l; while ((l = r.readLine()) != null) sink.line(l); } finally { p.close(); }
        }
        sink.idle();
    }
    /** Fichiers du jeu, en lecture seule, pour le balayage des reglages. */
    static final Scan.Source SCAN = new Scan.Source() {
        public String files() throws Exception { return run("cd " + DIR + " && find . -maxdepth 5 -type f -exec stat -c '%s %n' {} + 2>/dev/null | head -n 4000"); }
        public void read(String path, Scan.Lines to) throws Exception { if (path.indexOf('\'') >= 0 || path.contains("..")) throw new IOException("nom refusé"); Cmd p = open("cat '" + DIR + "/" + path + "'"); try { BufferedReader r = new BufferedReader(new InputStreamReader(p.in, "UTF-8")); String l; while ((l = r.readLine()) != null && to.line(l)) { } } finally { p.close(); } }
    };
    static final String TAIL = "D=" + DIR + "/Logs\nc=; o=0; k=0; z=\nwhile :; do\n"
            + "n=$(ls -t $D/*/Power.log 2>/dev/null | head -n 1)\n"
            + "if [ -n \"$n\" ]; then\ns=$(stat -c %s \"$n\"); s=${s:-0}\n"
            + "if [ \"$n\" != \"$c\" ] || [ \"$s\" -lt \"$o\" ]; then c=$n; o=0; printf '\\001F%s\\n' \"$n\"; fi\n"
            + "if [ \"$s\" -gt \"$o\" ]; then tail -c +$((o+1)) \"$c\" | head -c $((s-o)); o=$s; fi\nfi\n"
            // ecran courant du jeu (accueil, champs de bataille, partie), relu seulement quand son journal change
            + "m=$(ls -t $D/*/LoadingScreen.log 2>/dev/null | head -n 1)\n"
            + "if [ -n \"$m\" ]; then\nq=\"$m $(stat -c %s \"$m\")\"\n"
            + "if [ \"$q\" != \"$z\" ]; then z=$q; printf '\\001S%s\\n' \"$(grep -o 'currMode=[A-Z_]*' \"$m\" | tail -n 1)\"; fi\nfi\n"
            // Hearthstone est-il au premier plan ? (toutes les 3 secondes)
            + "if [ $((k%6)) -eq 0 ]; then\na=$(dumpsys activity activities 2>/dev/null | grep -m 1 -i 'ResumedActivity')\n"
            + "case \"$a\" in *" + PKG + "*|'') printf '\\001G1\\n';; *) printf '\\001G0\\n';; esac\nfi\nk=$((k+1))\n"
            + "printf '\\001P\\n' || exit\nsleep 0.5\ndone\n";

    static class Reader extends Thread {
        private final Sink sink; private volatile boolean stop; private volatile Cmd proc; private final android.content.Context app;
        Reader(android.content.Context c, Sink s) { super("journal"); app = c; sink = s; }
        void quit() { stop = true; final Cmd p = proc; if (p != null) new Thread() { @Override public void run() { p.close(); } }.start(); interrupt(); } // jamais de reseau sur le thread d'affichage
        @Override public void run() {
            while (!stop) {
                try {
                    if (!granted() && Direct.paired(app)) Direct.connect(app, true);
                    if (granted()) {
                        proc = open(TAIL);
                        pump(proc.in);
                        if (!stop) lastError = "lecture interrompue, nouvelle tentative";
                    } else lastError = Direct.paired(app) ? "Connexion perdue : " + Direct.error : "Accès à l'appareil coupé : ouvre BG Tracker pour le rétablir";
                } catch (Throwable t) { if (!stop) lastError = "lecture : " + t; }
                try { if (proc != null) proc.close(); } catch (Throwable ignored) { }
                proc = null;
                if (!stop) { sink.idle(); try { Thread.sleep(3000); } catch (InterruptedException e) { } }
            }
        }
        private void pump(InputStream raw) throws IOException {
            InputStream in = new BufferedInputStream(raw, 65536);
            ByteArrayOutputStream line = new ByteArrayOutputStream(512), ctl = null; int c;
            while (!stop && (c = in.read()) >= 0) {
                if (ctl != null) {
                    if (c != '\n') { ctl.write(c); continue; }
                    String s = ctl.toString("UTF-8"); ctl = null;
                    if (s.startsWith("F")) { line.reset(); sink.file(s.substring(1)); }
                    else if (s.startsWith("S")) sink.scene(s.replace("ScurrMode=", ""));
                    else if (s.startsWith("G")) sink.focus(s.equals("G1"));
                    else { lastError = ""; sink.idle(); }
                } else if (c == 1) ctl = new ByteArrayOutputStream();
                else if (c == '\n') { sink.line(line.toString("UTF-8")); line.reset(); }
                else line.write(c);
            }
        }
    }
}
