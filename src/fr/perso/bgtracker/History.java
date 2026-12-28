package fr.perso.bgtracker;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;

/** Parties terminees, gardees sur mes appareils. */
class History {
    static synchronized JSONArray all(Context c) {
        try { return new JSONArray(Stats.text(new File(c.getFilesDir(), "history.json"))); } catch (Exception e) { return new JSONArray(); }
    }
    static synchronized void save(Context c, GameTracker.State s, String date, long at) {
        if (!s.battlegrounds || s.place == 0 || s.turn == 0 || s.seed.length() == 0) return;
        try {
            JSONArray a = all(c); int k = a.length(); JSONObject old = null; String review = ""; // meme partie relue : on met a jour la ligne
            for (int i = 0; i < a.length(); i++) if (s.seed.equals(a.getJSONObject(i).optString("seed"))) { k = i; old = a.getJSONObject(i); date = a.getJSONObject(i).optString("date"); review = a.getJSONObject(i).optString("review"); }
            JSONObject ups = new JSONObject(); for (GameTracker.Player p : s.players) if (p.me) for (Map.Entry<Integer, Integer> e : p.ups.entrySet()) ups.put(String.valueOf(e.getKey()), e.getValue());
            int w = 0, l = 0, t = 0;
            for (GameTracker.Combat x : s.combats) { if (x.result > 0) w++; else if (x.result < 0) l++; else t++; }
            if (old != null) at = old.optLong("at"); JSONObject o = new JSONObject().put("seed", s.seed).put("date", date).put("hero", s.myHero).put("place", s.place)
                    .put("turn", s.turn).put("w", w).put("l", l).put("t", t).put("review", review).put("card", Stats.base(s.myHeroCard)).put("ups", ups);
            if (at > 0) o.put("at", at); if (old != null) Sync.keep(o, old); a.put(k, o);
            write(c, a);
        } catch (Exception e) { Hs.lastError = "historique : " + e; }
    }
    /** Partie enregistree en entier, avec sa ligne dans l'historique. */
    static synchronized boolean complete(Context c, String seed) { JSONObject g = game(c, seed); if (g == null || !g.optBoolean("over")) return false; JSONArray a = all(c); for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && seed.equals(o.optString("seed"))) return true; } return false; }
    static synchronized void attach(Context c, String seed, String review) {
        try { JSONArray a = all(c); for (int i = 0; i < a.length(); i++) if (seed.equals(a.getJSONObject(i).optString("seed"))) { a.getJSONObject(i).put("review", review); write(c, a); return; } }
        catch (Exception e) { Hs.lastError = "historique : " + e; }
    }
    private static void write(Context c, JSONArray a) throws Exception {
            File f = new File(c.getFilesDir(), "history.json"), n = new File(c.getFilesDir(), "history.tmp");
            FileOutputStream o = new FileOutputStream(n); try { o.write(a.toString().getBytes("UTF-8")); } finally { o.close(); }
            Stats.swap(n, f);
    }
    // ---- parties detaillees, une par fichier, 300 au plus
    private static File dir(Context c) { File d = new File(c.getFilesDir(), "games"); d.mkdirs(); return d; }
    static synchronized JSONObject game(Context c, String seed) { try { return new JSONObject(Stats.text(new File(dir(c), seed.replaceAll("[^0-9A-Za-z-]", "") + ".json"))); } catch (Exception e) { return null; } }
    static synchronized void game(Context c, String seed, JSONObject g) {
        try {
            File f = new File(dir(c), seed.replaceAll("[^0-9A-Za-z-]", "") + ".json"), t = new File(dir(c), "tmp"); FileOutputStream o = new FileOutputStream(t); try { o.write(g.toString().getBytes("UTF-8")); } finally { o.close(); } Stats.swap(t, f);
            File[] l = dir(c).listFiles(); if (l != null && l.length > 300) { File old = l[0]; for (File x : l) if (x.lastModified() < old.lastModified()) old = x; old.delete(); }
        } catch (IOException e) { Hs.lastError = "partie : " + e; }
    }
    /** Acces pour la synchronisation. */
    static Sync.Store store(final Context c) { return new Sync.Store() {
        public JSONArray history() { return all(c); }
        public Map<String, Integer> index() { Map<String, Integer> r = new HashMap<String, Integer>(); File[] l = dir(c).listFiles(); if (l != null) for (File f : l) if (f.getName().endsWith(".json")) { String s = f.getName().substring(0, f.getName().length() - 5); JSONObject g = History.game(c, s); if (g != null) r.put(s, Sync.rank(g)); } return r; }
        public JSONObject game(String s) { return History.game(c, s); }
        public long time(String s) { return new File(dir(c), s + ".json").lastModified(); }
        public int merge(JSONArray h, Map<String, JSONObject> g, Map<String, Long> t) { synchronized (History.class) {
            int before = all(c).length(); for (Map.Entry<String, JSONObject> e : g.entrySet()) { History.game(c, e.getKey(), e.getValue()); Long x = t.get(e.getKey()); if (x != null && x > 0 && x < System.currentTimeMillis()) new File(dir(c), e.getKey() + ".json").setLastModified(x); }
            JSONArray mine = all(c); Map<String, String> first = new HashMap<String, String>(); for (JSONArray a : new JSONArray[]{mine, h}) for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); String s = o == null ? "" : o.optString("seed"); if (Sync.good(s) && !first.containsKey(s)) first.put(s, Sync.first(History.game(c, s))); }
            try { JSONArray u = Sync.union(mine, h, first); write(c, u); return Math.max(0, u.length() - before); } catch (Exception e) { throw new IllegalStateException("enregistrement impossible"); }
        } }
    }; }
    /** Session du jour, null si aucune partie. */
    static Session today(Context c) { return Session.of(all(c), System.currentTimeMillis()); }
    /** Cote notee par le joueur apres une partie, ou avant la premiere de la journee ("mmr0"). */
    static synchronized void rate(Context c, String seed, String what, int value) {
        try { JSONArray a = all(c); for (int i = 0; i < a.length(); i++) if (seed.equals(a.getJSONObject(i).optString("seed"))) { a.getJSONObject(i).put(what, value).put("mmrAt", System.currentTimeMillis()); write(c, a); return; } } catch (Exception e) { Hs.lastError = "cote : " + e; }
    }
}
