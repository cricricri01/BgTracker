package fr.perso.bgtracker;

import java.util.*;
import org.json.*;

/** Quand monter la taverne : ce que font les joueurs du meme heros, au meme tour et au meme niveau (Firestone). */
class Tavern {
    static class Timing { double reached; int median; Map<Integer, Double> turns = new HashMap<Integer, Double>(); }
    static class Hero { Map<Integer, Timing> tiers = new TreeMap<Integer, Timing>(); Map<String, int[]> share = new HashMap<String, int[]>(); }
    static class Cell { int turn, tier, stay; String hp, strength, hero, verdict; double delta; }
    static class Advice { double percent; boolean heroData; String verdict = ""; double delta, score; List<String> why = new ArrayList<String>(); }

    static volatile Map<String, Hero> heroes = new HashMap<String, Hero>(); static volatile Hero all; static volatile List<Cell> cells = new ArrayList<Cell>();

    static void parse(String json) throws JSONException {
        JSONObject o = new JSONObject(json); Map<String, Hero> m = new HashMap<String, Hero>(); JSONArray a = o.getJSONArray("heroStats");
        for (int i = 0; i < a.length(); i++) m.put(Stats.base(a.getJSONObject(i).optString("heroCardId")), hero(a.getJSONObject(i)));
        List<Cell> l = new ArrayList<Cell>(); JSONArray d = o.optJSONArray("decisions"); // absent de certaines versions du fichier
        for (int i = 0; d != null && i < d.length(); i++) {
            JSONObject x = d.getJSONObject(i); Cell c = new Cell(); c.turn = x.optInt("turn"); c.tier = x.optInt("tier"); c.stay = x.optInt("turnsOnTier"); c.hp = x.optString("hp"); c.strength = x.optString("strength");
            c.hero = x.has("heroCardId") ? Stats.base(x.optString("heroCardId")) : ""; c.verdict = x.optString("verdict"); c.delta = x.optDouble("delta", 0); l.add(c);
        }
        heroes = m; cells = l; all = o.has("baseline") ? hero(o.getJSONObject("baseline")) : null;
    }
    private static Hero hero(JSONObject o) throws JSONException {
        Hero h = new Hero(); JSONArray t = o.optJSONArray("tiers"), s = o.optJSONArray("levelShare");
        for (int i = 0; t != null && i < t.length(); i++) {
            JSONObject x = t.getJSONObject(i); Timing k = new Timing(); k.reached = x.optDouble("reachedPercent", 0) / 100; k.median = x.optInt("medianTurn"); JSONArray d = x.optJSONArray("turnDistribution");
            for (int j = 0; d != null && j < d.length(); j++) k.turns.put(d.getJSONObject(j).optInt("turn"), d.getJSONObject(j).optDouble("percent", 0) / 100); // part des joueurs ayant atteint ce niveau
            h.tiers.put(x.optInt("tier"), k);
        }
        for (int i = 0; s != null && i < s.length(); i++) { JSONObject x = s.getJSONObject(i); h.share.put(x.optInt("turn") + "|" + x.optInt("tier") + "|" + x.optString("hp"), new int[]{x.optInt("leveled"), x.optInt("total")}); }
        return h;
    }
    /** Part des joueurs qui montent a ce tour parmi ceux encore au niveau "tier". */
    private static double rate(Hero h, int turn, int tier, String hp) {
        if (h == null) return -1;
        int[] v = h.share.get(turn + "|" + tier + "|" + hp); if (v != null && v[1] >= 40) return v[0] / (double) v[1];
        int up = 0, n = 0; for (String b : new String[]{"high", "mid", "low"}) { v = h.share.get(turn + "|" + tier + "|" + b); if (v != null) { up += v[0]; n += v[1]; } }
        if (n >= 40) return up / (double) n;
        Timing next = h.tiers.get(tier + 1), cur = h.tiers.get(tier); if (next == null) return -1;
        double here = tier == 1 ? 1 : 0, gone = 0; if (tier > 1 && cur == null) return -1;
        if (tier > 1) for (Map.Entry<Integer, Double> e : cur.turns.entrySet()) if (e.getKey() < turn) here += e.getValue() * cur.reached;
        for (Map.Entry<Integer, Double> e : next.turns.entrySet()) if (e.getKey() < turn) gone += e.getValue() * next.reached;
        boolean later = false; for (Map.Entry<Integer, Double> e : next.turns.entrySet()) if (e.getKey() >= turn && e.getValue() > 0) later = true;
        if (!later) return -1; // plus personne ne monte apres : pas une vraie decision
        double left = here - gone, now = (next.turns.containsKey(turn) ? next.turns.get(turn) : 0) * next.reached;
        return left < 0.03 ? -1 : Math.max(0, Math.min(1, now / left));
    }
    static double[] rates(Hero h, int tier, int hp) { double[] r = new double[TavernChart.LAST + 1]; for (int t = 0; t < r.length; t++) r[t] = t < TavernChart.FIRST ? -1 : rate(h, t, tier, hp > 25 ? "high" : hp >= 12 ? "mid" : "low"); return r; }
    /** reachedAt : tour ou le niveau actuel a ete atteint, -1 si inconnu. */
    static Advice advise(String heroId, int turn, int tier, int hp, int reachedAt) {
        if (tier < 1 || tier >= 6 || turn < 2) return null;
        String b = hp > 25 ? "high" : hp >= 12 ? "mid" : "low", id = Stats.base(heroId); Advice r = new Advice();
        double p = rate(heroes.get(id), turn, tier, b); r.heroData = p >= 0; if (p < 0) p = rate(all, turn, tier, b); if (p < 0) return null;
        r.percent = 100 * p; int stay = reachedAt < 0 ? 0 : Math.min(3, turn - reachedAt), best = -1;
        for (Cell c : cells) {
            if (c.turn != turn || c.tier != tier || c.verdict.equals("not-enough-data") || c.strength.length() > 0) continue;
            if (c.stay > 0 && c.stay != stay || c.hp.length() > 0 && !c.hp.equals(b) || c.hero.length() > 0 && !c.hero.equals(id)) continue;
            int k = (c.hero.length() > 0 ? 8 : 0) + (c.hp.length() > 0 ? 2 : 0) + (c.stay > 0 ? 1 : 0); if (k > best) { best = k; r.verdict = c.verdict; r.delta = c.delta; }
        }
        return r;
    }
    /** "T2 tour 2 · T3 tour 5 ..." : tour median de chaque niveau pour ce heros. */
    static String curve(String heroId) {
        Hero h = heroes.get(Stats.base(heroId)); if (h == null) h = all; if (h == null) return ""; StringBuilder s = new StringBuilder();
        for (Map.Entry<Integer, Timing> e : h.tiers.entrySet()) if (e.getValue().reached >= 0.2) s.append(s.length() > 0 ? " · " : "").append("★").append(e.getKey()).append(" tour ").append(e.getValue().median);
        return s.toString();
    }
}
