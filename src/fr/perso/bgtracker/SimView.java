package fr.perso.bgtracker;

import android.content.Context;
import android.util.Base64;
import android.webkit.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** Fait tourner le simulateur de combat (JavaScript + WebAssembly) dans une WebView invisible. */
class SimView {
    static class Odds { double gain, betterWon; List<String> order = new ArrayList<String>(); double won, tied, lost, dealt, taken, die, kill; int turn, dealtLo, dealtHi, takenLo, takenHi; boolean approx; }
    static class Buys { int turn, foe, seen; Odds base; Map<String, Odds> cards = new HashMap<String, Odds>(); String name(GameTracker.State s) { for (GameTracker.Player p : s.players) if (p.playerId == foe) return p.name; return "ton adversaire"; } }
    static class Data {
        boolean light; // relecture : pas de recherche de combos
        Buys buys; Odds spot; int spotSeen, spotFoe; // spot : chances contre le prochain adversaire, et meilleur ordre
        String seed = ""; List<String> tribes = new ArrayList<String>(); boolean complete; int waiting;
        Map<Integer, String> foe = new HashMap<Integer, String>(); Map<Integer, Odds> preds = new HashMap<Integer, Odds>(), fights = new TreeMap<Integer, Odds>();
    }
    volatile Data data = new Data(); volatile String status = "démarrage"; volatile long version;
    private final Context c; private final Runnable changed; private WebView web; private volatile boolean ready, dead;
    private final ArrayDeque<String> queue = new ArrayDeque<String>(); private StringBuilder part = new StringBuilder(); private long queued; private String last = "";

    SimView(Context ctx, Runnable onChange) {
        c = ctx; changed = onChange;
        try {
            web = new WebView(c); web.getSettings().setJavaScriptEnabled(true); web.addJavascriptInterface(new Bridge(), "B");
            web.loadUrl("file:///android_asset/sim.html");
        } catch (Throwable t) { dead = true; status = "indisponible : " + t; }
    }
    /** Thread de lecture : ne garde que les lignes utiles au simulateur. */
    void line(String l) {
        if (dead || l.indexOf("GameState.") < 0 || l.indexOf("DebugPrintOptions") > 0) return;
        synchronized (queue) {
            part.append(l).append('\n'); queued += l.length();
            if (part.length() > 200000) { queue.add(part.toString()); part = new StringBuilder(); }
            if (queued > 60000000L) { dead = true; status = "arrêté : trop de retard"; queue.clear(); part = new StringBuilder(); }
        }
    }
    void pump() { if (!dead && ready) try { web.evaluateJavascript("pump()", null); } catch (Throwable t) { status = "erreur : " + t; } }
    interface Text { void got(String s); }
    void report(final Text out) {
        if (dead || !ready) { out.got(null); return; }
        web.evaluateJavascript("Sim.report()", new ValueCallback<String>() { public void onReceiveValue(String v) {
            try { out.got(new JSONArray("[" + v + "]").getString(0)); } catch (Exception e) { out.got(null); } } });
    }
    void destroy() { dead = true; try { web.destroy(); } catch (Throwable ignored) { } }

    class Bridge {
        @JavascriptInterface public String cards() throws IOException { return new String(asset("cards.json"), "UTF-8"); }
        @JavascriptInterface public String engine() throws IOException { return Base64.encodeToString(asset("bgsim.wasm"), Base64.NO_WRAP); }
        @JavascriptInterface public void ready() { ready = true; status = "prêt"; }
        @JavascriptInterface public void failed(String e) { dead = true; status = "échec : " + e; }
        @JavascriptInterface public String take() {
            synchronized (queue) {
                String s = queue.poll();
                if (s == null && part.length() > 0) { s = part.toString(); part = new StringBuilder(); }
                if (s != null) queued -= s.length();
                return s == null ? "" : s;
            }
        }
        @JavascriptInterface public void state(String s) {
            if (s.equals(last)) return;
            last = s; try { data = parse(s); version++; Ui.MAIN.post(changed); } catch (JSONException e) { status = "lecture : " + e; }
        }
    }
    private byte[] asset(String n) throws IOException {
        InputStream in = c.getAssets().open(n); ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int k;
        try { while ((k = in.read(b)) > 0) o.write(b, 0, k); } finally { in.close(); }
        return o.toByteArray();
    }
    private static Odds odds(JSONObject o) {
        Odds r = new Odds(); r.won = o.optDouble("won"); r.tied = o.optDouble("tied"); r.lost = o.optDouble("lost"); r.dealt = o.optDouble("dealt"); r.taken = o.optDouble("taken");
        r.die = o.optDouble("die"); r.kill = o.optDouble("kill"); r.turn = o.optInt("turn"); JSONArray g = o.optJSONArray("dealtRange"), l = o.optJSONArray("takenRange"); if (g != null) { r.dealtLo = g.optInt(0); r.dealtHi = g.optInt(1); } if (l != null) { r.takenLo = l.optInt(0); r.takenHi = l.optInt(1); }
        JSONObject x = o.optJSONObject("better"); if (x != null) { r.gain = x.optDouble("gain", 0); r.betterWon = x.optDouble("won", 0); JSONArray w = x.optJSONArray("order"); for (int i = 0; w != null && i < w.length(); i++) r.order.add(w.optString(i)); }
        JSONArray m = o.optJSONArray("missing"); r.approx = m != null && m.length() > 0; return r;
    }
    private Data parse(String s) throws JSONException {
        JSONObject o = new JSONObject(s); Data d = new Data(); d.seed = o.optString("seed"); d.waiting = o.optInt("waiting");
        JSONArray t = o.getJSONArray("tribes"); for (int i = 0; i < t.length(); i++) d.tribes.add(Stats.race(t.getString(i))); d.complete = t.length() >= 5;
        JSONObject f = o.getJSONObject("foe"), p = o.getJSONObject("preds");
        for (Iterator<String> i = f.keys(); i.hasNext();) { String k = i.next(); d.foe.put(Integer.parseInt(k), Stats.race(f.getString(k))); }
        for (Iterator<String> i = p.keys(); i.hasNext();) { String k = i.next(); d.preds.put(Integer.parseInt(k), odds(p.getJSONObject(k))); }
        JSONArray g = o.getJSONArray("fights"); for (int i = 0; i < g.length(); i++) { Odds x = odds(g.getJSONObject(i)); d.fights.put(x.turn, x); }
        JSONObject y = o.optJSONObject("buys"); if (y != null) { Buys b = new Buys(); b.turn = y.optInt("turn"); b.foe = y.optInt("foe"); b.seen = y.optInt("seen"); b.base = odds(y.getJSONObject("base")); JSONObject q = y.getJSONObject("cards"); for (Iterator<String> i = q.keys(); i.hasNext();) { String k = i.next(); b.cards.put(k, odds(q.getJSONObject(k))); } d.buys = b; }
        JSONObject z = o.optJSONObject("spot"); if (z != null) { d.spot = odds(z); d.spotSeen = z.optInt("seen"); d.spotFoe = z.optInt("foe"); }
        JSONArray e = o.getJSONArray("errors"); status = e.length() > 0 ? "prêt, dernière erreur : " + e.getString(e.length() - 1) : "prêt";
        return d;
    }
}
