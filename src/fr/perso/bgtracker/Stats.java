package fr.perso.bgtracker;

import android.content.Context;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.json.*;

/** Stats publiques de Firestone et noms de cartes HearthstoneJSON, en cache. Usage personnel uniquement. */
class Stats {
    static class Hero { double avg, first, top4, pick; int games; }
    static class Comp { String id = "", name = "", tribe = "", power = "", level = "", tip = ""; double avg, first = -1, top4 = -1; int games; Map<String, double[]> heroes = new HashMap<String, double[]>(); List<String> core = new ArrayList<String>(), addon = new ArrayList<String>(), cycle = new ArrayList<String>(); }

    private static final String BASE = "https://static.zerotoheroes.com/";
    private static final long H = 3600000L;
    static final Map<String, Hero> heroes = Collections.synchronizedMap(new HashMap<String, Hero>());
    static volatile List<Comp> comps = new ArrayList<Comp>();
    static final Map<String, String> powers = new HashMap<String, String>(); // pouvoir heroique -> heros
    static volatile double mean = 4.5;
    static volatile boolean ready; static volatile String error = ""; static volatile long version; private static boolean loading;

    static void load(final Context c, final Runnable done) {
        synchronized (Stats.class) { if (loading) return; loading = true; }
        new Thread("stats") { @Override public void run() {
            StringBuilder err = new StringBuilder();
            if (Engine.cards.isEmpty()) try { Engine.parse(new BufferedReader(new InputStreamReader(c.getAssets().open("pool.tsv"), "UTF-8"))); } catch (Throwable t) { err.append("moteur : ").append(t).append('\n'); }
            if (Graph.nodes.isEmpty()) try { Graph.parse(new BufferedReader(new InputStreamReader(c.getAssets().open("graph.tsv"), "UTF-8"))); } catch (Throwable t) { err.append("graphe : ").append(t).append('\n'); }
            if (powers.isEmpty()) try { BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("powers.tsv"), "UTF-8")); String l; synchronized (powers) { while ((l = r.readLine()) != null) { int i = l.indexOf('\t'); powers.put(l.substring(0, i), l.substring(i + 1)); } } r.close(); } catch (Throwable t) { err.append("pouvoirs : ").append(t).append('\n'); }
            try { loadHeroes(c); } catch (Throwable t) { err.append("héros : ").append(t).append('\n'); }
            version++; done.run();
            try { loadNames(c); } catch (Throwable t) { err.append("noms : ").append(t).append('\n'); }
            version++; done.run();
            try { loadComps(c); } catch (Throwable t) { err.append("compos : ").append(t).append('\n'); }
            try { Tavern.parse(text(cached(c, "tavern.json", BASE + "api/bgs/hero-stats-v3/mmr-100/last-patch/tavern-stats.gz.json", 12 * H))); } catch (Throwable t) { err.append("taverne : ").append(t).append('\n'); }
            try { Advisor.parse(text(cached(c, "cardstats.json", BASE + "api/bgs/card-stats/mmr-100/last-patch/overview-from-hourly.gz.json", 12 * H))); } catch (Throwable t) { err.append("cartes : ").append(t).append('\n'); }
            error = err.toString(); version++; ready = true; loading = false; done.run();
        } }.start();
    }

    static InputStream open(String url) throws IOException {
        HttpURLConnection u = (HttpURLConnection) new URL(url).openConnection();
        u.setConnectTimeout(15000); u.setReadTimeout(30000); u.setRequestProperty("User-Agent", "BGTracker-perso/1.0");
        if (u.getResponseCode() != 200) throw new IOException("HTTP " + u.getResponseCode());
        PushbackInputStream p = new PushbackInputStream(new BufferedInputStream(u.getInputStream()), 2);
        int a = p.read(), b = p.read();
        if (b >= 0) p.unread(b); if (a >= 0) p.unread(a);
        return a == 0x1f && b == 0x8b ? new GZIPInputStream(p) : p;
    }
    private static File cached(Context c, String name, String url, long ttl) throws IOException {
        File f = new File(c.getFilesDir(), name);
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < ttl) return f;
        File t = new File(c.getFilesDir(), name + ".tmp");
        try {
            InputStream in = open(url); OutputStream o = new FileOutputStream(t);
            try { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); } finally { o.close(); in.close(); }
            swap(t, f);
        } catch (IOException e) { if (!f.exists()) throw e; }
        return f;
    }
    /** Remplace f par t. File.renameTo ne suffit pas : sous Windows il echoue des que f existe. */
    static void swap(File t, File f) throws IOException { try { android.system.Os.rename(t.getPath(), f.getPath()); } catch (Throwable e) { if (!t.renameTo(f)) throw new IOException("écriture impossible : " + e.getMessage()); } }
    static String text(File f) throws IOException {
        InputStream in = new FileInputStream(f); ByteArrayOutputStream o = new ByteArrayOutputStream();
        try { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); } finally { in.close(); }
        return o.toString("UTF-8");
    }

    static String base(String id) { int i = id == null ? -1 : id.indexOf("_SKIN_"); return i > 0 ? id.substring(0, i) : String.valueOf(id); }
    /** Placement attendu de la compo avec ce heros ; peu de parties = on reste proche de la moyenne de la compo. */
    static double fit(Comp k, String hero) { double[] h = k.heroes.get(base(hero)); return h == null ? k.avg + 0.15 : (h[0] * h[1] + 100 * k.avg) / (h[0] + 100); }
    static final String[] FAMILIES = {"Aberration", "Bête", "Démon", "Dragon", "Élémentaire", "Huran", "Méca", "Mort-vivant", "Murloc", "Naga", "Pirate"};
    /** Une famille pas encore vue a de moins en moins de chances d'etre la : sa compo recule d'autant. */
    static double rank(Comp k, String hero, SimView.Data d) {
        int n = d.tribes.size(); if (n == 0 || Review.seen(k, d)) return fit(k, hero);
        return fit(k, hero) + 1 - Math.max(0, 5 - n) / (double) Math.max(1, FAMILIES.length - n);
    }
    static List<Comp> forHero(final String hero, final SimView.Data d) {
        List<Comp> r = new ArrayList<Comp>(); for (Comp k : comps) if (Review.available(k, d)) r.add(k);
        Collections.sort(r, new Comparator<Comp>() { public int compare(Comp a, Comp b) { return Double.compare(rank(a, hero, d), rank(b, hero, d)); } });
        return r;
    }
    static Hero hero(String id) { return heroes.get(base(id)); }
    static String tier(double avg) {
        double d = avg - mean;
        return d <= -0.45 ? "S" : d <= -0.20 ? "A" : d <= 0.10 ? "B" : d <= 0.35 ? "C" : "D";
    }

    private static void loadHeroes(Context c) throws Exception {
        parseHeroes(text(cached(c, "heroes.json", BASE + "api/bgs/hero-stats-v3/mmr-100/last-patch/overview-from-hourly.gz.json", 6 * H)));
    }
    static void parseHeroes(String json) throws JSONException {
        JSONArray a = new JSONObject(json).getJSONArray("heroStats"); double sum = 0; long n = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i); Hero h = new Hero();
            h.avg = o.optDouble("averagePosition", 0); h.games = o.optInt("dataPoints");
            int off = o.optInt("totalOffered"); h.pick = off > 0 ? 100.0 * o.optInt("totalPicked") / off : -1;
            JSONArray d = o.optJSONArray("placementDistribution");
            for (int k = 0; d != null && k < d.length(); k++) {
                JSONObject x = d.getJSONObject(k); double v = x.optDouble("percentage", 0);
                if (x.optInt("rank") == 1) h.first = v;
                if (x.optInt("rank") <= 4) h.top4 += v;
            }
            if (h.games == 0) continue;
            heroes.put(o.optString("heroCardId"), h); sum += h.avg * h.games; n += h.games;
        }
        if (n > 0) mean = sum / n;
    }
    private static void loadComps(Context c) throws Exception {
        parseComps(text(cached(c, "comps.json", BASE + "api/bgs/comp-stats/last-patch/overview-v3.gz.json", 6 * H)),
                text(cached(c, "strategies.json", BASE + "hearthstone/data/battlegrounds-strategies/bgs-comps-strategies.gz.json", 6 * H)));
    }
    static void parseComps(String stats, String strategies) throws JSONException {
        Map<String, JSONObject> st = new HashMap<String, JSONObject>(); JSONArray s = new JSONArray(strategies);
        for (int i = 0; i < s.length(); i++) { JSONObject o = s.optJSONObject(i); if (o != null) st.put(o.optString("compId"), o); }
        JSONArray a = new JSONObject(stats).getJSONArray("compStats"); final List<Comp> r = new ArrayList<Comp>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i); Comp k = new Comp(); String id = o.optString("archetype");
            k.avg = o.optDouble("averagePlacement", 0); k.games = o.optInt("dataPoints"); k.id = id;
            int cut = id.indexOf('_'); k.tribe = race(cut > 0 ? id.substring(0, cut) : id);
            JSONArray d = o.optJSONArray("placementDistribution"); double all = 0, one = 0, four = 0;
            for (int q = 0; d != null && q < d.length(); q++) { JSONObject x = d.getJSONObject(q); int m = x.optInt("totalMatches"), rank = x.optInt("rank"); all += m; if (rank == 1) one += m; if (rank <= 4) four += m; }
            if (all > 0) { k.first = 100 * one / all; k.top4 = 100 * four / all; }
            JSONArray hs = o.optJSONArray("heroStats");
            for (int q = 0; hs != null && q < hs.length(); q++) { JSONObject x = hs.getJSONObject(q); k.heroes.put(base(x.optString("heroCardId")), new double[]{x.optInt("dataPoints"), x.optDouble("averagePlacement", k.avg)}); }
            JSONObject t = st.get(id); String n = t == null ? "" : t.optString("name");
            k.name = n.length() == 0 || n.startsWith("#") ? id.replace('_', ' ') : n;
            if (t != null) {
                k.power = t.optString("powerLevel"); if (k.power.startsWith("#")) k.power = "";
                String df = t.optString("difficulty").toLowerCase(Locale.ROOT); k.level = df.equals("easy") ? "Facile" : df.equals("medium") ? "Moyen" : df.equals("hard") ? "Difficile" : "";
                JSONArray cs = t.optJSONArray("cards");
                for (int j = 0; cs != null && j < cs.length(); j++) { JSONObject x = cs.getJSONObject(j); String z = x.optString("status"), y = x.optString("cardId"); if (y.length() == 0) continue; if ("CORE".equals(z)) k.core.add(y); else if ("ADDON".equals(z)) k.addon.add(y); else if ("CYCLE".equals(z)) k.cycle.add(y); }
                JSONArray tp = t.optJSONArray("tips"); if (tp != null && tp.length() > 0) k.tip = tp.getJSONObject(0).optString("whenToCommit");
            }
            if (k.games >= 300) r.add(k);
        }
        Collections.sort(r, new Comparator<Comp>() { public int compare(Comp x, Comp y) { return Double.compare(x.avg, y.avg); } });
        comps = r;
    }
    static class Info { String name = "", race = "", text = ""; int tier, atk, hp; }
    static final Map<String, Info> info = Collections.synchronizedMap(new HashMap<String, Info>());
    static String name(String id) { Info i = info.get(id); return i == null ? null : i.name; }

    /** Texte de carte lisible : sans balises ni marqueurs de mise en page. */
    static String clean(String t) { return t.replaceAll("<[^>]*>", "").replace("[x]", "").replaceAll("\\{\\d+\\}", "X").replaceAll("[$#](?=\\d)", "").replaceAll("[\\s_\u00a0]+", " ").trim(); }
    static String race(String r) {
        String[] k = {"BEAST", "Bête", "PET", "Bête", "DEMON", "Démon", "DRAGON", "Dragon", "ELEMENTAL", "Élémentaire", "MECHANICAL", "Méca", "MECH", "Méca", "MURLOC", "Murloc",
                "NAGA", "Naga", "PIRATE", "Pirate", "QUILBOAR", "Huran", "UNDEAD", "Mort-vivant", "ABERRATION", "Aberration", "ALL", "Tous types", "NEUTRAL", "Neutre"};
        for (int i = 0; i < k.length; i += 2) if (k[i].equalsIgnoreCase(r)) return k[i + 1];
        return "";
    }
    /** Changement de langue : on recharge les noms de cartes. */
    static void relabel(final Context c) { version++; if (info.isEmpty()) return; new Thread("noms") { @Override public void run() { try { loadNames(c.getApplicationContext()); } catch (Throwable t) { error = "noms : " + t; } version++; } }.start(); }
    private static synchronized void loadNames(Context c) throws Exception { names(c); }
    private static int number(JsonReader r) throws IOException { if (r.peek() == JsonToken.NUMBER) return (int) r.nextDouble(); r.skipValue(); return 0; }
    private static String string(JsonReader r) throws IOException { if (r.peek() == JsonToken.STRING) return r.nextString(); r.skipValue(); return ""; }
    private static void names(Context c) throws Exception {
        File f = new File(c.getFilesDir(), Lang.en() ? "cards-en.tsv" : "cards.tsv");
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 72 * H) {
            try {
                File t = new File(c.getFilesDir(), "cards.tmp"); Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(t), "UTF-8"));
                JsonReader r = new JsonReader(new InputStreamReader(open("https://api.hearthstonejson.com/v1/latest/" + (Lang.en() ? "enUS" : "frFR") + "/cards.json"), "UTF-8"));
                try {
                    r.beginArray();
                    while (r.hasNext()) {
                        String id = ""; Info x = new Info(); boolean bg = false; StringBuilder races = new StringBuilder(); r.beginObject();
                        while (r.hasNext()) {
                            String k = r.nextName();
                            if (k.equals("id")) id = string(r);
                            else if (k.equals("name")) x.name = string(r);
                            else if (k.equals("text")) x.text = clean(string(r));
                            else if (k.equals("techLevel")) { x.tier = number(r); bg = true; }
                            else if (k.equals("attack")) x.atk = number(r);
                            else if (k.equals("health")) x.hp = number(r);
                            else if (k.equals("race")) x.race = race(string(r));
                            else if (k.equals("races") && r.peek() == JsonToken.BEGIN_ARRAY) {
                                r.beginArray(); while (r.hasNext()) { String q = race(string(r)); if (q.length() > 0) races.append(races.length() > 0 ? " / " : "").append(q); } r.endArray();
                            } else { if (k.startsWith("battlegrounds")) bg = true; r.skipValue(); }
                        }
                        r.endObject(); if (races.length() > 0) x.race = races.toString();
                        if (id.length() > 0 && x.name.length() > 0 && (bg || id.startsWith("BG") || id.startsWith("TB_Bacon")))
                            w.write(id + "\t" + clean(x.name) + "\t" + x.tier + "\t" + x.atk + "\t" + x.hp + "\t" + x.race + "\t" + x.text + "\n");
                    }
                } finally { r.close(); w.close(); }
                swap(t, f);
            } catch (IOException e) { if (!f.exists()) throw e; }
        }
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8")); String l;
        try { while ((l = r.readLine()) != null) readCard(l); } finally { r.close(); }
    }
    static void readCard(String l) {
        String[] p = l.split("\t", -1); if (p.length < 7) return;
        Info x = new Info(); x.name = p[1]; x.tier = Integer.parseInt(p[2]); x.atk = Integer.parseInt(p[3]); x.hp = Integer.parseInt(p[4]); x.race = p[5]; x.text = p[6]; info.put(p[0], x);
    }
}
