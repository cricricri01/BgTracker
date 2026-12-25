package fr.perso.bgtracker;

import java.util.*;
import org.json.*;

/** Ajuste le conseil de taverne a la partie en cours. Le pourcentage affiche reste la statistique ; seule la note change. */
class Lobby {
    static void adjust(Tavern.Advice a, GameTracker.State s, SimView.Odds next) {
        a.score = a.percent + (a.verdict.equals("level") ? 15 : a.verdict.equals("hold") ? -15 : 0); int alive = 0, above = 0, below = 0;
        for (GameTracker.Player p : s.players) { if (p.me || p.dead) continue; alive++; if (p.tier > s.tier) above++; else if (p.tier < s.tier) below++; }
        if (alive > 0) {
            if (above * 2 >= alive) { a.score += 10; a.why.add(above + " adversaire" + (above > 1 ? "s" : "") + " sur " + alive + " " + (above > 1 ? "sont" : "est") + " déjà au-dessus de toi."); }
            else if (above == 0 && below * 2 >= alive) { a.score -= 8; a.why.add("Personne n'est au-dessus de toi : rien ne presse."); }
            else if (above > 0) a.why.add(above + " adversaire" + (above > 1 ? "s" : "") + " sur " + alive + " au-dessus de toi.");
        }
        if (next != null && s.turn - next.turn <= 2) { // au-dela, le plateau connu est trop vieux
            if (next.die >= 8) { a.score -= 25; a.why.add(Math.round(next.die) + " % de risque d'être éliminé au prochain combat : renforce-toi d'abord."); }
            else if (next.lost >= 60) { a.score -= 12; a.why.add("Tu pars perdant au prochain combat (" + Math.round(next.lost) + " % de défaite)."); }
            else if (next.won >= 70) { a.score += 10; a.why.add("Tu pars gagnant au prochain combat (" + Math.round(next.won) + " %) : tu peux te le permettre."); }
        }
        if (s.hp <= 10 && s.hp > 0) { a.score -= 10; a.why.add("Il te reste " + s.hp + " PV : attention au tour faible."); }
    }
    /** "★2 ×1, ★3 ×4, ★4 ×2" pour les adversaires en vie. */
    static String tiers(GameTracker.State s) {
        Map<Integer, Integer> n = new TreeMap<Integer, Integer>(); for (GameTracker.Player p : s.players) if (!p.me && !p.dead) n.put(p.tier, (n.containsKey(p.tier) ? n.get(p.tier) : 0) + 1);
        StringBuilder b = new StringBuilder(); for (Map.Entry<Integer, Integer> e : n.entrySet()) b.append(b.length() > 0 ? ", " : "").append("★").append(e.getKey()).append(" ×").append(e.getValue()); return b.toString();
    }
    /** Tes tours de montee, avec ce heros si possible, sinon tous heros. */
    static String habits(JSONArray games, String hero) {
        for (int pass = 0; pass < 2; pass++) {
            Map<Integer, int[]> m = new TreeMap<Integer, int[]>(); int n = 0;
            for (int i = 0; i < games.length(); i++) {
                JSONObject g = games.optJSONObject(i), u = g == null ? null : g.optJSONObject("ups"); if (u == null || u.length() == 0 || pass == 0 && !Stats.base(hero).equals(g.optString("card"))) continue;
                n++; for (Iterator<String> k = u.keys(); k.hasNext();) { String t = k.next(); int[] v = m.get(Integer.parseInt(t)); if (v == null) m.put(Integer.parseInt(t), v = new int[2]); v[0] += u.optInt(t); v[1]++; }
            }
            if (n == 0) continue; StringBuilder b = new StringBuilder(); for (Map.Entry<Integer, int[]> e : m.entrySet()) b.append(b.length() > 0 ? " · " : "").append("★").append(e.getKey()).append(String.format(Locale.FRANCE, " tour %.1f", e.getValue()[0] / (double) e.getValue()[1]));
            return "Toi, " + (pass == 0 ? "avec ce héros" : "tous héros") + " (" + n + " partie" + (n > 1 ? "s" : "") + ") : " + b;
        }
        return "";
    }
}
