package fr.perso.bgtracker;

import java.util.*;
import org.json.*;

/** Ce qui aurait pu etre mieux joue, partie par partie puis sur l'ensemble. Tout vient de donnees enregistrees. */
class Coach {
    static class Note { String kind, text; int turn; double weight; Note(String k, int t, double w, String s) { kind = k; turn = t; weight = w; text = s; } }
    private static double sum(JSONArray b) { double r = 0; for (int i = 0; b != null && i < b.length(); i++) { String[] p = b.optString(i).split("[| /]"); if (p.length > 2) try { r += Integer.parseInt(p[1]) + Integer.parseInt(p[2]); } catch (NumberFormatException ignored) { } } return r; }
    static List<Integer> turns(JSONObject g) { List<Integer> r = new ArrayList<Integer>(); JSONObject t = g.optJSONObject("turns"); if (t != null) for (Iterator<String> i = t.keys(); i.hasNext();) r.add(Integer.parseInt(i.next())); Collections.sort(r); return r; }
    private static String card(String id, String fallback) { String n = Stats.name(id); return n == null ? fallback.length() > 0 ? fallback : id : n; }

    static List<Note> notes(JSONObject g) {
        List<Note> r = new ArrayList<Note>(); JSONObject h = g.optJSONObject("hero"); double[] v = best(h, true);
        if (v != null && v[1] - v[0] >= 0.25) r.add(new Note("héros", 0, 1 + v[1] - v[0], String.format(Locale.FRANCE, "%s finit %.2f en moyenne, contre %.2f pour %s que tu as pris.", name(h, true, true), v[0], v[1], name(h, true, false))));
        for (int n : turns(g)) {
            JSONObject t = g.optJSONObject("turns").optJSONObject("" + n); JSONArray p = t.optJSONArray("picks");
            for (int i = 0; p != null && i < p.length(); i++) { JSONObject o = p.optJSONObject(i); v = best(o, false); if (v != null && v[0] - v[1] >= 0.8) r.add(new Note("choix", n, v[0] - v[1], name(o, false, true) + " semblait meilleur que " + name(o, false, false) + " : " + reason(o))); }
            JSONObject of = t.optJSONObject("offers"); if (of != null) { String id = null; double s = 0; for (Iterator<String> i = of.keys(); i.hasNext();) { String k = i.next(); JSONObject o = of.optJSONObject(k); if (!o.optBoolean("got") && o.optDouble("score") > s && (o.optBoolean("triple") || o.optDouble("score") >= 2)) { s = o.optDouble("score"); id = k; } }
                if (id != null) { JSONObject o = of.optJSONObject(id); JSONArray w = o.optJSONArray("why"); r.add(new Note(o.optBoolean("triple") ? "triple" : "carte", n, s * 0.6, card(id, o.optString("name")) + " était en vente et tu ne l'as pas prise. " + (w == null || w.length() == 0 ? "" : w.optString(0)))); } }
            int a = t.optInt("tier0"), b = t.optInt("tier1"); double pc = t.optDouble("pct", -1);
            if (pc >= 65 && b == a) r.add(new Note("taverne", n, 0.8 + (pc - 65) / 40, String.format(Locale.FRANCE, "Tu es resté en taverne %d, alors que %.0f %% des joueurs montent à ce tour.", a, pc)));
            else if (pc >= 0 && pc <= 12 && b > a && t.optJSONObject("fight") != null && t.optJSONObject("fight").optInt("result") < 0) r.add(new Note("taverne", n, 1, String.format(Locale.FRANCE, "Tu es monté en taverne %d, ce que seuls %.0f %% des joueurs font si tôt, puis tu as perdu %d PV.", b, pc, t.optJSONObject("fight").optInt("damage"))));
            int go = t.optInt("gold"); if (go >= 2 && n >= 3 && t.has("fight")) r.add(new Note("or", n, 0.4 + go * 0.2, "Tu as laissé " + go + " or non dépensés."));
            JSONObject f = t.optJSONObject("fight"); if (f != null && f.optDouble("gain", 0) >= 5) { StringBuilder o = new StringBuilder(); JSONArray q = f.optJSONArray("order"); for (int i = 0; q != null && i < q.length(); i++) o.append(i > 0 ? ", " : "").append(card(q.optString(i), "")); r.add(new Note("placement", n, f.optDouble("gain") / 8, String.format(Locale.FRANCE, "Un autre ordre donnait %.0f %% de victoire au lieu de %.0f %% : %s.", f.optDouble("betterWon"), f.optDouble("won"), o))); }
        }
        for (int n : turns(g)) { JSONObject t = g.optJSONObject("turns").optJSONObject("" + n), e = t.optJSONObject("foe"); if (n < 6 || e == null || t.optJSONArray("board") == null) continue; double a = sum(t.optJSONArray("board")), b = sum(e.optJSONArray("b")); if (a >= 0.65 * b) continue;
            r.add(new Note("croissance", n, 2.6, String.format(Locale.FRANCE, "La partie t'échappe ici : ton plateau fait %.0f de stats, celui d'en face %.0f. Il te fallait une carte qui grossit chaque tour, trouvée un ou deux tours plus tôt.", a, b))); break; }
        Collections.sort(r, new Comparator<Note>() { public int compare(Note x, Note y) { return Double.compare(y.weight, x.weight); } }); return r;
    }
    /** {meilleur score, score choisi} ; pour un heros, plus bas = mieux. */
    private static double[] best(JSONObject c, boolean low) {
        if (c == null || !c.has("chosen")) return null; JSONArray o = c.optJSONArray("options"); double b = low ? 99 : -99, mine = Double.NaN;
        for (int i = 0; o != null && i < o.length(); i++) { JSONObject x = o.optJSONObject(i); if (!x.has("score")) continue; double s = x.optDouble("score"); if (low ? s < b : s > b) b = s; if (x.optString("id").equals(c.optString("chosen"))) mine = s; }
        return Double.isNaN(mine) ? null : new double[]{b, mine};
    }
    private static JSONObject top(JSONObject c, boolean low) { JSONArray o = c.optJSONArray("options"); JSONObject r = null; for (int i = 0; i < o.length(); i++) { JSONObject x = o.optJSONObject(i); if (x.has("score") && (r == null || (low ? x.optDouble("score") < r.optDouble("score") : x.optDouble("score") > r.optDouble("score")))) r = x; } return r; }
    private static String name(JSONObject c, boolean low, boolean best) { return best ? top(c, low).optString("name") : c.optString("chosenName"); }
    private static String reason(JSONObject c) { JSONArray w = top(c, false).optJSONArray("why"); return w == null || w.length() == 0 ? "" : w.optString(0); }

