package fr.perso.bgtracker;

import android.content.*;
import android.net.nsd.*;
import android.os.Build;
import android.provider.Settings;
import java.io.IOException;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Trouve l'autre appareil sur le Wi-Fi et lance l'echange. Actif seulement quand l'appli est ouverte. */
class Near {
    private static final String TYPE = "_bgtracker._tcp"; private static Near now; static volatile String state = "", code = "", who = ""; static volatile Runnable changed; static volatile long done; private static volatile Boolean answer; private static final Object LOCK = new Object();
    private final Context c; private final boolean pairing, force; private volatile boolean stop; private ServerSocket server; private NsdManager nsd; private NsdManager.RegistrationListener reg; private NsdManager.DiscoveryListener disc; private final Set<String> tried = Collections.synchronizedSet(new HashSet<String>()); private final Semaphore busy = new Semaphore(1); private final ExecutorService pool = Executors.newCachedThreadPool();

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sync", 0); }
    static synchronized String id(Context c) { String s = prefs(c).getString("id", ""); if (s.length() == 0) prefs(c).edit().putString("id", s = Sync.newId()).apply(); return s; }
    static String name(Context c) { String s = null; try { s = Settings.Global.getString(c.getContentResolver(), "device_name"); } catch (Throwable ignored) { } return Sync.clean(s == null ? Build.MODEL : s); }
    static JSONObject peers(Context c) { try { return new JSONObject(prefs(c).getString("peers", "{}")); } catch (JSONException e) { return new JSONObject(); } }
    static synchronized void forget(Context c, String id) { JSONObject o = peers(c); o.remove(id); prefs(c).edit().putString("peers", o.toString()).apply(); }
    private static synchronized void put(Context c, String id, String k, Object v) { try { JSONObject o = peers(c), p = o.optJSONObject(id); if (p == null) o.put(id, p = new JSONObject()); p.put(k, v); prefs(c).edit().putString("peers", o.toString()).apply(); } catch (JSONException ignored) { } }
    static synchronized void start(Context c, boolean pairing, boolean force) { if (now != null) { if (now.pairing == pairing) return; now.close(); } now = new Near(c.getApplicationContext(), pairing, force); now.open(); }
    static synchronized void stop() { if (now != null) now.close(); now = null; code = ""; }
    static void answer(boolean ok) { synchronized (LOCK) { answer = ok; LOCK.notifyAll(); } }
    private static void say(String s) { state = s; Runnable r = changed; if (r != null) Ui.MAIN.post(r); }

