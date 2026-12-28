package fr.perso.bgtracker;

import java.util.*;
import org.json.*;

/** Rejoue une partie enregistree et juge chaque coup avec ce que le joueur savait a ce moment-la. */
class Replay {
    static class Card { String id, name; int atk, hp, cost = -1; boolean golden, spell; }
    static class Frame { int turn, index; String kind = "", id = "", name = "", to = ""; JSONObject raw, snap; List<Card> top = new ArrayList<Card>(), mine = new ArrayList<Card>(); int gold, maxGold, tier, hp; String foe = "", foeCard = ""; JSONObject fight; }
    static class Verdict { String label = "", text = "", lesson = ""; List<String> why = new ArrayList<String>(), plan = new ArrayList<String>(); int level; double loss = -1; Engine.Line best; Engine.Scale scale; } // level : 0 neutre, 1 bon, 2 correct, 3 discutable, 4 a revoir
    static final int VERSION = 2; /** Juge tous les coups et note la partie comme relue. */ void all() throws JSONException { for (Frame f : frames) judge(f); game.put("read", VERSION); }
    final JSONObject game; final List<Frame> frames = new ArrayList<Frame>(); private final JSONObject names; private final Map<Frame, Verdict> done = new java.util.concurrent.ConcurrentHashMap<Frame, Verdict>();
    /** Niveau deja calcule, 0 sinon : ne fait jamais attendre l'affichage. */
    int level(Frame f) { Verdict v = done.get(f); return v == null ? 0 : v.level; }