    /** Une ligne par tour pour refaire la partie. */
    static List<String> timeline(JSONObject g) {
        List<String> r = new ArrayList<String>(); JSONObject h = g.optJSONObject("hero"); if (h != null && h.has("chosen")) r.add("Héros : " + h.optString("chosenName"));
        for (int n : turns(g)) {
            JSONObject t = g.optJSONObject("turns").optJSONObject("" + n); StringBuilder b = new StringBuilder("Tour " + n); if (t.has("tier1")) b.append(" · ★").append(t.optInt("tier1")).append(t.optInt("tier1") > t.optInt("tier0") ? " (montée)" : "").append(" · ").append(t.optInt("hp")).append(" PV");
            JSONArray p = t.optJSONArray("picks"); for (int i = 0; p != null && i < p.length(); i++) if (p.optJSONObject(i).has("chosen")) b.append("\n   Choix : ").append(p.optJSONObject(i).optString("chosenName"));
            JSONObject f = t.optJSONObject("fight"); if (f != null) { b.append("\n   ").append(f.optInt("result") > 0 ? "Gagné, +" + f.optInt("damage") : f.optInt("result") < 0 ? "Perdu, −" + f.optInt("damage") : "Égalité").append(" contre ").append(f.optString("opp")); if (f.has("won")) b.append(String.format(Locale.FRANCE, " (victoire prévue à %.0f %%)", f.optDouble("won"))); }
            r.add(b.toString());
        }
        return r;
    }
    /** Habitudes sur plusieurs parties : les plus frequentes d'abord. */
    static List<String> trends(List<JSONObject> games) {
        Map<String, Integer> n = new HashMap<String, Integer>(), in = new HashMap<String, Integer>(); int left = 0, turns = 0, fights = 0; double got = 0, exp = 0;
        for (JSONObject g : games) {
            Set<String> seen = new HashSet<String>(); for (Note x : notes(g)) { n.put(x.kind, (n.containsKey(x.kind) ? n.get(x.kind) : 0) + 1); if (seen.add(x.kind)) in.put(x.kind, (in.containsKey(x.kind) ? in.get(x.kind) : 0) + 1); }
            for (int t : turns(g)) { JSONObject o = g.optJSONObject("turns").optJSONObject("" + t), f = o.optJSONObject("fight"); if (t >= 3 && f != null && o.has("gold")) { left += o.optInt("gold"); turns++; } if (f != null && f.has("won")) { fights++; got += f.optInt("result") > 0 ? 1 : f.optInt("result") == 0 ? 0.5 : 0; exp += (f.optDouble("won") + f.optDouble("tied") / 2) / 100; } }
        }
        final Map<String, Integer> w = n; List<String> k = new ArrayList<String>(n.keySet()), r = new ArrayList<String>(); Collections.sort(k, new Comparator<String>() { public int compare(String a, String b) { return w.get(b) - w.get(a); } });
        for (String x : k) { int c = n.get(x), g = in.get(x); if (x.equals("or")) continue; String s = c > 1 ? "s" : "", where = " (" + g + " partie" + (g > 1 ? "s" : "") + " sur " + games.size() + ")";
            r.add(x.equals("taverne") ? "Taverne : " + c + " montée" + s + " à revoir" + where + "." : x.equals("placement") ? "Placement : " + c + " combat" + s + " avec un meilleur ordre possible" + where + "." : x.equals("croissance") ? "Croissance : ton plateau décroche en milieu de partie" + where + "." : x.equals("carte") ? "Cartes fortes laissées : " + c + where + "." : x.equals("triple") ? "Triples laissés passer : " + c + where + "." : x.equals("choix") ? "Découvertes : " + c + " choix discutable" + s + where + "." : "Héros : " + c + " fois, un héros proposé avait une nette meilleure moyenne" + where + "."); }
        if (turns > 0 && left / (double) turns >= 0.3) r.add(String.format(Locale.FRANCE, "Or : tu laisses %.1f or par tour en moyenne.", left / (double) turns));
        if (fights >= 5) r.add(String.format(Locale.FRANCE, "Chance en combat : %.1f points pour %.1f attendus sur %d combats.", got, exp, fights)); return r;
    }
}
