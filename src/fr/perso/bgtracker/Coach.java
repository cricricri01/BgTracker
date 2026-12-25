package fr.perso.bgtracker;

import java.util.*;
import org.json.*;

/** Ce qui aurait pu etre mieux joue, partie par partie puis sur l'ensemble. Tout vient de donnees enregistrees. */
class Coach {
    static class Note { String kind, text; int turn; double weight; Note(String k, int t, double w, String s) { kind = k; turn = t; weight = w; text = s; } }
    private static double sum(JSONArray b) { double r = 0; for (int i = 0; b != null && i < b.length(); i++) { String[] p = b.optString(i).split("[| /]"); if (p.length > 2) try { r += Integer.parseInt(p[1]) + Integer.parseInt(p[2]); } catch (NumberFormatException ignored) { } } return r; }
    static List<Integer> turns(JSONObject g) { List<Integer> r = new ArrayList<Integer>(); JSONObject t = g.optJSONObject("turns"); if (t != null) for (Iterator<String> i = t.keys(); i.hasNext();) r.add(Integer.parseInt(i.next())); Collections.sort(r); return r; }
    private static String card(String id, String fallback) { String n = Stats.name(id); return n == null ? fallback.length() > 0 ? fallback : id : n; }

    private static JSONObject day(JSONObject g, int n) { return g.optJSONObject("turns").optJSONObject("" + n); }
    private static int number(String text, String before) { int i = text.indexOf(before); if (i < 0) return 0; int r = 0; for (i += before.length(); i < text.length() && Character.isDigit(text.charAt(i)); i++) r = r * 10 + text.charAt(i) - '0'; return r; }
    /** Une raison solide : triple, compo deja bien lancee, ou famille majoritaire sur le plateau. */
    private static String firm(JSONObject o) { JSONArray w = o == null ? null : o.optJSONArray("why"); for (int i = 0; w != null && i < w.length(); i++) { String x = w.optString(i); if (x.contains("triple") || number(x, "tu passerais à ") >= 3 || number(x, "Va avec tes ") >= 4) return x; } return w == null || w.length() == 0 ? "" : w.optString(0); }
    private static boolean solid(JSONObject o) { if (o == null) return false; if (o.optBoolean("triple")) return true; JSONArray w = o.optJSONArray("why"); for (int i = 0; w != null && i < w.length(); i++) { String x = w.optString(i); if (number(x, "tu passerais à ") >= 3 || number(x, "Va avec tes ") >= 4) return true; } return false; }
    private static String order(JSONObject f) { StringBuilder o = new StringBuilder(); JSONArray q = f.optJSONArray("order"); for (int i = 0; q != null && i < q.length(); i++) o.append(i > 0 ? ", " : "").append(card(q.optString(i), "")); return o.toString(); }
    /** Reproches qui tiennent debout : un ecart net, une consequence visible, et rien sur ce qui a fini par gagner. Le plus utile d'abord. */
    static List<Note> notes(JSONObject g) {
        List<Note> r = new ArrayList<Note>(); int place = g.optInt("place"); boolean good = place > 0 && place <= 2, bad = place == 0 || place >= 5; List<Integer> l = turns(g); JSONObject h = g.optJSONObject("hero"); double[] v = best(h, true);
        if (bad && v != null && v[1] - v[0] >= 0.35) r.add(new Note("héros", 0, 0.6 + v[1] - v[0], String.format(Locale.FRANCE, "%s finit %.2f en moyenne, contre %.2f pour %s que tu as pris.", name(h, true, true), v[0], v[1], name(h, true, false))));
        int gold = 0, most = 0, when = 0;
        for (int n : l) {
            JSONObject t = day(g, n), f = t.optJSONObject("fight"); int res = f == null ? 0 : f.optInt("result"), dmg = f == null ? 0 : f.optInt("damage"); boolean lost = f != null && res < 0;
            JSONArray p = t.optJSONArray("picks"); for (int i = 0; !good && p != null && i < p.length(); i++) { JSONObject o = p.optJSONObject(i); v = best(o, false); if (v != null && v[0] - v[1] >= 1 && solid(top(o, false))) r.add(new Note("choix", n, 0.8 * (v[0] - v[1]), name(o, false, true) + " semblait meilleur que " + name(o, false, false) + " : " + firm(top(o, false)))); }
            JSONObject of = t.optJSONObject("offers"); if (of != null && !good && lost) { String id = null; double s = 0; for (Iterator<String> i = of.keys(); i.hasNext();) { String k = i.next(); JSONObject o = of.optJSONObject(k); if (!o.optBoolean("got") && o.optDouble("score") > s && solid(o) && (o.optBoolean("triple") || bad && o.optDouble("score") >= 2)) { s = o.optDouble("score"); id = k; } }
                if (id != null) { JSONObject o = of.optJSONObject(id); r.add(new Note(o.optBoolean("triple") ? "triple" : "carte", n, s * 0.5, card(id, o.optString("name")) + " était en vente et tu ne l'as pas prise. " + firm(o))); } }
            int a = t.optInt("tier0"), b = t.optInt("tier1"); double pc = t.optDouble("pct", -1); JSONObject nx = l.contains(n + 1) ? day(g, n + 1) : null; boolean soon = nx != null && nx.optInt("tier1") > b;
            if (bad && lost && pc >= 78 && b == a && (!soon || pc >= 88)) r.add(new Note("taverne", n, 0.7 + (pc - 78) / 40, String.format(Locale.FRANCE, "Tu es resté en taverne %d, alors que %.0f %% des joueurs montent à ce tour.", a, pc)));
            else if (!good && pc >= 0 && pc <= 12 && b > a && lost && dmg >= 6) r.add(new Note("taverne", n, 1, String.format(Locale.FRANCE, "Tu es monté en taverne %d, ce que seuls %.0f %% des joueurs font si tôt, puis tu as perdu %d PV.", b, pc, dmg)));
            int go = t.optInt("gold"); if (go >= 3 && n >= 4 && f != null) { gold += go; if (go > most) { most = go; when = n; } }
            if (f != null && res <= 0 && f.optDouble("gain", 0) >= 10 && f.optDouble("betterWon") >= 25 && f.optDouble("won") < 60) r.add(new Note("placement", n, f.optDouble("gain") / 14 + dmg / 12.0, String.format(Locale.FRANCE, "Un autre ordre donnait %.0f %% de victoire au lieu de %.0f %% : %s.", f.optDouble("betterWon"), f.optDouble("won"), order(f))));
            JSONArray st = t.optJSONArray("steps"); JSONObject wrong = null; for (int i = 0; st != null && i < st.length(); i++) { JSONObject x = st.optJSONObject(i); if (x.optInt("lv") == 4 && x.has("vt") && (wrong == null || x.optDouble("loss") > wrong.optDouble("loss"))) wrong = x; } if (wrong != null) { JSONObject x = wrong; r.add(new Note("coup", n, 1.2 + Math.min(2, x.optDouble("loss") / 4), (x.optString("k").equals("sell") ? "Tu vends " : x.optString("k").equals("buy") ? "Tu achètes " : x.optString("k").equals("pick") ? "Tu choisis " : "") + card(x.optString("id"), x.optString("n")) + ". " + x.optString("vt"))); }
        }
        if (gold >= 4) r.add(new Note("or", when, 0.5 + gold * 0.08, "Tu as laissé " + most + " or non dépensés" + (gold > most ? ", et " + gold + " en tout sur la partie." : ".")));
        if (place == 0 || place >= 4) for (int n : l) { JSONObject t = day(g, n), e = t.optJSONObject("foe"), f = t.optJSONObject("fight"); if (n < 6 || e == null || f == null || f.optInt("result") >= 0 || t.optJSONArray("board") == null) continue; double a = sum(t.optJSONArray("board")), b = sum(e.optJSONArray("b")); if (a >= 0.65 * b) continue; int left = 0, down = 0; for (int k : l) if (k > n) { JSONObject y = day(g, k).optJSONObject("fight"); if (y != null) { left++; if (y.optInt("result") < 0) down++; } } if (left > 0 && down * 2 < left) continue; // la suite s'est bien passee
            r.add(new Note("croissance", n, 2.6, String.format(Locale.FRANCE, "À partir d'ici ton plateau ne suit plus : %.0f de stats contre %.0f en face. La carte qui grossit chaque tour est arrivée trop tard.", a, b))); break; }
        Collections.sort(r, new Comparator<Note>() { public int compare(Note x, Note y) { return Double.compare(y.weight, x.weight); } }); return r;
    }
    /** Ce qui a marche : serie de victoires, tour ou le plateau decolle, combat vole. */
    static List<Note> good(JSONObject g) {
        List<Note> r = new ArrayList<Note>(); List<Integer> l = turns(g); int run = 0, best = 0, end = 0; double old = 0, jump = 0; int at = 0; double from = 0, to = 0;
        for (int n : l) { JSONObject t = day(g, n), f = t.optJSONObject("fight"); if (f == null) continue; if (f.optInt("result") > 0) { if (++run > best) { best = run; end = n; } } else run = 0;
            double a = sum(t.optJSONArray("board")); if (n >= 5 && old >= 20 && a > old && f.optInt("result") >= 0) { double k = a / old * Math.min(1, (a - old) / Engine.curve(n)); if (k > jump) { jump = k; at = n; from = old; to = a; } } if (a > 0) old = a;
            if (f.optInt("result") > 0 && f.has("won") && f.optDouble("won") <= 25) r.add(new Note("chance", n, 1, String.format(Locale.FRANCE, "Combat gagné contre %s avec seulement %.0f %% de chances.", f.optString("opp"), f.optDouble("won")))); }
        if (at > 0 && to >= 1.5 * from) { StringBuilder b = new StringBuilder(); JSONArray st = day(g, at).optJSONArray("steps"); Set<String> seen = new LinkedHashSet<String>(), board = new HashSet<String>(); JSONArray bd = day(g, at).optJSONArray("board"); for (int i = 0; bd != null && i < bd.length(); i++) board.add(Engine.base(bd.optString(i).split("[* ]")[0])); for (int i = 0; st != null && i < st.length(); i++) { JSONObject x = st.optJSONObject(i); String k = x.optString("k"); if ((k.equals("buy") || k.equals("pick")) && board.contains(Engine.base(x.optString("id")))) seen.add(card(x.optString("id"), x.optString("n"))); } for (String x : seen) if (b.length() < 60) b.append(b.length() > 0 ? ", " : "").append(x);
            r.add(new Note("envol", at, 3, String.format(Locale.FRANCE, "Ton plateau passe de %.0f à %.0f de stats en un tour", from, to) + (b.length() > 0 ? ". Arrivées ce tour : " + b + "." : "."))); }
        if (best >= 3) r.add(new Note("série", end, 2, best + " combats gagnés de suite, du tour " + (end - best + 1) + " au tour " + end + "."));
        Collections.sort(r, new Comparator<Note>() { public int compare(Note x, Note y) { return Double.compare(y.weight, x.weight); } }); return r;
    }
    /** La partie en une phrase. */
    static String story(JSONObject g) {
        int w = 0, n = 0, bad = 0, worst = 0, dmg = 0; for (int t : turns(g)) { JSONObject f = day(g, t).optJSONObject("fight"); if (f == null) continue; n++; if (f.optInt("result") > 0) w++; if (f.optInt("result") < 0) { if (f.optDouble("won", 0) >= 60) bad++; if (f.optInt("damage") > dmg) { dmg = f.optInt("damage"); worst = t; } } } if (n == 0) return "";
        return (w == 0 ? "Aucun combat gagné" : w == 1 ? "1 combat gagné" : w + " combats gagnés") + " sur " + n + "." + (dmg >= 8 ? " Plus grosse claque au tour " + worst + " : " + dmg + " PV." : "") + (bad > 0 ? " " + bad + (bad > 1 ? " défaites" : " défaite") + " alors que tu étais favori : malchance." : "");
    }
    /** {meilleur score, score choisi} ; pour un heros, plus bas = mieux. */
    private static double[] best(JSONObject c, boolean low) {
        if (c == null || !c.has("chosen")) return null; JSONArray o = c.optJSONArray("options"); double b = low ? 99 : -99, mine = Double.NaN;
        for (int i = 0; o != null && i < o.length(); i++) { JSONObject x = o.optJSONObject(i); if (!x.has("score")) continue; double s = x.optDouble("score"); if (low ? s < b : s > b) b = s; if (x.optString("id").equals(c.optString("chosen"))) mine = s; }
        return Double.isNaN(mine) ? null : new double[]{b, mine};
    }
    private static JSONObject top(JSONObject c, boolean low) { JSONArray o = c.optJSONArray("options"); JSONObject r = null; for (int i = 0; i < o.length(); i++) { JSONObject x = o.optJSONObject(i); if (x.has("score") && (r == null || (low ? x.optDouble("score") < r.optDouble("score") : x.optDouble("score") > r.optDouble("score")))) r = x; } return r; }
    private static String name(JSONObject c, boolean low, boolean best) { return best ? top(c, low).optString("name") : c.optString("chosenName"); }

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
            r.add(x.equals("taverne") ? "Taverne : " + c + " montée" + s + " à revoir" + where + "." : x.equals("placement") ? "Placement : " + c + " combat" + s + " avec un meilleur ordre possible" + where + "." : x.equals("croissance") ? "Croissance : ton plateau décroche en milieu de partie" + where + "." : x.equals("carte") ? "Cartes fortes laissées : " + c + where + "." : x.equals("triple") ? "Triples laissés passer : " + c + where + "." : x.equals("coup") ? "Ventes et achats : " + c + " à revoir" + where + "." : x.equals("choix") ? "Découvertes : " + c + " choix discutable" + s + where + "." : "Héros : " + c + " fois, un héros proposé avait une nette meilleure moyenne" + where + "."); }
        if (turns > 0 && left / (double) turns >= 0.3) r.add(String.format(Locale.FRANCE, "Or : tu laisses %.1f or par tour en moyenne.", left / (double) turns));
        if (fights >= 5) r.add(String.format(Locale.FRANCE, "Chance en combat : %.1f points pour %.1f attendus sur %d combats.", got, exp, fights)); return r;
    }
}