    private Near(Context x, boolean p, boolean f) { c = x; pairing = p; force = f; }
    private void open() {
        say("Je cherche ton autre appareil…"); pool.execute(new Runnable() { public void run() {
            try {
                server = new ServerSocket(0); nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE); NsdServiceInfo i = new NsdServiceInfo(); i.setServiceName("bgt-" + id(c)); i.setServiceType(TYPE); i.setPort(server.getLocalPort());
                reg = new NsdManager.RegistrationListener() { public void onRegistrationFailed(NsdServiceInfo i, int e) { say("Wi-Fi : appareil non visible (" + e + ")"); } public void onUnregistrationFailed(NsdServiceInfo i, int e) { } public void onServiceRegistered(NsdServiceInfo i) { } public void onServiceUnregistered(NsdServiceInfo i) { } };
                disc = new NsdManager.DiscoveryListener() { public void onStartDiscoveryFailed(String t, int e) { say("Recherche impossible (" + e + "). Vérifie le Wi-Fi."); } public void onStopDiscoveryFailed(String t, int e) { } public void onDiscoveryStarted(String t) { } public void onDiscoveryStopped(String t) { } public void onServiceLost(NsdServiceInfo i) { tried.remove(peer(i)); } public void onServiceFound(NsdServiceInfo i) { found(i); } };
                nsd.registerService(i, NsdManager.PROTOCOL_DNS_SD, reg); nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, disc);
                while (!stop) { final Socket s = server.accept(); pool.execute(new Runnable() { public void run() { run1(s, false); } }); }
            } catch (Throwable t) { if (!stop) say("Synchro impossible : " + t.getMessage()); }
        } });
    }
    private static String peer(NsdServiceInfo i) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("bgt-([0-9a-f]{16})").matcher(String.valueOf(i.getServiceName())); return m.find() ? m.group(1) : ""; }
    /** Un seul des deux appelle l'autre : celui dont l'identifiant est le plus petit. */
    private void found(final NsdServiceInfo i) { final String p = peer(i); if (p.length() == 0 || p.equals(id(c)) || id(c).compareTo(p) > 0 && !(force && peers(c).has(p))) return; if (!pairing && !peers(c).has(p) || !tried.add(p)) return; resolve(i, p, 0); }
    private void resolve(final NsdServiceInfo i, final String p, final int n) {
        if (stop) return; nsd.resolveService(i, new NsdManager.ResolveListener() {
            public void onResolveFailed(NsdServiceInfo x, int e) { again(); }
            public void onServiceResolved(final NsdServiceInfo x) { pool.execute(new Runnable() { public void run() { try { Socket s = new Socket(); s.connect(new InetSocketAddress(x.getHost(), x.getPort()), 6000); if (!run1(s, true)) again(); } catch (IOException e) { say("Appareil trouvé, mais connexion impossible. Le réseau bloque peut-être les échanges entre appareils : utilise un fichier."); again(); } } }); }
            void again() { if (stop || n >= 40) return; Ui.MAIN.postDelayed(new Runnable() { public void run() { resolve(i, p, n + 1); } }, 2500 + new Random().nextInt(1500)); }
        });
    }
    /** Vrai si c'est fini avec cet appareil (reussi ou refuse). */
    private boolean run1(Socket s, boolean client) {
        if (!busy.tryAcquire()) { try { s.close(); } catch (IOException ignored) { } return false; }
        try {
            say("Échange en cours…"); Sync.Result r = Sync.talk(s, client, id(c), name(c), new Sync.Peers() {
                public byte[] secret(String id) { JSONObject p = peers(c).optJSONObject(id); String x = p == null ? "" : p.optString("secret"); return x.length() == 64 ? Sync.unhex(x) : null; }
                public void add(String id, String name, byte[] k) { put(c, id, "name", name); put(c, id, "secret", Sync.hex(k)); }
            }, !pairing ? null : new Sync.Ask() { public boolean same(String k, String name) { synchronized (LOCK) { answer = null; code = k; who = name; say("Compare le code"); long end = System.currentTimeMillis() + 120000; while (answer == null && !stop && System.currentTimeMillis() < end) try { LOCK.wait(1000); } catch (InterruptedException e) { break; } code = ""; say("Échange en cours…"); return answer != null && answer; } } }, History.store(c));
            put(c, r.id, "name", r.name); put(c, r.id, "last", System.currentTimeMillis()); done = System.currentTimeMillis(); say("À jour avec " + r.name + " : " + count(r.got, "reçue") + ", " + count(r.sent, "envoyée") + "."); return true;
        } catch (Sync.Refused e) { say("Synchro arrêtée : " + e.getMessage() + "."); return !String.valueOf(e.getMessage()).startsWith("ouvre"); }
        catch (Throwable t) { say("Échange coupé. Garde l'appli ouverte sur les deux appareils : je réessaie."); return false; }
        finally { code = ""; busy.release(); try { s.close(); } catch (IOException ignored) { } }
    }
    static String count(int n, String w) { return n == 0 ? "aucune partie " + w : n + " partie" + (n > 1 ? "s " : " ") + w + (n > 1 ? "s" : ""); }
    private void close() { stop = true; synchronized (LOCK) { LOCK.notifyAll(); } try { if (server != null) server.close(); } catch (IOException ignored) { } try { if (reg != null) nsd.unregisterService(reg); } catch (Throwable ignored) { } try { if (disc != null) nsd.stopServiceDiscovery(disc); } catch (Throwable ignored) { } pool.shutdown(); }
}