    Replay(JSONObject g) {
        game = g; JSONObject n = g.optJSONObject("names"); names = n == null ? new JSONObject() : n;
        repair(g);
        for (int t : Coach.turns(g)) {
            JSONObject o = g.optJSONObject("turns").optJSONObject("" + t); JSONArray l = o.optJSONArray("steps");
            for (int i = 0; l != null && i < l.length(); i++) { JSONObject x = l.optJSONObject(i); Frame f = new Frame(); f.turn = t; f.index = i; f.raw = x; f.kind = x.optString("k"); f.id = x.optString("id"); f.name = x.optString("n"); f.to = x.optString("to"); f.snap = x.optJSONObject("s"); shop(f, f.snap.optJSONArray("sh")); board(f.mine, f.snap.optJSONArray("b")); f.gold = f.snap.optInt("g"); f.maxGold = f.snap.optInt("mg"); f.tier = f.snap.optInt("t"); f.hp = f.snap.optInt("hp"); frames.add(f); }
            if (o.has("fight") && (l != null || o.has("foe"))) {
                Frame f = new Frame(); f.turn = t; f.kind = "fight"; f.fight = o.optJSONObject("fight"); f.tier = o.optInt("tier1"); f.hp = o.optInt("hp"); f.gold = o.optInt("gold"); JSONObject foe = o.optJSONObject("foe"); f.foe = foe == null ? f.fight.optString("opp") : foe.optString("name"); if (foe != null) { f.foeCard = foe.optString("card"); board(f.top, foe.optJSONArray("b")); }
                JSONArray b = o.optJSONArray("board"); for (int i = 0; b != null && i < b.length(); i++) { String[] p = b.optString(i).split("[ /]"); if (p.length < 3) continue; Card c = new Card(); c.golden = p[0].endsWith("*"); c.id = c.golden ? p[0].substring(0, p[0].length() - 1) : p[0]; c.name = name(c.id); c.atk = Integer.parseInt(p[1]); c.hp = Integer.parseInt(p[2]); f.mine.add(c); } frames.add(f);
            }
        }
    }
    /** Avant la 1.23, le tout dernier combat n'etait pas enregistre : le resultat se deduit de la place finale. */
    static void repair(JSONObject g) { try { purse(g); List<Integer> l = Coach.turns(g); if (l.isEmpty() || !g.optBoolean("over") || g.optInt("place") < 1) return; JSONObject o = g.optJSONObject("turns").optJSONObject("" + l.get(l.size() - 1)), e = o.optJSONObject("foe"); if (e == null || o.has("fight")) return; o.put("fight", new JSONObject().put("opp", e.optString("name")).put("result", g.optInt("place") == 1 ? 1 : -1).put("damage", 0).put("guess", true)); } catch (JSONException ignored) { } }
    /** Parties ou l'or est reste bloque (pseudo non reconnu apres une reconnexion) : on le recalcule d'apres les achats. */
    static void purse(JSONObject g) throws JSONException {
        List<Integer> l = Coach.turns(g); int stuck = 0; for (int t : l) { JSONArray a = g.optJSONObject("turns").optJSONObject("" + t).optJSONArray("steps"); if (t < 4 || a == null || a.length() < 3) continue; Set<Integer> v = new HashSet<Integer>(); for (int i = 0; i < a.length(); i++) { int x = a.optJSONObject(i).optJSONObject("s").optInt("g"); if (x > 0) v.add(x); } if (v.size() == 1 && v.iterator().next() < t + 1) stuck++; }
        if (stuck < 2 || g.optBoolean("purse")) return; int bonus = 0, next = 0;
        for (int t : l) { JSONObject o = g.optJSONObject("turns").optJSONObject("" + t); JSONArray a = o.optJSONArray("steps"); if (a == null || t < 2) continue; int max = Math.min(10, t + 2) + bonus, cur = max + next; next = 0; int[] cost = new int[a.length()];
            for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i), s = x.optJSONObject("s"); String k = x.optString("k"), id = x.optString("id"); int c = 0; if (k.equals("buy")) { c = 3; JSONArray sh = s.optJSONArray("sh"); for (int j = 0; sh != null && j < sh.length(); j++) { String[] p = sh.optString(j).split("\\|", -1); if (p[0].equals(id) && Integer.parseInt(p[1]) >= 0) c = Integer.parseInt(p[1]); } } else if (k.equals("roll")) c = Math.max(0, s.optInt("ro", 1)); else if (k.equals("up")) c = Math.max(0, s.optInt("up")); else if (k.equals("power") && id.equals(s.optString("pw"))) c = Math.max(0, s.optInt("po")); else if (k.equals("sell")) c = -1; cost[i] = c; }
            for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i), s = x.optJSONObject("s"); if (s.optInt("mg") == 0) continue; cur = Math.max(cur, Math.max(0, cost[i])); s.put("g", cur).put("mg", max); cur -= cost[i]; if (x.optString("k").equals("play")) { String id = x.optString("id"); if (id.equals("BG28_805")) { bonus++; } if (id.equals("BG28_800")) next += 2; if (id.equals("BG28_810")) cur++; } } o.put("gold", Math.max(0, cur)); }
        g.put("purse", true);
    }
    String name(String id) { String n = Stats.name(Engine.base(id)); return n != null ? n : names.optString(id, id); }
    private void board(List<Card> to, JSONArray a) { for (int i = 0; a != null && i < a.length(); i++) { String[] p = a.optString(i).split("\\|", -1); Card c = new Card(); c.id = p[0]; c.name = name(c.id); c.atk = Integer.parseInt(p[1]); c.hp = Integer.parseInt(p[2]); c.golden = p[3].equals("1"); to.add(c); } }
    private void shop(Frame f, JSONArray a) { for (int i = 0; a != null && i < a.length(); i++) { String[] p = a.optString(i).split("\\|", -1); Card c = new Card(); c.id = p[0]; c.name = name(c.id); c.cost = Integer.parseInt(p[1]); c.spell = p[2].equals("1"); Stats.Info x = Stats.info.get(Engine.base(c.id)); if (x != null) { c.atk = x.atk; c.hp = x.hp; } if (p.length > 4) { c.atk = Integer.parseInt(p[3]); c.hp = Integer.parseInt(p[4]); } f.top.add(c); } }

    String caption(Frame f) {
        if (f.kind.equals("fight")) { int d = f.fight.optInt("damage"), r = f.fight.optInt("result"); return "Combat contre " + f.foe + " : " + (r > 0 ? "gagné" + (d > 0 ? ", +" + d : "") : r < 0 ? "perdu" + (d > 0 ? ", −" + d + " PV" : "") : "égalité"); }
        String n = f.id.length() > 0 ? name(f.id) : f.name; if (n.equals(f.id) && f.name.length() > 0) n = f.name; String on = f.to.length() > 0 ? " sur " + f.to : "";
        return f.kind.equals("buy") ? "Tu achètes " + n : f.kind.equals("sell") ? "Tu vends " + n : f.kind.equals("up") ? "Tu montes en taverne ★" + f.name : f.kind.equals("roll") ? "Tu actualises" : f.kind.equals("freeze") ? "Tu gèles la taverne" : f.kind.equals("play") ? "Tu joues " + n + on : f.kind.equals("act") ? "Tu actives " + n + on : f.kind.equals("pick") ? "Tu choisis " + n : "Tu utilises ton pouvoir" + on;
    }
    private static String act(Engine.Step q) { return q.kind.equals("coin") ? "Jouer " + q.text : q.kind.equals("sell") ? "Vendre " + q.text : q.kind.equals("buy") ? "Acheter " + q.text : q.kind.equals("up") ? "Monter en ★" + q.text : q.kind.equals("power") ? "Utiliser ton pouvoir" : q.kind.equals("freeze") ? "Geler pour " + q.text : "Actualiser"; }
    /** Mon plateau enregistre a la fin de ce tour. */
    private List<GameTracker.Minion> mine(int turn) {
        JSONObject t = game.optJSONObject("turns").optJSONObject("" + turn); JSONArray b = t == null ? null : t.optJSONArray("board"); if (b == null) return null; List<GameTracker.Minion> l = new ArrayList<GameTracker.Minion>();
        for (int i = 0; i < b.length(); i++) { String[] p = b.optString(i).split("[ /]"); if (p.length < 3) continue; GameTracker.Minion y = new GameTracker.Minion(); y.golden = p[0].endsWith("*"); y.cardId = y.golden ? p[0].substring(0, p[0].length() - 1) : p[0]; y.atk = Integer.parseInt(p[1]); y.health = Integer.parseInt(p[2]); l.add(y); } return l;
    }
    GameTracker.State state(Frame f) {
        GameTracker.State s = new GameTracker.State(); JSONObject x = f.snap; s.inGame = s.battlegrounds = true; s.turn = f.turn; s.gold = f.gold; s.maxGold = f.maxGold; s.tier = f.tier; s.hp = f.hp; s.tierTurn = x.optInt("tt", -1); s.upCost = x.optInt("up", -1); s.rollCost = x.optInt("ro", 1); s.powerCost = x.optInt("po", -1); s.power = x.optString("pw"); s.powerName = x.optString("pn"); s.passive = x.optString("pa"); s.powerN1 = x.optInt("p1"); s.powerN2 = x.optInt("p2"); s.handMinions = x.optInt("hm"); s.myHeroCard = game.optString("card"); s.seed = game.optString("seed");
        JSONObject m = x.optJSONObject("m"); for (Iterator<String> i = m.keys(); i.hasNext();) { String k = i.next(); s.mine.put(k, m.optInt(k)); } JSONArray g = x.optJSONArray("gd"); for (int i = 0; g != null && i < g.length(); i++) s.golden.add(g.optString(i));
        for (int t = Math.max(1, f.turn - 3); t < f.turn; t++) { JSONObject o = game.optJSONObject("turns").optJSONObject("" + t), e = o == null ? null : o.optJSONObject("foe"); if (e == null) continue; List<Card> l = new ArrayList<Card>(); board(l, e.optJSONArray("b")); GameTracker.Player p = new GameTracker.Player(); p.playerId = 100 + t; p.name = e.optString("name"); p.hp = e.optInt("hp"); p.tier = e.optInt("t"); p.board = new GameTracker.Board(); p.board.turn = t; for (Card c : l) { GameTracker.Minion y = new GameTracker.Minion(); y.cardId = c.id; y.atk = c.atk; y.health = c.hp; y.golden = c.golden; p.board.minions.add(y); } s.players.add(p); }
        List<List<GameTracker.Minion>> own = new ArrayList<List<GameTracker.Minion>>(); for (int k = 1; k <= 3; k++) own.add(mine(f.turn - k)); if (own.get(0) != null) s.before.addAll(own.get(0)); s.grew = Engine.grew(own.get(0), own.get(1), own.get(2));
        for (int t = 1; t < f.turn; t++) { JSONObject o = game.optJSONObject("turns").optJSONObject("" + t), w = o == null ? null : o.optJSONObject("fight"); if (w == null) continue; GameTracker.Combat c = new GameTracker.Combat(); c.turn = t; c.opponent = w.optString("opp"); c.result = w.optInt("result"); c.damage = w.optInt("damage"); s.combats.add(c); }
        for (Card c : f.top) { GameTracker.ShopCard q = new GameTracker.ShopCard(); q.cardId = c.id; q.name = c.name; q.cost = c.cost; q.spell = c.spell; q.atk = c.atk; q.hp = c.hp; s.shop.add(q); } for (Card c : f.mine) { GameTracker.Minion q = new GameTracker.Minion(); q.cardId = c.id; q.name = c.name; q.atk = c.atk; q.health = c.hp; q.golden = c.golden; s.board.add(q); } return s;
    }
    static String word(int level) { return level == 1 ? "Bon coup" : level == 2 ? "Correct" : level == 3 ? "Discutable" : level == 4 ? "À revoir" : ""; }
    synchronized Verdict judge(Frame f) {
        Verdict v = done.get(f); if (v != null) return v; v = new Verdict(); try { compute(f, v); temper(f, v); } catch (Throwable t) { v.text = "Pas d'avis sur ce coup."; } v.label = word(v.level); if (f.raw != null && v.loss >= 0) try { f.raw.put("loss", Math.round(v.loss * 100) / 100.0).put("lv", v.level); if (v.level == 4) f.raw.put("vt", v.text); else f.raw.remove("vt"); } catch (JSONException ignored) { } done.put(f, v); return v;
    }
    private void compute(Frame f, Verdict v) {
        if (f.kind.equals("fight")) { fight(f, v); return; }
        if (f.kind.equals("pick")) { pick(f, v); return; }
        if (f.kind.equals("play") || f.kind.equals("act")) { v.text = f.kind.equals("play") ? "Poser une carte ne coûte pas d'or." : "Effet activé : le moteur ne juge pas ce type de coup."; return; }
        GameTracker.State s = state(f); SimView.Data d = new SimView.Data(); JSONArray t = game.optJSONArray("tribes"); for (int i = 0; t != null && i < t.length(); i++) d.tribes.add(t.optString(i)); d.complete = d.tribes.size() >= 5; d.light = true; for (int i = f.turn - 3; i < f.turn; i++) { JSONObject o = i < 1 ? null : game.optJSONObject("turns").optJSONObject("" + i), x = o == null ? null : o.optJSONObject("fight"); if (x == null || !x.has("won")) continue; SimView.Odds q = new SimView.Odds(); q.turn = i; q.won = x.optDouble("won"); q.tied = x.optDouble("tied"); q.lost = x.optDouble("lost"); q.gain = x.optDouble("gain", 0); q.betterWon = x.optDouble("betterWon", 0); d.fights.put(i, q); }
        Tavern.Advice a = s.tierTurn == s.turn ? null : Tavern.advise(s.myHeroCard, s.turn, s.tier, s.hp, s.tierTurn); if (a != null) Lobby.adjust(a, s, null);
        Engine.Result e = Engine.solve(s, d, Advisor.plan(s, d, new ArrayList<String>(), ""), a); if (e == null || e.best == null) { v.text = "Pas assez de données pour juger ce coup."; return; }
        v.scale = e.scale; v.best = e.best; for (Engine.Step q : e.best.steps) { v.plan.add(act(q)); if (q.why.length() > 0) v.why.add(act(q) + " : " + q.why); }
        if (f.kind.equals("power") && !f.id.equals(s.power)) { v.text = "Effet activé : le moteur ne juge pas ce type de coup."; return; }
        String key = f.kind + (f.kind.equals("buy") || f.kind.equals("sell") ? Engine.base(f.id) : ""); Double mine = e.tried.get(key);
        if (f.kind.equals("sell")) { Double k = e.kept.get(Engine.base(f.id)); if (k == null) { v.text = "Pas d'avis sur cette vente."; return; } int at = frames.indexOf(f); Frame pr = at > 0 ? frames.get(at - 1) : null; if (pr != null && pr.turn == f.turn && pr.kind.equals("play") && Engine.base(pr.id).equals(Engine.base(f.id))) { v.loss = 0; v.level = 1; v.text = "Posée puis revendue : tu gardes l'effet et tu récupères 1 or."; return; }
            double low = 99; for (Double q : e.kept.values()) low = Math.min(low, q); boolean place = s.handMinions > 0 && f.mine.size() >= 6; boolean full = f.mine.size() + s.handMinions >= 7; double x = e.best.value - Math.max(0, place ? k - low - 0.2 : k - (full ? 1.2 : 0.4) - e.gold1); /* faire de la place pour la main : seul compte l'ecart avec la piece la moins utile */ if (mine == null || x > mine) mine = x; }
        if (mine == null) { v.text = "Pas d'avis sur ce coup."; return; }
        v.loss = Math.max(0, e.best.value - mine); if (f.kind.equals("up") && a != null && a.percent >= 55 && f.hp > 1.5 * Engine.hit(f.turn)) v.loss = Math.min(v.loss, 1.2); // la plupart des joueurs montent ici : au pire discutable
        v.level = v.loss <= 0.45 ? 1 : v.loss <= 1.3 ? 2 : v.loss <= 2.6 ? 3 : 4; String first = lower(main(v));
        v.text = v.level == 1 ? "C'est dans le meilleur plan trouvé, ou tout près." : v.level == 2 ? "Ça se défend. Le moteur préférait " + first + "." : v.level == 3 ? "Le moteur voyait mieux : " + first + "." : "Gros écart : le moteur aurait choisi " + ("aeiouyé".indexOf(first.charAt(0)) >= 0 ? "d'" : "de ") + first + "."; if (f.kind.equals("sell") && e.guard.containsKey(Engine.base(f.id))) { v.level = Math.max(3, v.level); v.text = "À garder : " + e.guard.get(Engine.base(f.id)) + "."; } if (f.kind.equals("sell") && f.turn >= 8 && v.level > 1) { double all = 0, one = 0; for (Card c : f.mine) { all += c.atk + c.hp; if (c.id.equals(f.id)) one = Math.max(one, c.atk + c.hp); } if (one > 0.18 * all && one > 1.3 * all / Math.max(1, f.mine.size())) { v.level = Math.max(3, v.level); v.text = String.format(Locale.FRANCE, "C'était %.0f %% des stats de ton plateau. Vendre un si gros serviteur se paie au combat suivant.", 100 * one / all); } } v.lesson = lesson(f, e, s);
    }
    /** Coups suivants du meme tour. */
    private List<Frame> after(Frame f) { List<Frame> r = new ArrayList<Frame>(); for (int i = frames.indexOf(f) + 1; i > 0 && i < frames.size() && frames.get(i).turn == f.turn; i++) r.add(frames.get(i)); return r; }
    private static boolean same(Engine.Step q, Frame x) { return q.kind.equals(x.kind) && (!q.kind.equals("buy") && !q.kind.equals("sell") || Engine.base(q.id).equals(Engine.base(x.id))); }
    private static void soft(Verdict v, int max, String text) { if (v.level <= max) return; v.level = max; v.text = text; }
    /** Le moteur ne voit qu'un instant. On relit son reproche avec la suite du tour, le combat et le resultat : il ne reste que ce qui tient debout. */
    private void temper(Frame f, Verdict v) {
        if (v.level < 2 || f.kind.equals("fight") || f.snap == null) return; int place = game.optInt("place"); JSONObject x = game.optJSONObject("turns").optJSONObject("" + f.turn).optJSONObject("fight"); int res = x == null ? 0 : x.optInt("result"); double won = x == null ? -1 : x.optDouble("won", -1); double kept = 0, had = 0; { JSONArray b = game.optJSONObject("turns").optJSONObject("" + f.turn).optJSONArray("board"); for (int i = 0; b != null && i < b.length(); i++) { String[] p = b.optString(i).split("[ /]"); if (p.length > 2) kept += Integer.parseInt(p[1]) + Integer.parseInt(p[2]); } for (Card c : f.mine) had += c.atk + c.hp; }
        if (f.kind.equals("sell") && v.text.startsWith("C'était ") && kept >= 0.95 * had) { v.loss = Math.min(v.loss, 1); v.level = 2; v.text = "Gros serviteur vendu, mais ton plateau est aussi fort à la fin du tour."; return; }
        boolean guard = v.text.startsWith("À garder") || v.text.startsWith("C'était "), fine = res > 0 || won >= 55;
        if (f.kind.equals("pick")) { if (place > 0 && place <= 2) soft(v, 2, "Ça se défend : " + v.text.substring(0, 1).toLowerCase(Locale.FRANCE) + v.text.substring(1)); else if (v.loss < 1.6 || fine) soft(v, 3, v.text); return; }
        List<Frame> next = after(f); String me = name(f.id);
        if (f.kind.equals("buy")) {
            for (Frame y : next) if ((y.kind.equals("act") || y.kind.equals("play")) && y.to.length() > 0 && (y.to.equals(f.name) || y.to.equals(me)) && !Engine.base(y.id).equals(Engine.base(f.id))) { v.loss = Math.min(v.loss, 0.4); v.level = 1; v.text = "Achetée pour nourrir " + name(y.id) + " : c'est l'idée de ce plateau."; return; }
            for (Frame y : next) if (y.kind.equals("sell") && Engine.base(y.id).equals(Engine.base(f.id))) { v.loss = Math.min(v.loss, 1); soft(v, 2, "Achetée pour son effet puis revendue. Ça se défend."); }
            Integer own = f.snap.optJSONObject("m") == null ? null : f.snap.optJSONObject("m").optInt(f.id); if (own != null && own >= 2) { v.loss = 0; v.level = 1; v.text = "Tu complètes un triple."; return; }
        }
        if (v.best != null && !guard) { Engine.Step first = null; int n = 0, did = 0; for (Engine.Step q : v.best.steps) { if (q.kind.equals("sell")) continue; if (first == null) first = q; n++; for (Frame y : next) if (same(q, y)) { did++; break; } }
            if (first != null) for (Frame y : next) if (same(first, y) && !(f.kind.equals("roll") && first.kind.equals("buy"))) { v.loss = Math.min(v.loss, 0.45); v.level = 1; v.text = "Tu fais le coup conseillé juste après : l'ordre change peu de chose."; return; } if (n > 1 && did * 2 >= n) { v.loss = Math.min(v.loss, 1.2); soft(v, 2, "Tu fais l'essentiel du plan pendant ce tour."); } }
        String pref = v.best == null ? "" : " Le moteur préférait " + lower(main(v)) + ".";
        if (f.kind.equals("up")) { double pc = game.optJSONObject("turns").optJSONObject("" + f.turn).optDouble("pct", -1); boolean ahead = v.scale != null && v.scale.level <= 1; if (pc >= 35 || ahead || fine) soft(v, 2, "Monter se défend ici." + pref); }
        else if (f.kind.equals("roll") || f.kind.equals("power") || f.kind.equals("freeze")) soft(v, v.loss > 2.6 && !fine ? 3 : 2, "Ça se défend." + pref);
        else if (f.kind.equals("sell") && !guard) { double all = 0, one = 0; for (Card c : f.mine) { all += c.atk + c.hp; if (c.id.equals(f.id)) one = Math.max(one, c.atk + c.hp); } boolean small = f.mine.size() > 0 && one <= all / f.mine.size(), swap = false; for (Frame y : next) if (y.kind.equals("play")) swap = true; if (small || swap) soft(v, 2, "Tu fais de la place : ça se défend."); else soft(v, 3, v.text); }
        if (!guard && fine) soft(v, 2, res > 0 ? "Ça se défend : tu gagnes le combat qui suit." + pref : "Ça se défend : tu étais favori au combat suivant." + pref);
        boolean trio = false; if (f.kind.equals("buy") && f.snap.optJSONObject("m") != null) for (Card c : f.top) if (!c.spell && !c.id.equals(f.id) && f.snap.optJSONObject("m").optInt(c.id) >= 2) { trio = true; for (Frame y : next) if (y.kind.equals("buy") && y.id.equals(c.id)) trio = false; } // seul reproche net sur un achat : un triple etait en vente
        if (f.kind.equals("buy") && !trio) soft(v, 3, "Le moteur voyait mieux : " + lower(main(v)) + "."); if (place == 1 || place == 2 && !guard) soft(v, 3, v.text);
    }
    /** Action principale du plan : une vente ne fait que preparer la suite. */
    String main(Verdict v) { if (v.best == null) return "Garder ton plateau"; for (Engine.Step q : v.best.steps) if (!q.kind.equals("sell")) return act(q); return v.plan.isEmpty() ? "Garder ton plateau" : v.plan.get(0); }
    String did(Frame f) { return f.kind.equals("buy") ? "Acheter " + name(f.id) : f.kind.equals("up") ? "Monter en ★" + f.name : f.kind.equals("roll") ? "Actualiser" : f.kind.equals("freeze") ? "Geler la taverne" : f.kind.equals("power") ? "Utiliser ton pouvoir" : caption(f); }
    private static String lower(String s) { return s.substring(0, 1).toLowerCase(Locale.FRANCE) + s.substring(1); }
    private static String lesson(Frame f, Engine.Result e, GameTracker.State s) {
        boolean up = e.best.up, trip = false, eco = false, ice = false, roll = false; for (Engine.Step q : e.best.steps) { Integer n = s.mine.get(q.id); if (q.kind.equals("buy") && n != null && n >= 1) trip = true; if (q.kind.equals("buy") && Engine.tags(q.id).contains("Éco")) eco = true; if (q.kind.equals("freeze")) ice = true; if (q.kind.equals("roll")) roll = true; }
        if (f.kind.equals("up") || up) return "montee"; if (trip) return "triple"; if (s.turn >= 6 && e.scale != null && e.scale.level >= 3) return "grossir"; if (ice) return "geler"; if (f.kind.equals("sell")) return "vendre"; if (eco && s.turn <= 7) return "eco"; if (f.kind.equals("roll") || roll) return "actualiser"; return "or";
    }
    private void pick(Frame f, Verdict v) {
        JSONArray o = f.raw.optJSONArray("options"); double best = -99, mine = Double.NaN; JSONObject top = null; for (int i = 0; o != null && i < o.length(); i++) { JSONObject x = o.optJSONObject(i); if (!x.has("score")) continue; double q = x.optDouble("score"); if (q > best) { best = q; top = x; } if (x.optString("id").equals(f.id)) mine = q; }
        v.lesson = "choix"; if (top == null || Double.isNaN(mine)) { v.text = "Pas d'avis sur ce choix."; return; } v.loss = best - mine; v.level = v.loss <= 0.3 ? 1 : v.loss <= 0.8 ? 2 : v.loss <= 1.6 ? 3 : 4; v.text = v.level == 1 ? "Meilleure option selon les données, ou tout près." : name(top.optString("id")) + " semblait meilleur."; JSONArray w = top.optJSONArray("why"); if (v.level > 1 && w != null) for (int i = 0; i < Math.min(3, w.length()); i++) v.why.add(w.optString(i));
    }
    private void fight(Frame f, Verdict v) {
        v.lesson = "placement"; JSONObject x = f.fight; if (!x.has("won")) { v.text = x.optBoolean("guess") ? "Dernier combat : les anciennes versions n'enregistraient pas ses chances." : "Pas de chances calculées pour ce combat."; return; } v.text = String.format(Locale.FRANCE, "Chances avant le combat : %.0f %% de victoire, %.0f %% d'égalité, %.0f %% de défaite.", x.optDouble("won"), x.optDouble("tied"), x.optDouble("lost"));
        double p = x.optDouble("won") / 100; int r = x.optInt("result"); if (r < 0 && p >= 0.6) v.why.add("Tu étais favori : c'est surtout de la malchance."); if (r > 0 && p <= 0.4) v.why.add("Tu n'étais pas favori : belle victoire chanceuse.");
        if (x.optDouble("gain", 0) >= 3) { StringBuilder b = new StringBuilder(); JSONArray q = x.optJSONArray("order"); for (int i = 0; q != null && i < q.length(); i++) b.append(i > 0 ? ", " : "").append(name(q.optString(i))); v.why.add(String.format(Locale.FRANCE, "Un autre ordre montait à %.0f %% de victoire : %s. Ça se voit surtout après coup, une fois le plateau adverse connu.", x.optDouble("betterWon"), b)); }
        if (f.gold >= 2 && f.turn >= 3) v.why.add("Tu avais encore " + f.gold + " or non dépensés.");
    }
    /** {bons, corrects, discutables, a revoir} */
    int[] totals() { int[] n = new int[4]; for (Frame f : frames) { Verdict v = done.get(f); if (v != null && v.level > 0) n[v.level - 1]++; } return n; }
    int worst(int turn) { int w = 0; for (Frame f : frames) if (f.turn == turn) { Verdict v = done.get(f); if (v != null) w = Math.max(w, v.level); } return w; }
    /** Positions utiles a rejouer : un vrai choix, avec une reponse nette. */
    List<Frame> puzzles() { List<Frame> r = new ArrayList<Frame>(); for (Frame f : frames) { Verdict v = done.get(f); if (v != null && (v.level >= 3 || v.level == 2 && v.loss >= 1.3) && !v.plan.isEmpty() && !f.kind.equals("sell") && !f.kind.equals("pick")) r.add(f); } return r; }
}
