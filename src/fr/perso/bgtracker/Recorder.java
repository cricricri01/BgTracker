package fr.perso.bgtracker;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Enregistre la partie tour par tour : propositions, choix, or, taverne, plateau. Tourne sur le thread de lecture. */
class Recorder {
    interface Store { JSONObject load(String seed); void save(String seed, JSONObject game); }
    interface Families { SimView.Data get(GameTracker.State s); }
    private static final Pattern CHOSEN = Pattern.compile("Entities\\[0\\]=\\[entityName=(.*?) id=\\d+ zone=\\w+ zonePos=\\d+ cardId=(\\S*) player=");
    private final Store store; private final Families families; private JSONObject game; private String seed = "", shopKey = "", way = ""; private JSONObject pending; private int lastTurn;
    private Map<String, Integer> had = new HashMap<String, Integer>(); private Set<String> gold = new HashSet<String>();
    Recorder(Store s, Families f) { store = s; families = f; }

    private void ensure(GameTracker.State s) throws JSONException {
        if (s.seed.length() == 0 || s.seed.equals(seed)) return;
        seed = s.seed; game = store.load(seed); if (game == null) game = new JSONObject().put("seed", seed).put("turns", new JSONObject()); shopKey = way = ""; lastTurn = 0; pending = null; had = new HashMap<String, Integer>(s.mine); gold = new HashSet<String>(s.golden);
    }
    private JSONObject turn(int n) throws JSONException { JSONObject t = game.getJSONObject("turns"), o = t.optJSONObject("" + n); if (o == null) t.put("" + n, o = new JSONObject().put("offers", new JSONObject()).put("picks", new JSONArray())); return o; }

