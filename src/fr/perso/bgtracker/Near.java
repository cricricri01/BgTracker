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
    private final Context c; private volatile boolean pairing, force; private volatile boolean stop; private ServerSocket server; private NsdManager nsd; private NsdManager.RegistrationListener reg; private NsdManager.DiscoveryListener disc; /** Derniere annonce de chaque appareil, appareils en cours d'appel, appareils termines. */ private final Map<String, NsdServiceInfo> seen = new ConcurrentHashMap<String, NsdServiceInfo>(); private final Set<String> calling = Collections.synchronizedSet(new HashSet<String>()), over = Collections.synchronizedSet(new HashSet<String>()); private volatile long scan; private final Semaphore busy = new Semaphore(1); private final ExecutorService pool = Executors.newCachedThreadPool();

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sync", 0); }
    static synchronized String id(Context c) { String s = prefs(c).getString("id", ""); if (s.length() == 0) prefs(c).edit().putString("id", s = Sync.newId()).apply(); return s; }
    static String name(Context c) { String s = null; try { s = Settings.Global.getString(c.getContentResolver(), "device_name"); } catch (Throwable ignored) { } return Sync.clean(s == null ? Build.MODEL : s); }
    static JSONObject peers(Context c) { try { return new JSONObject(prefs(c).getString("peers", "{}")); } catch (JSONException e) { return new JSONObject(); } }
    static synchronized void forget(Context c, String id) { JSONObject o = peers(c); o.remove(id); prefs(c).edit().putString("peers", o.toString()).apply(); }
    private static synchronized void put(Context c, String id, String k, Object v) { try { JSONObject o = peers(c), p = o.optJSONObject(id); if (p == null) o.put(id, p = new JSONObject()); p.put(k, v); prefs(c).edit().putString("peers", o.toString()).apply(); } catch (JSONException ignored) { } }
    static synchronized void start(Context c, boolean pairing, boolean force) { if (now != null) { now.mode(pairing, force); return; } now = new Near(c.getApplicationContext(), pairing, force); now.open(); }
    static synchronized void stop() { if (now != null) now.close(); now = null; code = ""; }
    static void answer(boolean ok) { synchronized (LOCK) { answer = ok; LOCK.notifyAll(); } }
    private static void say(String s) { state = s; Runnable r = changed; if (r != null) Ui.MAIN.post(r); }

    private Near(Context x, boolean p, boolean f) { c = x; pairing = p; force = f; }
    /** Passe de l'accueil a l'ecran Synchroniser, ou l'inverse, sans se reannoncer : changer de nom ou de port ferait perdre notre trace a l'autre appareil. */
    private void mode(boolean p, boolean f) {
        boolean same = pairing == p; if (same && !f && System.currentTimeMillis() - scan < 60000) return; if (!p && !same) answer(false); pairing = p; force = f; scan = System.currentTimeMillis(); over.clear(); if (busy.availablePermits() > 0) say("Je cherche ton autre appareil…"); for (String q : seen.keySet()) call(q);
    }
    private void open() {
        scan = System.currentTimeMillis();
        say("Je cherche ton autre appareil…"); pool.execute(new Runnable() { public void run() {
            try {
                server = new ServerSocket(0); nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE); NsdServiceInfo i = new NsdServiceInfo(); i.setServiceName("bgt-" + id(c)); i.setServiceType(TYPE); i.setPort(server.getLocalPort());
                reg = new NsdManager.RegistrationListener() { public void onRegistrationFailed(NsdServiceInfo i, int e) { say("Wi-Fi : appareil non visible (" + e + ")"); } public void onUnregistrationFailed(NsdServiceInfo i, int e) { } public void onServiceRegistered(NsdServiceInfo i) { } public void onServiceUnregistered(NsdServiceInfo i) { } };
                disc = new NsdManager.DiscoveryListener() { public void onStartDiscoveryFailed(String t, int e) { say("Recherche impossible (" + e + "). Vérifie le Wi-Fi."); } public void onStopDiscoveryFailed(String t, int e) { } public void onDiscoveryStarted(String t) { } public void onDiscoveryStopped(String t) { } public void onServiceLost(NsdServiceInfo i) { String p = peer(i); NsdServiceInfo x = seen.get(p); /* l'ancien nom peut disparaitre apres l'arrivee du nouveau */ if (x != null && String.valueOf(x.getServiceName()).equals(String.valueOf(i.getServiceName()))) seen.remove(p); } public void onServiceFound(NsdServiceInfo i) { found(i); } };
                nsd.registerService(i, NsdManager.PROTOCOL_DNS_SD, reg); nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, disc);
                while (!stop) { final Socket s = server.accept(); pool.execute(new Runnable() { public void run() { run1(s, false); } }); }
            } catch (Throwable t) { if (!stop) say("Synchro impossible : " + t.getMessage()); }
        } });
    }
    private static String peer(NsdServiceInfo i) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("bgt-([0-9a-f]{16})").matcher(String.valueOf(i.getServiceName())); return m.find() ? m.group(1) : ""; }
    private void found(NsdServiceInfo i) { String p = peer(i); if (p.length() == 0 || p.equals(id(c))) return; seen.put(p, i); call(p); }
    private boolean wanted(String p) { return !stop && !over.contains(p) && seen.containsKey(p) && (pairing || peers(c).has(p)); }
    /** L'appareil au plus petit identifiant appelle le premier. Si rien ne se passe, l'autre appelle aussi : un pare-feu peut bloquer un seul des deux sens. */
    private void call(final String p) { if (!wanted(p) || !calling.add(p)) return; later(p, 0, force || id(c).compareTo(p) < 0 ? 0 : 7000); }
    private void later(final String p, final int n, long ms) { Runnable r = new Runnable() { public void run() { if (!wanted(p)) { calling.remove(p); return; } resolve(p, n); } }; if (ms == 0) r.run(); else Ui.MAIN.postDelayed(r, ms); }
    private void resolve(final String p, final int n) {
        final NsdServiceInfo i = seen.get(p); if (i == null) { calling.remove(p); return; }
        try { nsd.resolveService(i, new NsdManager.ResolveListener() {
            public void onResolveFailed(NsdServiceInfo x, int e) { again(); }
            public void onServiceResolved(final NsdServiceInfo x) { try { pool.execute(new Runnable() { public void run() { try { Socket s = new Socket(); s.connect(new InetSocketAddress(x.getHost(), x.getPort()), 6000); if (run1(s, true)) calling.remove(p); else again(); } catch (IOException e) { if (busy.availablePermits() > 0 && wanted(p)) say("Appareil trouvé, mais connexion impossible. Le réseau bloque peut-être les échanges entre appareils : utilise un fichier."); again(); } } }); } catch (RejectedExecutionException e) { calling.remove(p); } }
            void again() { later(p, n + 1, (n < 30 ? 2500 : 9000) + new Random().nextInt(1500)); }
        }); } catch (RuntimeException e) { later(p, n + 1, 4000); }
    }
    /** Vrai si c'est fini avec cet appareil (reussi ou refuse). */
    private boolean run1(Socket s, boolean client) {
        if (!busy.tryAcquire()) { try { s.close(); } catch (IOException ignored) { } return false; }
        final Sync.Result r = new Sync.Result(); try {
            say("Échange en cours…"); Sync.talk(r, s, client, id(c), name(c), new Sync.Peers() {
                public byte[] secret(String id) { JSONObject p = peers(c).optJSONObject(id); String x = p == null ? "" : p.optString("secret"); return x.length() == 64 ? Sync.unhex(x) : null; }
                public void add(String id, String name, byte[] k) { put(c, id, "name", name); put(c, id, "secret", Sync.hex(k)); }
            }, !pairing ? null : new Sync.Ask() { public boolean same(String k, String name) { synchronized (LOCK) { answer = null; code = k; who = name; say("Compare le code"); long end = System.currentTimeMillis() + 120000; while (answer == null && !stop && System.currentTimeMillis() < end) try { LOCK.wait(1000); } catch (InterruptedException e) { break; } code = ""; say("Échange en cours…"); return answer != null && answer; } } }, History.store(c));
            over.add(r.id); put(c, r.id, "name", r.name); put(c, r.id, "last", System.currentTimeMillis()); done = System.currentTimeMillis(); say("À jour avec " + r.name + " : " + count(r.got, "reçue") + ", " + count(r.sent, "envoyée") + "."); return true;
        } catch (Sync.Refused e) { say("Synchro arrêtée : " + e.getMessage() + "."); boolean end = !String.valueOf(e.getMessage()).startsWith("ouvre"); if (end && r.id.length() > 0) over.add(r.id); return end; }
        catch (Throwable t) { say("Échange coupé. Garde l'appli ouverte sur les deux appareils : je réessaie."); return false; }
        finally { code = ""; busy.release(); try { s.close(); } catch (IOException ignored) { } }
    }
    static String count(int n, String w) { return n == 0 ? "aucune partie " + w : n + " partie" + (n > 1 ? "s " : " ") + w + (n > 1 ? "s" : ""); }
    private void close() { stop = true; synchronized (LOCK) { LOCK.notifyAll(); } try { if (server != null) server.close(); } catch (IOException ignored) { } try { if (reg != null) nsd.unregisterService(reg); } catch (Throwable ignored) { } try { if (disc != null) nsd.stopServiceDiscovery(disc); } catch (Throwable ignored) { } pool.shutdown(); }
}
