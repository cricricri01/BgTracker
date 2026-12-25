package fr.perso.bgtracker;

import java.util.*;
import org.json.*;

/** Bilan : chance en combat, chance en taverne et compos qui etaient a portee. */
class Review {
    static class Comp { Stats.Comp comp; List<String> seen = new ArrayList<String>(), never = new ArrayList<String>(); int offered, owned; double expected; double share() { int n = seen.size() + never.size(); return n == 0 ? 0 : seen.size() / (double) n; } }
    int fights, slots; double points, expected, z; String surprise = "";
    List<Comp> possible = new ArrayList<Comp>(), unlucky = new ArrayList<Comp>();

    private static boolean typed(Stats.Comp k) { return k.tribe.length() > 0 && !k.tribe.equals("Neutre") && !k.tribe.equals("Tous types"); }
    static boolean seen(Stats.Comp k, SimView.Data d) { return !typed(k) || d.tribes.contains(k.tribe); }
    /** Jouable avec les familles de la partie : sa famille est la, et presque toutes ses cartes cles aussi. */
    static boolean available(Stats.Comp k, SimView.Data d) {
        if (!d.complete) return true;
        if (!seen(k, d)) return false;
        int n = 0, out = 0;
        for (String id : k.core) {
            Stats.Info x = Stats.info.get(id); if (x == null) continue;
            n++; if (x.race.length() == 0 || x.race.contains("Tous types") || x.race.contains("Neutre")) continue;
            boolean ok = false; for (String r : x.race.split(" / ")) if (d.tribes.contains(r)) ok = true;
            if (!ok) out++;
        }
        return n == 0 || out * 3 <= n;
    }

    static Review make(GameTracker.State s, SimView.Data d, String json) {
        Review r = new Review(); double var = 0, worst = 1;
        for (GameTracker.Combat c : s.combats) {
            SimView.Odds o = d.fights.get(c.turn); if (o == null) continue;
            double w = o.won / 100, t = o.tied / 100, e = w + t / 2, got = c.result > 0 ? 1 : c.result == 0 ? 0.5 : 0, p = c.result > 0 ? w : c.result == 0 ? t : o.lost / 100;
            r.fights++; r.points += got; r.expected += e; var += w + t / 4 - e * e;
            if (p < worst && p < 0.35) { worst = p; r.surprise = "Tour " + c.turn + " contre " + c.opponent + " : " + (c.result > 0 ? "gagné" : c.result == 0 ? "égalité" : "perdu") + " avec " + Math.round(p * 100) + " % de chances."; }
        }
        r.z = var > 0.02 ? (r.points - r.expected) / Math.sqrt(var) : 0;
        if (json == null) return r;
        try {
            JSONObject o = new JSONObject(json), of = o.getJSONObject("offers"), ex = o.getJSONObject("expected"); r.slots = o.optInt("slots");
            Map<String, Integer> found = new HashMap<String, Integer>(); JSONArray f = o.getJSONArray("finds");
            for (int i = 0; i < f.length(); i++) for (int j = 0; j < f.getJSONArray(i).length(); j++) { String id = f.getJSONArray(i).getString(j); Integer n = found.get(id); found.put(id, n == null ? 1 : n + 1); }
            for (Stats.Comp k : Stats.comps) {
                if (!available(k, d)) continue;
                Comp x = new Comp(); x.comp = k;
                for (String id : k.core) {
                    if (s.mine.containsKey(id) || s.golden.contains(id)) x.owned++;
                    int n = of.optInt(id), m = found.containsKey(id) ? found.get(id) : 0; if (n + m == 0 && !ex.has(id)) continue; // sorts, jetons : hors taverne
                    if (n + m > 0) x.seen.add(id); else x.never.add(id);
                    x.offered += n; x.expected += ex.optDouble(id, 0);
                }
                if (x.seen.size() + x.never.size() < 2) continue;
                if (x.owned == 0) continue; /* une compo dont tu n'avais aucune carte cle n'etait pas a ta portee */ if (x.share() >= 0.6) r.possible.add(x); else if (x.expected >= 1 && x.offered < x.expected * 0.7) r.unlucky.add(x);
            }
        } catch (JSONException e) { Hs.lastError = "bilan : " + e; }
        Collections.sort(r.possible, new Comparator<Comp>() { public int compare(Comp a, Comp b) { int k = Double.compare(b.share(), a.share()); return k != 0 ? k : Double.compare(a.comp.avg, b.comp.avg); } });
        Collections.sort(r.unlucky, new Comparator<Comp>() { public int compare(Comp a, Comp b) { return Double.compare(a.comp.avg, b.comp.avg); } });
        return r;
    }
    String luck() {
        if (fights == 0) return "Pas encore de combat simulé.";
        String v = z >= 1.5 ? "Très chanceux" : z >= 0.6 ? "Plutôt chanceux" : z > -0.6 ? "Variance normale" : z > -1.5 ? "Plutôt malchanceux" : "Très malchanceux";
        return String.format(Locale.FRANCE, "%s : %.1f point%s sur %d combats, %.1f attendu%s.", v, points, points >= 2 ? "s" : "", fights, expected, expected >= 2 ? "s" : "");
    }
    private static String names(List<String> ids) { StringBuilder b = new StringBuilder(); for (String i : ids) { String n = Stats.name(i); b.append(b.length() > 0 ? ", " : "").append(n == null ? i : n); } return b.toString(); }
    static String detail(Comp x) { return x.seen.size() + " cartes clés sur " + (x.seen.size() + x.never.size()) + " vues" + (x.never.isEmpty() ? "" : ". Jamais vues : " + names(x.never)); }
    static String odds(Comp x) { return String.format(Locale.FRANCE, "Cartes clés proposées %d fois, %.1f attendues.", x.offered, x.expected); }
    String text() {
        StringBuilder b = new StringBuilder("Combats : ").append(luck()); if (surprise.length() > 0) b.append('\n').append(surprise);
        for (int i = 0; i < Math.min(2, possible.size()); i++) b.append(i == 0 ? "\n\nCompos à ta portée" : "").append("\n• ").append(possible.get(i).comp.name).append(" : ").append(detail(possible.get(i))).append('.');
        for (int i = 0; i < Math.min(1, unlucky.size()); i++) b.append(i == 0 ? "\n\nAvec plus de chance" : "").append("\n• ").append(unlucky.get(i).comp.name).append(" : ").append(odds(unlucky.get(i)));
        return b.toString();
    }
}