    // ---- chaque action, avec ce que je voyais juste avant
    private static final Pattern PLAY = Pattern.compile("BLOCK_START BlockType=PLAY Entity=\\[entityName=(.*?) id=\\d+ zone=(\\w+) zonePos=\\d+ cardId=(\\S*) player=\\d+\\].*? Target=(?:\\[entityName=(.*?) id=\\d+ zone=\\w+ zonePos=\\d+ cardId=(\\S*) player=)?");
    private void name(String id, String n) throws JSONException { if (id.length() == 0 || n == null || n.length() == 0) return; JSONObject o = game.optJSONObject("names"); if (o == null) game.put("names", o = new JSONObject()); o.put(id, n); }
    private JSONObject snap(GameTracker.State s) throws JSONException {
        JSONArray sh = new JSONArray(), b = new JSONArray(); for (GameTracker.ShopCard c : s.shop) { sh.put(c.cardId + "|" + c.cost + "|" + (c.spell ? 1 : 0) + "|" + c.atk + "|" + c.hp); name(c.cardId, c.name); } for (GameTracker.Minion m : s.board) { b.put(m.cardId + "|" + m.atk + "|" + m.health + "|" + (m.golden ? 1 : 0)); name(m.cardId, m.name); }
        JSONObject m = new JSONObject(); for (Map.Entry<String, Integer> e : s.mine.entrySet()) m.put(e.getKey(), e.getValue());
        return new JSONObject().put("g", s.gold).put("mg", s.maxGold).put("t", s.tier).put("tt", s.tierTurn).put("hp", s.hp).put("up", s.upCost).put("ro", s.rollCost).put("po", s.powerCost).put("pw", s.power).put("pn", s.powerName).put("pa", s.passive).put("p1", s.powerN1).put("p2", s.powerN2).put("hm", s.handMinions).put("sh", sh).put("b", b).put("m", m).put("gd", new JSONArray(s.golden));
    }
    private void step(GameTracker.State s, String line, String kind, String id, String n, String to, JSONArray options) throws JSONException {
        JSONObject t = turn(s.turn); JSONArray l = t.optJSONArray("steps"); if (l == null) t.put("steps", l = new JSONArray()); String at = line.length() > 18 ? line.substring(2, 18).trim() : "" + l.length();
        for (int i = 0; i < l.length(); i++) if (at.equals(l.getJSONObject(i).optString("at"))) return; // journal relu
        JSONObject o = new JSONObject().put("at", at).put("k", kind).put("id", id).put("n", n).put("s", snap(s)); if (to != null) o.put("to", to); if (options != null) o.put("options", options); l.put(o); game.put("card", s.myHeroCard);
        SimView.Data d = families.get(s); if (d != null) game.put("tribes", new JSONArray(d.tribes));
    }
    private void action(String l, GameTracker tr) throws JSONException {
        Matcher m = PLAY.matcher(l); if (!m.find()) return; GameTracker.State s = tr.state(); ensure(s); if (game == null || !s.battlegrounds || s.duos || s.inCombat || s.turn == 0) return; String id = m.group(3), n = m.group(1), tn = m.group(4), ti = m.group(5);
        if (id.startsWith("TB_BaconShop_DragBuy")) { if (ti != null) step(s, l, "buy", ti, tn, null, null); } else if (id.equals("TB_BaconShop_DragSell")) { if (ti != null) step(s, l, "sell", ti, tn, null, null); }
        else if (id.startsWith("TB_BaconShopTechUp")) step(s, l, "up", "", "" + (s.tier + 1), null, null); else if (id.contains("Reroll")) step(s, l, "roll", "", "", null, null); else if (id.contains("LockAll")) step(s, l, "freeze", "", "", null, null);
        else if (m.group(2).equals("HAND")) step(s, l, "play", id, n, tn, null); else { boolean mine = false; for (GameTracker.Minion x : s.board) if (x.cardId.equals(id)) mine = true; step(s, l, mine ? "act" : "power", id, n, tn, null); }
    }
    /** A appeler AVANT de lire la ligne : les options sont encore connues. */
    void before(String l, GameTracker t) {
        try {
            if (l.contains("PowerTaskList.") && l.contains("BLOCK_START BlockType=PLAY")) { action(l, t); return; }
            if (l.contains("DebugPrintEntitiesChosen() - id=")) {
                GameTracker.State s = t.state(); ensure(s); pending = null; if (game == null || !s.battlegrounds) return; JSONArray o = new JSONArray();
                if (s.choosing) { for (GameTracker.HeroChoice h : s.choices) { Stats.Hero x = Stats.hero(h.cardId); JSONObject j = new JSONObject().put("id", h.cardId).put("name", h.name); if (x != null) j.put("score", x.avg); o.put(j); } pending = new JSONObject().put("options", o); game.put("hero", pending); }
                else if (s.discover && s.turn > 0 && s.options.size() > 1) {
                    for (Advisor.Tip x : Advisor.plan(s, families.get(s), new ArrayList<String>(), way).options) o.put(new JSONObject().put("id", x.cardId).put("name", x.name).put("score", x.score).put("why", new JSONArray(x.why)));
                    pending = new JSONObject().put("options", o).put("source", s.source); JSONArray pk = turn(s.turn).getJSONArray("picks"); int at = pk.length(); // journal relu : on remplace au lieu de doubler
                    for (int i = 0; i < pk.length(); i++) if (ids(pk.getJSONObject(i)).equals(ids(pending))) at = i;
                    pk.put(at, pending);
                }
            } else if (pending != null && l.contains("DebugPrintEntitiesChosen() -   Entities[0]")) {
                Matcher m = CHOSEN.matcher(l); if (m.find()) { String id = m.group(2); pending.put("chosen", id.endsWith("_G") ? id.substring(0, id.length() - 2) : id).put("chosenName", m.group(1)); if (pending != game.optJSONObject("hero")) { GameTracker.State s = t.state(); if (!s.inCombat || s.turn > 0) step(s, l, "pick", pending.optString("chosen"), m.group(1), pending.optString("source"), pending.optJSONArray("options")); } } pending = null; save();
            }
        } catch (JSONException e) { Hs.lastError = "enregistrement : " + e; }
    }
    /** Apres chaque groupe d'actions du jeu. */
    void tick(GameTracker.State s) {
        try {
            ensure(s); if (game == null || !s.battlegrounds || s.duos || s.turn == 0) return;
            if (s.turn != lastTurn) { lastTurn = s.turn; shopKey = ""; save(); }
            if (s.inCombat) for (GameTracker.Player p : s.players) if (!p.me && p.board != null && p.board.turn == s.turn && !turn(s.turn).has("foe")) { JSONArray b = new JSONArray(); for (GameTracker.Minion m : p.board.minions) { b.put(m.cardId + "|" + m.atk + "|" + m.health + "|" + (m.golden ? 1 : 0)); name(m.cardId, m.name); } turn(s.turn).put("foe", new JSONObject().put("card", p.cardId).put("name", p.name).put("hp", p.hp).put("t", p.tier).put("b", b)); }
            if (s.inCombat || s.over) return;
            JSONObject t = turn(s.turn), offers = t.getJSONObject("offers"); if (!t.has("tier0")) t.put("tier0", s.tierTurn == s.turn ? s.tier - 1 : s.tier); t.put("tier1", s.tier).put("hp", s.hp).put("gold", s.gold);
            if (!t.has("pct") && s.tierTurn != s.turn) { Tavern.Advice a = Tavern.advise(s.myHeroCard, s.turn, s.tier, s.hp, s.tierTurn); if (a != null) { Lobby.adjust(a, s, null); t.put("pct", a.percent).put("note", a.score); } }
            JSONArray b = new JSONArray(); for (GameTracker.Minion m : s.board) b.put(m.cardId + (m.golden ? "*" : "") + " " + m.atk + "/" + m.health); if (b.length() > 0) t.put("board", b);
            for (String id : s.mine.keySet()) if (s.mine.get(id) > (had.containsKey(id) ? had.get(id) : 0) && offers.has(id)) offers.getJSONObject(id).put("got", true);
            for (String id : s.golden) if (!gold.contains(id) && offers.has(id)) offers.getJSONObject(id).put("got", true);
            had = new HashMap<String, Integer>(s.mine); gold = new HashSet<String>(s.golden);
            StringBuilder k = new StringBuilder(); for (GameTracker.ShopCard c : s.shop) k.append(c.cardId).append(','); if (s.shop.isEmpty() || k.toString().equals(shopKey) || s.discover) return; shopKey = k.toString();
            Advisor.Plan p = Advisor.plan(s, families.get(s), new ArrayList<String>(), way); if (p.ways.isEmpty()) return; way = p.ways.get(0).comp.id; t.put("way", p.ways.get(0).comp.name).put("firm", p.ways.get(0).firm);
            for (Advisor.Tip x : p.shop) if (x.score >= 1.5 && x.score > (offers.has(x.cardId) ? offers.getJSONObject(x.cardId).optDouble("score") : 0)) { JSONObject o = offers.has(x.cardId) ? offers.getJSONObject(x.cardId) : new JSONObject(); offers.put(x.cardId, o.put("name", x.name).put("score", x.score).put("triple", x.triple).put("why", new JSONArray(x.why))); }
        } catch (JSONException e) { Hs.lastError = "enregistrement : " + e; }
    }
    private static Set<String> ids(JSONObject c) { Set<String> r = new HashSet<String>(); JSONArray o = c.optJSONArray("options"); for (int i = 0; i < o.length(); i++) r.add(o.optJSONObject(i).optString("id")); return r; }
    private void save() { if (game != null && seed.length() > 0) store.save(seed, game); }
    /** Ajoute resultats, chances et meilleurs placements. */
    JSONObject finish(GameTracker.State s, SimView.Data d) {
        try {
            ensure(s); if (game == null) return null; if (d != null && !d.seed.equals(s.seed)) d = null;
            for (GameTracker.Combat c : s.combats) {
                JSONObject old = turn(c.turn).optJSONObject("fight"), f = (old == null ? new JSONObject() : old).put("opp", c.opponent).put("result", c.result).put("damage", c.damage); SimView.Odds o = d == null ? null : d.fights.get(c.turn);
                if (o != null) { f.put("won", o.won).put("tied", o.tied).put("lost", o.lost); if (o.gain > 0) f.put("gain", o.gain).put("order", new JSONArray(o.order)).put("betterWon", o.betterWon); }
                turn(c.turn).put("fight", f);
            }
            game.put("place", s.place).put("heroName", s.myHero).put("over", s.over); if (OverlayService.instance != null) game.put("sim", OverlayService.instance.simStatus()).put("app", Update.VERSION); save(); return new JSONObject(game.toString());
        } catch (JSONException e) { Hs.lastError = "enregistrement : " + e; return null; }
    }
}
