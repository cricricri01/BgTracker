package fr.perso.bgtracker;

import android.content.*;
import android.net.nsd.*;
import android.provider.Settings;
import java.io.IOException;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Connexion integree : remplace Shizuku une fois la tablette associee. */
class Direct {
    static final String PAIR = "_adb-tls-pairing._tcp", LINK = "_adb-tls-connect._tcp";
    static volatile Adb.Link link; static volatile String error = ""; private static Adb.Key key; private static boolean mine; // mine : c'est nous qui avons allume le debogage sans fil
    static boolean on() { Adb.Link l = link; return l != null && l.alive; }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("direct", 0); }
    static boolean paired(Context c) { return prefs(c).getBoolean("paired", false); }
    static synchronized Adb.Key key(Context c) throws Exception { if (key == null) key = new Adb.Key(c.getFilesDir()); return key; }
    static boolean canSwitch(Context c) { return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == 0; }
    static boolean wifiDebug(Context c) { return Settings.Global.getInt(c.getContentResolver(), "adb_wifi_enabled", 0) == 1; }

    /** Bloquant, hors du thread d'affichage. enable : allumer le debogage sans fil si on en a le droit. */
    static synchronized boolean connect(Context c, boolean enable) {
        if (on()) return true; if (!paired(c)) return false;
        try {
            if (!wifiDebug(c)) { if (!enable || !canSwitch(c)) { error = "active le débogage sans fil dans les options pour les développeurs"; return false; } Settings.Global.putInt(c.getContentResolver(), "adb_wifi_enabled", 1); mine = true; }
            int manual = prefs(c).getInt("port", 0); IOException last = null; Set<Integer> tried = new HashSet<Integer>(); long end = System.currentTimeMillis() + 12000;
            if (manual > 0) try { return open(c, manual); } catch (Adb.Refused e) { last = e; } catch (IOException e) { last = e; prefs(c).edit().remove("port").apply(); }
            while (System.currentTimeMillis() < end) { int p = find(c, LINK, 5000); if (p <= 0) { if (!wifiDebug(c)) { error = "débogage sans fil éteint : vérifie que le Wi-Fi est connecté"; return false; } continue; } if (!tried.add(p)) { Thread.sleep(700); tried.remove(p); } try { return open(c, p); } catch (IOException e) { last = e; if (e instanceof Adb.Refused) break; } }
            if (last instanceof Adb.Refused) { error = "association à refaire"; prefs(c).edit().putBoolean("paired", false).apply(); } else error = last == null ? "appareil introuvable : vérifie le Wi-Fi et le débogage sans fil" : "" + last.getMessage(); return false;
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; } catch (Throwable t) { error = "" + t; return false; }
    }
    private static boolean open(Context c, int port) throws Exception {
        link = new Adb.Link("127.0.0.1", port, key(c)); error = "";
        if (!canSwitch(c)) try { Hs.run("pm grant " + c.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS"); } catch (Throwable ignored) { } // pour rallumer seul apres un redemarrage
        return true;
    }
    static void pair(Context c, int port, String code) throws Exception { Adb.pair("127.0.0.1", port, code, key(c), "BG Tracker"); prefs(c).edit().putBoolean("paired", true).apply(); }
    /** Fin de partie : on referme ce qu'on a ouvert. */
    static void release(final Context c) { final Adb.Link l = link; link = null; final boolean off = mine; mine = false; if (l == null && !off) return; new Thread() { @Override public void run() { if (l != null) l.close(); if (off && canSwitch(c)) try { Settings.Global.putInt(c.getContentResolver(), "adb_wifi_enabled", 0); } catch (Throwable ignored) { } } }.start(); }

    /** Cherche le port annonce par cette tablette (et pas par un autre appareil du Wi-Fi). 0 si rien. */
    static int find(Context c, String type, long wait) throws InterruptedException {
        final NsdManager m = (NsdManager) c.getSystemService(Context.NSD_SERVICE); final BlockingQueue<NsdServiceInfo> found = new LinkedBlockingQueue<NsdServiceInfo>(); final boolean[] started = {false}; long end = System.currentTimeMillis() + wait;
        NsdManager.DiscoveryListener d = new NsdManager.DiscoveryListener() { public void onDiscoveryStarted(String t) { started[0] = true; } public void onStartDiscoveryFailed(String t, int e) { Direct.error = "recherche impossible (" + e + ")"; } public void onDiscoveryStopped(String t) { } public void onStopDiscoveryFailed(String t, int e) { } public void onServiceLost(NsdServiceInfo i) { } public void onServiceFound(NsdServiceInfo i) { found.add(i); } };
        m.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, d);
        try {
            while (true) {
                long left = end - System.currentTimeMillis(); if (left <= 0) return 0; NsdServiceInfo i = found.poll(left, TimeUnit.MILLISECONDS); if (i == null) return 0; final SynchronousQueue<Object> r = new SynchronousQueue<Object>();
                m.resolveService(i, new NsdManager.ResolveListener() { public void onResolveFailed(NsdServiceInfo x, int e) { give(e); } public void onServiceResolved(NsdServiceInfo x) { give(x); } private void give(Object o) { try { r.offer(o, 2, TimeUnit.SECONDS); } catch (InterruptedException ignored) { } } });
                Object o = r.poll(3, TimeUnit.SECONDS); if (o instanceof NsdServiceInfo && local(((NsdServiceInfo) o).getHost())) return ((NsdServiceInfo) o).getPort();
            }
        } finally { if (started[0]) try { m.stopServiceDiscovery(d); } catch (Throwable ignored) { } }
    }
    private static boolean local(InetAddress a) { try { return a != null && (a.isLoopbackAddress() || NetworkInterface.getByInetAddress(a) != null); } catch (SocketException e) { return false; } }
}
