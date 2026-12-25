package fr.perso.bgtracker;

import java.util.*;
import org.json.*;

/** Oriente vers une compo et explique chaque carte conseillee. Chaque raison vient d'une donnee precise. */
class Advisor {
    static class Turn { double sum; int n; }
    static class Impact { Map<Integer, Turn> turns = new HashMap<Integer, Turn>(); }
    static class Tip { String cardId, name; double score; List<String> why = new ArrayList<String>(); boolean triple; }
    static class Way { Stats.Comp comp; double score; int have; boolean firm; List<String> why = new ArrayList<String>(); }
    static class Plan { List<Way> ways = new ArrayList<Way>(); List<Tip> shop = new ArrayList<Tip>(), options = new ArrayList<Tip>(); }

    static volatile Map<String, Impact> cards = new HashMap<String, Impact>();

    static void parse(String json) throws JSONException {
        Map<String, Impact> m = new HashMap<String, Impact>(); JSONArray a = new JSONObject(json).getJSONArray("cardStats");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i); Impact x = new Impact(); JSONArray t = o.optJSONArray("turnStats");
            for (int j = 0; t != null && j < t.length(); j++) {
                JSONObject q = t.getJSONObject(j); Turn k = new Turn(); k.n = q.optInt("totalPlayed"); double v = q.optDouble("averagePlacement", Double.NaN);
                if (k.n > 0 && !Double.isNaN(v)) { k.sum = v * k.n; x.turns.put(q.optInt("turn"), k); }
            }
            m.put(o.optString("cardId"), x);
        }
        cards = m;
    }
    /** Parties et placement cumule autour d'un tour (tour precedent, tour, suivant). */
    private static double[] near(Impact x, int turn) { double s = 0, n = 0; for (int t = turn - 1; t <= turn + 1; t++) { Turn k = x.turns.get(t); if (k != null) { s += k.sum; n += k.n; } } return new double[]{s, n}; }
    /** Places gagnees par rapport aux autres cartes du meme niveau jouees au meme moment. NaN = pas assez de parties. */
    private static final Map<String, Double> done = new HashMap<String, Double>(); private static Object from;
    static synchronized double impact(String id, int turn) { if (from != cards) { done.clear(); from = cards; } String k = id + "/" + turn; Double v = done.get(k); if (v == null) done.put(k, v = impact0(id, turn)); return v; }
    private static double impact0(String id, int turn) {
        Impact x = cards.get(id); if (x == null) return Double.NaN; int tier = tier(id); // sans niveau : comparee a toutes les cartes
        double[] me = near(x, turn); if (me[1] < 200) return Double.NaN; double s = 0, n = 0;
        for (Map.Entry<String, Impact> e : cards.entrySet()) { if (tier > 0 && tier(e.getKey()) != tier || e.getKey().equals(id)) continue; double[] v = near(e.getValue(), turn); s += v[0]; n += v[1]; }
        return n < 1000 ? Double.NaN : s / n - me[0] / me[1];
    }
    private static int tier(String id) { Stats.Info c = Stats.info.get(id); return c == null ? 0 : c.tier; }
    private static boolean has(GameTracker.State s, String id) { return s.mine.containsKey(id) || s.golden.contains(id); }
    static Map<String, Integer> families(GameTracker.State s) {
        Map<String, Integer> r = new HashMap<String, Integer>(); Set<String> ids = new HashSet<String>(s.mine.keySet()); ids.addAll(s.golden);
        for (String id : ids) { Stats.Info x = Stats.info.get(id); if (x == null || x.race.length() == 0) continue; int n = (s.mine.containsKey(id) ? s.mine.get(id) : 0) + (s.golden.contains(id) ? 1 : 0); for (String f : x.race.split(" / ")) r.put(f, (r.containsKey(f) ? r.get(f) : 0) + n); }
        return r;
    }

    static Plan plan(GameTracker.State s, SimView.Data d, List<String> pins, String previous) {
        Plan p = new Plan(); Map<String, Integer> fam = families(s);
        for (Stats.Comp k : Stats.comps) {
            if (!Review.available(k, d)) continue;
            Way w = new Way(); w.comp = k; int add = 0; for (String id : k.core) if (has(s, id)) w.have++; for (String id : k.addon) if (has(s, id)) add++;
            int same = fam.containsKey(k.tribe) ? fam.get(k.tribe) : 0; boolean pin = pins.contains(k.id);
            double mid = s.turn >= 5 ? 1.35 : 1; w.score = 4.5 - Stats.rank(k, s.myHeroCard, d) + (s.turn >= 5 && w.have == 0 && same < 2 ? -0.5 : 0) + mid * ( 0.55 * Math.min(4, w.have) + 0.2 * Math.min(3, add) + 0.3 * Math.min(4, same)) + (pin ? 0.6 : 0) + (k.id.equals(previous) ? 0.25 : 0);
            w.firm = w.have >= 2 || w.have >= 1 && same >= 3;
            if (w.have > 0) w.why.add("tu as déjà " + w.have + " carte" + (w.have > 1 ? "s" : "") + " clé" + (w.have > 1 ? "s" : "") + " sur " + k.core.size());
            if (same >= 2) w.why.add("tu as " + same + " serviteurs " + k.tribe);
            double fit = Stats.fit(k, s.myHeroCard); w.why.add(String.format(Locale.FRANCE, k.heroes.containsKey(Stats.base(s.myHeroCard)) ? "elle finit %.1f en moyenne avec ton héros" : "elle finit %.1f en moyenne", fit));
            if (k.tribe.length() > 0 && d.tribes.contains(k.tribe)) w.why.add("sa famille est dans la partie");
            if (pin) w.why.add("tu la suis");
            p.ways.add(w);
        }
        Collections.sort(p.ways, new Comparator<Way>() { public int compare(Way a, Way b) { return Double.compare(b.score, a.score); } });
        while (p.ways.size() > 3) p.ways.remove(p.ways.size() - 1);
        for (GameTracker.ShopCard c : s.shop) p.shop.add(tip(c, s, p.ways, fam)); for (GameTracker.ShopCard c : s.options) p.options.add(tip(c, s, p.ways, fam));
        if (!p.options.isEmpty() && !Graph.nodes.isEmpty() && s.turn >= 4) { Set<String> ids = new LinkedHashSet<String>(s.golden); ids.addAll(s.mine.keySet()); Graph.Board b = Engine.graph(s, ids); double scale = 0.12 * Engine.expected(s, s.turn + 1); for (Tip t : p.options) { double g = b.gain(Stats.base(t.cardId)) / scale; if (g < 0.05) continue; t.score += Math.min(1.8, 1.1 * g); String y = b.why(Stats.base(t.cardId)); if (g >= 0.25 && y.length() > 0) t.why.add(0, y); } }
        Comparator<Tip> o = new Comparator<Tip>() { public int compare(Tip a, Tip b) { return Double.compare(b.score, a.score); } }; Collections.sort(p.shop, o); Collections.sort(p.options, o); return p;
    }
    static double tipScore(String id, GameTracker.State s, List<Way> ways) { GameTracker.ShopCard c = new GameTracker.ShopCard(); c.cardId = id; return tip(c, s, ways, families(s)).score; }
    static Tip tip(GameTracker.ShopCard c, GameTracker.State s, List<Way> ways, Map<String, Integer> fam) {
        Tip t = new Tip(); String id = c.cardId.endsWith("_G") ? c.cardId.substring(0, c.cardId.length() - 2) : c.cardId; t.cardId = id; String n = Stats.name(id); t.name = c.name.length() > 0 ? c.name : n == null ? id : n; Stats.Info x = Stats.info.get(id);
        int own = s.mine.containsKey(id) ? s.mine.get(id) : 0;
        if (own >= 2) { t.triple = true; t.score += 3; t.why.add("Complète un triple."); } else if (own == 1) { t.score += 0.5; t.why.add("Tu en as déjà une : il en manquera une pour le triple."); }
        for (int i = 0; i < ways.size(); i++) {
            Way w = ways.get(i); boolean core = w.comp.core.contains(id), add = w.comp.addon.contains(id); if (!core && !add) continue; double f = i == 0 ? w.firm ? 1.3 : 1 : 0.4; boolean mine = has(s, id);
            t.score += (core ? 2 : 0.9) * f * (mine ? 0.4 : 1); t.why.add((core ? "Carte clé" : "Complément") + " de " + w.comp.name + (mine ? ", que tu as déjà." : core && w.have + 1 >= 2 ? " : tu passerais à " + (w.have + 1) + " sur " + w.comp.core.size() + "." : "."));
        }
        if (x != null && x.race.length() > 0) { int best = 0; String b = ""; for (String f : x.race.split(" / ")) if (fam.containsKey(f) && fam.get(f) > best) { best = fam.get(f); b = f; } if (best >= 2) { t.score += 0.12 * Math.min(5, best); t.why.add("Va avec tes " + best + " serviteurs " + b + "."); } }
        String who = Stats.powers.get(id); Stats.Hero h = who == null ? null : Stats.hero(who);
        if (h != null) { // pouvoir heroique : on juge par les resultats du heros qui le possede
            t.score += Math.max(-1.5, Math.min(1.5, (Stats.mean - h.avg) * 2)); String hn = Stats.name(who);
            t.why.add(String.format(Locale.FRANCE, "Pouvoir de %s, qui finit %.2f en moyenne (tous héros : %.2f), soit une note %s.", hn == null ? "ce héros" : hn, h.avg, Stats.mean, Stats.tier(h.avg)));
        }
        double v = h != null ? Double.NaN : impact(id, s.turn); String among = tier(id) > 0 ? "les autres cartes de son niveau." : "les autres cartes jouées à ce moment.";
        if (!Double.isNaN(v)) { t.score += Math.max(-1, Math.min(1, v * 1.5)); if (Math.abs(v) >= 0.1) t.why.add(String.format(Locale.FRANCE, v > 0 ? "Jouée vers ce tour, elle finit %.1f place mieux que " + among : "Jouée vers ce tour, elle finit %.1f place moins bien que " + among, Math.abs(v))); }
        if (t.why.isEmpty()) t.why.add(cards.containsKey(id) ? "Rien de particulier pour ton plateau." : "Pas de statistiques sur cette carte.");
        return t;
    }
}
