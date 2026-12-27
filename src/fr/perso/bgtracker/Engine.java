package fr.perso.bgtracker;

import java.io.*;
import java.util.*;

/**
 * Moteur de tour. Il essaie toutes les suites d'actions payables (vendre, acheter, monter, pouvoir, actualiser) et garde la meilleure.
 * - valeur d'une carte : niveau, resultats reels, triples, familles, mecaniques, or rapporte, effet mesure en combat simule ;
 * - valeur de l'or restant : actualisations tirees au sort dans la vraie reserve, avec arret au bon moment ;
 * - valeur de monter : les tours suivants sont joues a l'avance dans les deux cas.
 */
class Engine {
    static class Card { String id; boolean spell, find; int tier, cost, atk, hp; List<String> fam, has, want, tags; String[] grow; double eco; String how; }
    static class Step { String kind, id = "", text, why = ""; int cost; }
    static class Line { double value; boolean up; int rolls; List<Step> steps = new ArrayList<Step>(); }
    static class Hunt { String link = ""; String id; double chance, all, gain; int left; String why = ""; }
    static class Idea { String name; double score; int have; List<String> cards = new ArrayList<String>(); }
    static class Result { List<String> wish = new ArrayList<String>(); List<Graph.Combo> combos = new ArrayList<Graph.Combo>(); Map<String, String> guard = new HashMap<String, String>(); Line best, other; double good; int rolls; List<Hunt> hunts = new ArrayList<Hunt>(); List<Card> eco = new ArrayList<Card>(); List<Idea> ideas = new ArrayList<Idea>(); String curve = "", danger = ""; Scale scale; Map<String, Double> tried = new HashMap<String, Double>(), kept = new HashMap<String, Double>(); double gold1; List<String> notes = new ArrayList<String>(); int turn; long ms; }

    static final Map<String, Card> cards = new LinkedHashMap<String, Card>();
    static final double[] BASE = {0, 1.0, 1.5, 2.3, 3.2, 4.1, 4.9, 5.6};
    static final int[] UP = {0, 5, 7, 8, 11, 10, 99}, SLOTS = {0, 3, 4, 4, 5, 5, 6, 6}, COPIES = {0, 15, 15, 13, 11, 9, 7, 5};
    static int LOSS = 6; static double END = 2; // poids de la fin de partie, regle pour retrouver le rythme habituel de montee
    static final int SHOPS = 240, MAX = 14;

    static synchronized void parse(BufferedReader r) throws IOException {
        cards.clear(); String l;
        while ((l = r.readLine()) != null) { String[] p = l.split("\t", -1); if (p.length < 12) continue; Card c = new Card(); c.id = p[0]; c.spell = p[1].equals("S"); c.tier = Integer.parseInt(p[2]); c.cost = Integer.parseInt(p[3]); c.fam = list(p[4], "/"); c.atk = Integer.parseInt(p[5]); c.hp = Integer.parseInt(p[6]); c.find = p[7].equals("1"); c.has = list(p[8], ","); c.want = list(p[9], ","); c.eco = Double.parseDouble(p[10]); c.how = p[11]; c.tags = list(p.length > 12 ? p[12] : "", ","); c.grow = p.length > 13 && p[13].length() > 0 ? p[13].split(";") : null; cards.put(c.id, c); }
    }
    static final String[][] TAGS = {{"Éco", "te rend de l'or ou baisse un prix"}, {"Repop", "revient ou invoque un serviteur en combat"}, {"Jeton", "donne un petit serviteur à revendre"}, {"Pioche", "te donne ou découvre une carte"}, {"Scaling", "grossit ou fait grossir tour après tour"}, {"Boost", "renforce tes serviteurs sur le coup"},
        {"Moteur", "déclenche tes effets en double"}, {"Scam", "tue de gros serviteurs sans avoir de stats"}, {"Cleave", "touche aussi les voisins de sa cible"}, {"Tempo", "corps solide tout de suite"}, {"Utilitaire", "effet ponctuel"}};
    static List<String> tags(String id) { Card c = cards.get(base(id)); return c == null ? new ArrayList<String>() : c.tags; }
    static String meaning(String tag) { for (String[] t : TAGS) if (t[0].equals(tag)) return t[1]; return ""; }
    private static List<String> list(String s, String by) { return s.length() == 0 ? new ArrayList<String>() : Arrays.asList(s.split(by)); }
    static String base(String id) { return id.endsWith("_G") ? id.substring(0, id.length() - 2) : id; }
    private static String name(String id) { String n = Stats.name(id); return n == null ? id : n; }

    // ---- contexte de la partie
    private final GameTracker.State s; private final SimView.Data d; private final Advisor.Plan p; private final Map<String, Double> memo = new HashMap<String, Double>();
    private final Map<String, Integer> count = new HashMap<String, Integer>(), taken = new HashMap<String, Integer>(); private final List<Card> pool = new ArrayList<Card>();
    private final double[][][] shops = new double[8][][]; private double gold1, gv; /* gv : ce que vaut vraiment 1 or ce tour, moins quand le plateau est deja fort */ private final Random rnd = new Random(7); private double meanGain = Double.NaN; private int turnsLeft;
    private Engine(GameTracker.State s, SimView.Data d, Advisor.Plan p) {
        this.s = s; this.d = d; this.p = p; gold1 = BASE[Math.max(1, s.tier)] / 3; gv = gold1 * Math.max(0.3, 1 - 0.14 * Math.max(0, s.turn - 7));
        for (GameTracker.Minion m : s.board) { Card c = cards.get(base(m.cardId)); seen(m.cardId, m.golden); if (c != null) { for (String f : c.fam) add(count, f, 1); for (String h : c.has) add(count, h, 1); for (String w : c.want) add(count, "+" + w, 1); } }
        for (GameTracker.Player q : s.players) if (!q.me && !q.dead && q.board != null && s.turn - q.board.turn <= 4) for (GameTracker.Minion m : q.board.minions) seen(m.cardId, m.golden);
        for (Card c : cards.values()) if (available(c)) pool.add(c);
        selfDamage();
        raw = total(s.board); need = expected(s, s.turn); edge = edge(); power = strong(raw, need, edge); tempo = s.turn >= 5 && s.hp > 0 && (power < need * 0.8 && s.hp <= hit(s.turn) * 1.5 || power < need * 1.3 && s.hp <= hit(s.turn) * 1.05);
        List<Double> z = new ArrayList<Double>(); for (GameTracker.Minion m : s.board) z.add((double) m.atk + m.health); Collections.sort(z); avg = z.isEmpty() ? 1 : Math.max(1, z.get(z.size() / 2)); observe(); int tr = 0; for (GameTracker.Minion m : s.board) { Card c = cards.get(base(m.cardId)); Graph.Node gn = Graph.nodes.get(base(m.cardId)); List<String> fm = c != null ? c.fam : gn != null ? gn.fam : new ArrayList<String>(); if (fm.contains("Méca") || fm.contains("Tous types")) mechs++; if (trick(base(m.cardId))) tr++; } tricks = s.turn >= 9 && tr >= 3 && edge >= 0.35; double ex = 0; int nx = 0; for (GameTracker.ShopCard c : s.shop) { Card k = cards.get(base(c.cardId)); if (k == null || k.spell || c.atk + c.hp == 0) continue; nx++; ex += Math.max(0, c.atk + c.hp - k.atk - k.hp); } boost = nx == 0 ? 0 : ex / nx;
        turnsLeft = s.hp <= 0 ? 6 : (int) Math.max(2, Math.min(8, 2 + s.hp / (2.0 + s.turn * 0.7)));
    }
    // ---- force du plateau et croissance
    /** Total attaque + vie d'un plateau moyen a chaque tour. Petit echantillon (plateaux de quatre parties reelles), recale sur la partie en cours. */
    static final double[] CURVE = {0, 4, 6, 16, 27, 43, 65, 95, 180, 330, 620, 1050, 2000, 3000, 5000, 7500}; private final double need, power, raw, edge, avg, boost; /** Poids du corps : compare a mes serviteurs actuels, a partir du tour 6. */ private double body(double stats) { return s.turn < 6 ? 0 : 1.2 * Math.min(3, stats / avg) * (tricks ? 0.6 : 1); } private final boolean tempo;
    /** Part des combats que mon plateau gagne vraiment, d'apres le simulateur : les trois derniers, plus le prochain s'il est connu. -1 = inconnu. */
    private double edge() { double w = 0, v = 0; for (int t = s.turn - 3; t < s.turn; t++) { SimView.Odds o = d.fights.get(t); if (o == null) continue; double k = t == s.turn - 1 ? 4 : t == s.turn - 2 ? 2 : 1; for (GameTracker.Player q : s.players) if (!q.me && q.hp <= 0 && q.board != null && q.board.turn == t) k *= 0.2; /* joueur elimine : victoire facile, elle ne dit rien de la suite */ w += k; v += k * (o.won + o.tied / 2) / 100; } SimView.Odds n = d.spot != null && d.spot.turn == s.turn ? d.spot : d.buys != null && d.buys.turn == s.turn ? d.buys.base : null; if (n != null) { w += 5; v += 5 * (n.won + n.tied / 2) / 100; } if (w < 1.5) return -1; double r = v / w; SimView.Odds o = d.fights.get(s.turn - 1); /* une defaite sans espoir au dernier combat pese plus que d'anciennes victoires faciles */ return n == null && o != null && o.won + o.tied / 2 < 10 && total(s.board) < 0.7 * expected(s, s.turn) ? Math.min(r, 0.3) : r; }
    /** En fin de partie les stats seules mentent (boucliers, rales, invocations) : les chances reelles les corrigent. */
    private double strong(double sum, double need, double edge) { if (edge < 0 || s.turn < 8) return sum; double q = 0.45 + 0.9 * edge, k = Math.min(1, (s.turn - 7) / 3.0), z = sum / Math.max(1, need); return need * (z + k * (q - z) * (edge >= 0.5 && z < q || edge < 0.4 && z > q ? 1 : 0)); }
    private boolean tricks; private int mechs; /* plateau qui gagne par ses effets de combat, pas par ses stats */
    private static final List<String> KEYS = Arrays.asList("Bouclier divin", "Réincarnation", "Venimeux", "Toxicité");
    private static boolean trick(String id) { Card c = cards.get(id); Graph.Node n = Graph.nodes.get(id); if (n != null && n.fights) return true; if (c == null || c.spell) return false; for (String k : KEYS) if (c.has.contains(k) || c.want.contains(k)) return true; return c.tags.contains("Repop") || c.tags.contains("Scam") || c.tags.contains("Cleave"); }
    /** Valeur en combat des effets que les stats ne montrent pas. Compte a partir du tour 9. */
    private double combat(String id) { if (s.turn < 9) return 0; Card c = cards.get(id); if (c != null && c.spell) return 0; double r = 0; if (trick(id)) r += tricks ? 1.4 : 0.5; if (id.equals("BGS_012")) r += Math.min(4, mechs) * 0.8; if (c != null && c.tags.contains("Scam") && raw < 0.6 * need) r += 0.8; return r; }
    static double curve(int t) { return CURVE[Math.max(1, Math.min(CURVE.length - 1, t))]; }
    static double total(List<GameTracker.Minion> l) { double r = 0; for (GameTracker.Minion m : l) r += m.atk + m.health; return r; }
    static double hit(int turn) { return Math.min(15, 1.5 + turn * 1.2); } // degats courants d'une defaite a ce tour
    static double expected(GameTracker.State s, int turn) { double w = 0, v = 0; for (GameTracker.Player q : s.players) if (!q.me && q.board != null && !q.board.minions.isEmpty() && s.turn - q.board.turn <= 3 && q.board.turn >= 3) { double k = 1.0 / Math.max(1, s.turn - q.board.turn); w += k; v += k * Math.max(0.5, Math.min(2.5, total(q.board.minions) / curve(q.board.turn))); } return curve(turn) * (v + 0.5) / (w + 0.5); } // les plateaux recents comptent plus
    // ---- degats infliges a mon propre heros : cartes qui en causent, et cartes qui les annulent
    private static final List<String> SHIELD = Arrays.asList("BG32_873", "BG26_174", "BG31_873", "BG34_Giant_300", "BG34_Giant_596");
    private static double wounds(String id) { return id.equals("BG26_524") ? 2 : id.equals("BG32_892") ? 1.5 : id.equals("BGS_004") ? 1.3 : id.equals("BG30_106") || id.equals("BG28_905") || id.equals("BG27_011") || id.equals("BGDUO31_210") ? 1 : id.equals("BG26_525") || id.equals("BG26_522") || id.equals("BG26_528") ? 0.4 : 0; }
    private double wound; private String hurter = ""; private int shields;
    private void selfDamage() { double top = 0; for (GameTracker.Minion m : s.board) { String id = base(m.cardId); if (SHIELD.contains(id)) shields++; double x = wounds(id); wound += x; if (x > top) { top = x; hurter = id; } }
        if (wound < 1) { List<String> soon = new ArrayList<String>(s.mine.keySet()); for (GameTracker.ShopCard c : s.shop) soon.add(c.cardId); for (String i : soon) { double x = wounds(base(i)); if (x >= 1 && x > top) { top = x; hurter = base(i); } } if (top >= 1) wound = 1; } } // en main ou en vente : le lien compte deja
    /** Valeur de protection : perdre la seule carte qui annule ces degats coute des PV a chaque tour. */
    private double guard(String id, boolean fresh) { if (wound < 1 || !SHIELD.contains(id)) return 0; if (fresh) return shields > 0 ? 0 : s.hp <= 20 ? 2.5 : 1.5; return shields > 1 ? 0.5 : s.hp <= 25 ? 6 : 4; }
    private final Map<String, Double> grown = new HashMap<String, Double>(); private double common, observed;
    /** Croissance vraiment mesuree : mes serviteurs maintenant, compares a la fin du tour precedent (combat compris). */
    private void observe() {
        List<GameTracker.Minion> old = new ArrayList<GameTracker.Minion>(s.before); Map<String, Integer> n = new HashMap<String, Integer>(); double low = 1e9; int hit = 0;
        for (GameTracker.Minion m : s.board) for (GameTracker.Minion o : old) if (o.cardId.equals(m.cardId) && o.golden == m.golden) { double g = Math.max(0, m.atk + m.health - o.atk - o.health); String id = base(m.cardId); Double v = grown.get(id); grown.put(id, v == null ? g : Math.max(v, g)); observed += g; low = Math.min(low, g); hit++; old.remove(o); break; }
        common = hit >= 3 ? low * hit : 0;
    }
    /** Mesure si je l'ai deja, sinon estimation. Une carte qui renforce tout le plateau recoit le gain commun. */
    double growth(String id) { double g = guess(id); Card c = cards.get(id); Double v = grown.get(id); if (c == null || c.grow == null || v == null) return g; boolean one = c.grow[1].equals("one"); return Math.max(g, one ? v : common); }
    /** Stats gagnees par tour grace a cette carte, avec mon plateau actuel. Estimation d'apres le texte. */
    private double guess(String id) {
        Card c = cards.get(id); int n = Math.max(1, s.board.size()); if (c == null) return 0;
        if (id.equals("BG26_ICC_901") || id.equals("BG_LOE_077") || id.equals("BG25_354") || id.equals("BG35_883")) { String w = id.equals("BG26_ICC_901") ? "end" : id.equals("BG_LOE_077") ? "cry" : id.equals("BG25_354") ? "fight" : "aim"; double r = 0; for (GameTracker.Minion m : s.board) { Card k = cards.get(base(m.cardId)); if (k == null || k.grow == null) continue; String g = k.grow[0]; if (g.equals(w) || w.equals("fight") && g.equals("summon") || w.equals("cry") && g.equals("once")) r += (w.equals("fight") ? 0.5 : 1) * growth(k.id) * (m.golden && !grown.containsKey(k.id) ? 2 : 1); } return r; }
        if (c.grow == null) return 0; String t = c.grow[0], to = c.grow[1]; int spells = get(count, "Sorts de taverne"); double f = t.equals("spell") ? 1.2 + 0.4 * Math.min(4, spells) : t.equals("aim") ? 0.8 + 0.2 * Math.min(4, spells) : t.equals("hurt") ? 0.5 + Math.min(5, wound) : t.equals("gold") ? s.maxGold / 5.0 : t.equals("cheap") ? 1.5 : t.equals("discard") ? 0.4 + get(count, "Défausse") * 0.7 : t.equals("hand") ? 2 : t.equals("summon") ? 1.5 + 1.2 * Math.min(4, get(count, "Râles d’agonie") + get(count, "Râles d'agonie")) * (1 + get(s.mine, "BG25_354")) : t.equals("find") ? 0.6 : t.equals("cry") ? 0.5 + 0.5 * get(count, "Cris de guerre") : t.equals("key") ? 0.4 + 0.5 * get(count, "Bouclier divin") : t.equals("play") ? 1.5 : t.equals("once") ? 1 : 1;
        double pump = c.grow[2].equals("T") ? 10 + s.turn * 1.5 + 6 * get(count, "Taverne renforcée") : Integer.parseInt(c.grow[2]);
        double k = to.startsWith("fam:") ? Math.min(7, get(count, to.substring(4)) + (c.fam.contains(to.substring(4)) ? 1 : 0)) : to.equals("all") ? n : to.equals("two") ? Math.min(2, n) : to.equals("type") ? Math.min(3, n) : to.equals("tavern") ? 2.5 : to.equals("spells") ? 1 + 0.4 * Math.min(4, spells) : to.equals("gems") ? 1.5 * get(count, "Gemmes de sang") : 1;
        return pump * f * k * (c.grow[3].equals("1") ? 1.5 : 1);
    }
    // ---- graphe : ce que chaque carte change a la croissance de tout le plateau
    private Graph.Board net; private double cal = 1; private final Map<String, Double> netGain = new HashMap<String, Double>();
    static Graph.Board graph(GameTracker.State s, Collection<String> ids) { Graph.Ctx c = new Graph.Ctx(); c.gold = Math.max(3, Math.min(14, s.maxGold > 0 ? s.maxGold : s.turn + 2)); c.hurtCost = 0.03 * expected(s, s.turn + 1) * (s.hp > 0 && s.hp <= 20 ? 2 : 1); return new Graph.Board(ids, c); }
    private void net() { List<String> ids = new ArrayList<String>(); for (GameTracker.Minion m : s.board) ids.add(base(m.cardId)); net = graph(s, ids); if (observed > 0 && net.all > 5) cal = Math.max(0.5, Math.min(8, observed / net.all)); }
    double linked(String id, boolean fresh) { if (Graph.nodes.isEmpty() || s.turn < 4) return 0; if (net == null) net(); String k = id + fresh; Double v = netGain.get(k); if (v == null) netGain.put(k, v = Math.max(0, (fresh ? net.gain(id) : net.loss(id)) * cal)); return v; }
    /** Bonus de valeur : grossir compte surtout du tour 5 au tour 10, moins si je risque de mourir avant d'en profiter. */
    private double scaling(String id, boolean fresh) { if (s.turn < 4) return 0; double g = Math.max(Graph.nodes.containsKey(id) ? 0.6 * growth(id) : growth(id), linked(id, fresh)); return g <= 0 ? 0 : Math.max(1.9 * Math.min(1.5, g / (0.11 * expectedNext())) * (s.turn == 4 ? 0.5 : 1) * (turnsLeft <= 2 ? 0.4 : 1), s.turn < 6 ? 0 : 1.2 * Math.min(1.8, 0.6 * g * Math.min(3, turnsLeft - 1) / avg)); } // compare aussi a mes propres serviteurs
    private double next = -1; private double expectedNext() { if (next < 0) next = expected(s, s.turn + 1); return next; }
    private void seen(String id, boolean golden) { add(taken, base(id), golden ? 3 : 1); }
    private static void add(Map<String, Integer> m, String k, int n) { m.put(k, get(m, k) + n); }
    private static int get(Map<String, Integer> m, String k) { Integer v = m.get(k); return v == null ? 0 : v; }
    boolean available(Card c) { if (c.tier > 6) return false; if (c.fam.isEmpty() || c.fam.contains("Tous types") || !d.complete) return true; for (String f : c.fam) if (d.tribes.contains(f)) return true; return false; }

    /** Valeur d'une carte pour moi maintenant. fresh = pas encore a moi (les copies comptent alors pour le triple). */
    double worth(String id, boolean fresh) {
        String key = id + fresh; Double v = memo.get(key); if (v != null) return v; Card c = cards.get(id); Stats.Info x = Stats.info.get(id); int tier = c != null ? c.tier : x != null ? x.tier : 0; double r;
        if (c != null && c.spell) r = cast(c); else r = BASE[Math.max(1, Math.min(7, tier))];
        GameTracker.ShopCard q = new GameTracker.ShopCard(); q.cardId = id; double t = Advisor.tip(q, s, p.ways, Advisor.families(s)).score; int own = get2(s.mine, id);
        if (!fresh) t -= own >= 2 ? 3 : own == 1 ? 0.5 : 0; else if (own >= 2) t += BASE[Math.min(6, s.tier + 1)] * 0.35; // la recompense du triple decouvre un niveau au-dessus
        r += 0.8 * t;
        if (c != null) {
            double k = 0; for (String w : c.want) k += Math.min(4, get(count, w)) * 0.16; for (String h : c.has) k += Math.min(2, get(count, "+" + h)) * 0.2; for (String f : c.fam) k += Math.min(2, get(count, "+" + f)) * 0.12; r += Math.min(1.6, k);
            r += c.eco * gold1 * (s.turn <= 3 ? 0.95 : s.turn <= 5 ? 0.7 : s.turn <= 7 ? 0.5 : 0.2) * (tempo ? 0.4 : 1); /* un or de plus finit souvent en actualisation : il vaut moins que la moyenne */ r += Powers.passive(s.passive, c, s.tier) * gv; if (c.find && !c.spell) r += 0.25;
        }
        if (fresh && s.turn >= 6 && c != null && !c.spell && !p.ways.isEmpty()) { Advisor.Way w = p.ways.get(0); if (w.have >= 2 && own < 2) r += (w.comp.core.contains(id) ? 1.6 : w.comp.addon.contains(id) ? 0.6 : 0) * (own == 0 ? 1 : 0.6); } // piece qui manque a une compo deja lancee
        if (fresh) r += guard(id, true); r += combat(id); if (s.turn >= 10 && c != null && c.spell && (c.tags.contains("Éco") || c.tags.contains("Utilitaire") || c.eco > 0 || c.tags.contains("Pioche") && turnsLeft <= 2)) r -= s.hp > 0 && s.hp <= hit(s.turn) || s.turn >= 13 ? 1.6 : turnsLeft <= 2 ? 0.8 : 0.3; /* l'or de plus tard ne sert plus a rien */
        r += scaling(id, fresh); if (fresh && c != null && !c.spell) r += body(c.atk + c.hp + boost); if (tempo && fresh && c != null && !c.spell) r += Math.min(1.2, (c.atk + c.hp) / 14.0) - 0.4; // en danger : du corps tout de suite
        SimView.Odds o = fresh && d.buys != null && d.buys.turn == s.turn ? d.buys.cards.get(id) : null; // effet reel sur le prochain combat, compare aux autres cartes en vente
        if (o != null) r += tempo(id);
        memo.put(key, r); return r;
    }
    private static int get2(Map<String, Integer> m, String k) { return get(m, k); }
    private double gain(SimView.Odds o) { return o.won + o.tied / 2 - d.buys.base.won - d.buys.base.tied / 2; }
    double tempo(String id) {
        if (d.buys == null || d.buys.turn != s.turn || !d.buys.cards.containsKey(id)) return 0;
        if (Double.isNaN(meanGain)) { meanGain = 0; for (SimView.Odds o : d.buys.cards.values()) meanGain += gain(o) / d.buys.cards.size(); }
        return Math.max(-1.2, Math.min(1.2, (gain(d.buys.cards.get(id)) - meanGain) * 0.04 * (s.hp <= 15 ? 1.6 : 1)));
    }
    /** Ce que je perds en vendant ce serviteur. */
    double keep(GameTracker.Minion m) {
        String id = base(m.cardId); Card c = cards.get(id); Stats.Info x = Stats.info.get(id); double r = worth(id, false); int printed = c != null ? c.atk + c.hp : x != null ? x.atk + x.hp : 0, now = m.atk + m.health;
        if (printed > 0 && now > printed) r += Math.min(s.turn < 6 ? 3.5 : 1.8, 1.1 * Math.log(now / (double) printed) / Math.log(2)); r += body(now); r += guard(id, false); if (s.turn >= 8 && need > 0) r += Math.min(3, 7 * Math.max(0, now / need - 0.12)); /* gros morceau du plateau : le vendre fait perdre le prochain combat */ if (c == null && Graph.nodes.containsKey(id) && Graph.nodes.get(id).chrono) r += 0.8; /* carte chronos : introuvable une fois vendue */ if (m.golden) r += 1.5; if (get(s.mine, id) == 2) r += 0.6; if (c == null && x == null) r += 2; // carte inconnue : prudence
        if (c != null && c.how.contains("la vente")) r -= 0.5; if (s.turn >= 6 && !p.ways.isEmpty()) { double b = 0; for (Advisor.Way w : p.ways.subList(0, Math.min(2, p.ways.size()))) if (w.have >= 2 || w.have == 1 && s.turn >= 8) b = Math.max(b, (w.comp.core.contains(id) ? 1.6 : w.comp.addon.contains(id) ? 0.6 : 0) * (w.have >= 2 ? 1 : 0.6)); r += b; } return r; // ne pas casser une compo lancee
    }

    // ---- actualisations
    private int left(Card c) { return Math.max(0, COPIES[c.tier] - get(taken, c.id)); }
    /** Pour chaque taverne tiree : valeurs des serviteurs (deux meilleurs) puis meilleur sort net de son prix. */
    private double[][] shops(int tier) {
        if (shops[tier] != null) return shops[tier]; List<Card> m = new ArrayList<Card>(), sp = new ArrayList<Card>(); int n = 0, ns = 0; for (Card c : pool) if (c.tier <= tier) { if (c.spell) { sp.add(c); ns++; } else if (left(c) > 0) { m.add(c); n += left(c); } }
        double[][] r = new double[SHOPS][3]; if (n == 0) return shops[tier] = r;
        int[] cum = new int[m.size()]; double[] val = new double[m.size()]; int a = 0; for (int i = 0; i < cum.length; i++) { a += left(m.get(i)); cum[i] = a; val[i] = worth(m.get(i).id, true); }
        for (double[] q : r) {
            q[0] = q[1] = -9; for (int j = 0; j < SLOTS[tier]; j++) { int k = Arrays.binarySearch(cum, rnd.nextInt(n) + 1); double v = val[k < 0 ? -k - 1 : k]; if (v > q[0]) { q[1] = q[0]; q[0] = v; } else if (v > q[1]) q[1] = v; }
            if (ns > 0) { Card c = sp.get(rnd.nextInt(ns)); q[2] = worth(c.id, true) - c.cost * gv; }
        }
        return shops[tier] = r;
    }
    /** w[g] : valeur attendue de g or quand il faut actualiser pour acheter. loss = ce que chaque achat fait perdre une fois les places libres (room) prises. */
    private double[] rolls(int tier, double loss, int price, int room) {
        double[][] sh = shops(tier), w = new double[room + 1][];
        for (int k = 0; k <= room; k++) { w[k] = new double[MAX + 1]; w[k][1] = 0.05; w[k][2] = 0.1; for (int g = 1; g <= MAX; g++) { double t = 0; for (double[] q : sh) t += pick(q, w, k, g - 1, loss); w[k][g] = Math.max(g < 3 ? w[k][g] : w[k][g - 1], t / sh.length); } }
        if (price > 0) return w[room]; double[] r = new double[MAX + 1]; for (int g = 0; g <= MAX; g++) { double t = 0; for (double[] q : sh) t += pick(q, w, room, g, loss); r[g] = Math.max(w[room][g], t / sh.length); } return r; // une actualisation gratuite, pas plus
    }
    private static double pick(double[] q, double[][] w, int k, int g, double loss) {
        double b = w[k][g], one = k > 0 ? 0 : loss, two = k > 1 ? 0 : loss; int a = Math.max(0, k - 1), c = Math.max(0, k - 2);
        if (g >= 3) b = Math.max(b, q[0] - one + w[a][g - 3]); if (g >= 6) b = Math.max(b, q[0] + q[1] - one - two + w[c][g - 6]); if (g >= 1 && q[2] > 0) b += Math.min(0.4, q[2]); return b;
    }
    private final Map<Integer, double[]> cache = new HashMap<Integer, double[]>();
    /** Valeur d'un tour complet : la premiere taverne est gratuite, puis on actualise. */
    private double turnValue(int turn, int tier, int gold) {
        if (gold < 0) return -99; gold = Math.min(MAX, gold); int k = turn * 10 + tier; double[] v = cache.get(k);
        if (v == null) { double loss = typical(turn); double[][] w = {rolls(tier, loss, 1, 0)}; v = new double[MAX + 1]; for (int g = 0; g <= MAX; g++) { double t = 0; for (double[] q : shops(tier)) t += pick(q, w, 0, g, loss); v[g] = t / SHOPS; } cache.put(k, v); }
        return v[gold];
    }
    /** Valeur du serviteur remplace a ce tour, plateau moyen : c'est ce qui rend les petites cartes inutiles plus tard. */
    private static double typical(int turn) { return turn < LOSS ? 0 : Math.min(4.2, 0.6 + 0.5 * (turn - LOSS)); }
    private int goldAt(int turn) { return Math.min(Math.max(10, s.maxGold), Math.max(s.maxGold + turn - s.turn, turn + 2)); }
    private double future(int turn, int tier, int cost, int depth, StringBuilder path) {
        if (depth <= 0) return END * BASE[tier]; int g = goldAt(turn); double stay = turnValue(turn, tier, g) + 0.9 * future(turn + 1, tier, Math.max(0, cost - 1), depth - 1, null), up = -99;
        if (tier < 6 && g >= cost) up = turnValue(turn, tier + 1, g - cost) * 0.97 + 0.9 * future(turn + 1, tier + 1, UP[tier + 1], depth - 1, null);
        if (path != null) { if (up > stay) { path.append(path.length() > 0 ? " · " : "").append("★").append(tier + 1).append(" au tour ").append(turn); future(turn + 1, tier + 1, UP[tier + 1], depth - 1, path); } else future(turn + 1, tier, Math.max(0, cost - 1), depth - 1, path); }
        return Math.max(stay, up);
    }

    // ---- recherche
    /** Avec des cartes qui donnent de l'or en main, on compare le tour avec et sans elles. */
    static Result solve(GameTracker.State s, SimView.Data d, Advisor.Plan p, Tavern.Advice a) {
        Result r = one(s, d, p, a); if (s.coins.isEmpty() || r == null || r.best == null) return r; List<GameTracker.Coin> l = new ArrayList<GameTracker.Coin>(s.coins); Collections.sort(l, new Comparator<GameTracker.Coin>() { public int compare(GameTracker.Coin x, GameTracker.Coin y) { boolean g = Counters.grows(x.id), h = Counters.grows(y.id); return g != h ? g ? 1 : -1 : x.gold - y.gold; } });
        GameTracker.State t = s.copy(); for (GameTracker.Coin c : l) t.gold += c.gold; Result q = one(t, d, p, a); if (q == null || q.best == null) return r; int spent = 0, need = 0; boolean buys = false; for (Step x : q.best.steps) { if (x.kind.equals("sell")) spent -= 1; else if (!x.kind.equals("roll")) spent += x.cost; need = Math.max(need, spent); if (x.kind.equals("buy") || x.kind.equals("up")) buys = true; }
        int miss = need - s.gold; boolean calm = q.danger.length() == 0 && s.hp > 15 && s.turn < 9; if (!buys && !calm && s.gold < 3 && !q.best.steps.isEmpty()) { buys = true; miss = 3 - s.gold; } /* menace : autant chercher */ if (!buys || miss <= 0 || q.best.value <= r.best.value + 0.3) { keepCoin(r, l); return r; }
        List<Step> play = new ArrayList<Step>(); int got = 0; for (GameTracker.Coin c : l) { if (got >= miss) break; if (calm && Counters.grows(c.id) && miss - got < 3) { keepCoin(r, l); return r; } Step x = new Step(); x.kind = "coin"; x.id = c.id; x.text = c.name; x.why = "Donne " + c.gold + " or, de quoi faire la suite."; play.add(x); got += c.gold; }
        int left = s.gold + got; for (Step x : q.best.steps) { if (x.kind.equals("sell")) left++; else if (!x.kind.equals("roll")) left -= x.cost; } List<Step> all = new ArrayList<Step>(play); for (Step x : q.best.steps) { if (x.kind.equals("roll")) { if (left <= 0) continue; x.cost = left; } all.add(x); } q.best.steps = all; q.ms += r.ms; return q;
    }
    private static void keepCoin(Result r, List<GameTracker.Coin> l) { for (GameTracker.Coin c : l) if (Counters.grows(c.id)) { r.notes.add("Garde " + c.name + " tant que l'or ne te manque pas : elle rapporte plus à chaque tour."); return; } }
    private static Result one(GameTracker.State s, SimView.Data d, Advisor.Plan p, Tavern.Advice a) {
        long t0 = System.nanoTime(); Result r; synchronized (Engine.class) { if (cards.isEmpty() || s.tier < 1 || s.turn < 1) return null; Engine e = new Engine(s, d, p); r = e.search(a); e.guide(r); }
        r.turn = s.turn; r.ms = (System.nanoTime() - t0) / 1000000; return r;
    }
    private Result search(Tavern.Advice a) {
        Result r = new Result(); final List<GameTracker.Minion> weak = new ArrayList<GameTracker.Minion>(s.board); final Map<GameTracker.Minion, Double> kv = new HashMap<GameTracker.Minion, Double>(); for (GameTracker.Minion m : weak) kv.put(m, keep(m));
        Collections.sort(weak, new Comparator<GameTracker.Minion>() { public int compare(GameTracker.Minion x, GameTracker.Minion y) { return Double.compare(kv.get(x), kv.get(y)); } });
        int n = Math.min(7, s.shop.size()), price = s.rollCost; double[] w = new double[n]; int[] cost = new int[n]; boolean[] spell = new boolean[n];
        for (int i = 0; i < n; i++) { GameTracker.ShopCard c = s.shop.get(i); Card k = cards.get(base(c.cardId)); spell[i] = k != null ? k.spell : c.spell; cost[i] = c.cost >= 0 ? c.cost : k != null ? k.cost : 3; double real = c.atk + c.hp; w[i] = (k != null && !k.spell && real > 0 ? body(real) - body(k.atk + k.hp + boost) : 0) + (k == null && Stats.info.get(base(c.cardId)) == null ? 0.5 + body(real) : worth(base(c.cardId), true) + (c.cardId.endsWith("_G") ? 2.5 : 0)); }
        boolean canUp = s.tier < 6 && s.upCost >= 0; StringBuilder path = new StringBuilder(); double stay = 0.9 * future(s.turn + 1, s.tier, Math.max(0, s.upCost - 1), turnsLeft, null), up = canUp ? 0.9 * future(s.turn + 1, s.tier + 1, UP[s.tier + 1], turnsLeft, null) : 0;
        double bonus = up - stay; if (a != null) bonus += Math.max(-1.2, Math.min(1.2, (a.score - 50) * 0.022)); // ce que font les vrais joueurs, ajuste a la partie
        if (s.turn >= 5 && s.tierTurn == s.turn - 1) bonus -= 1.2; // deux montees de suite : le plateau prend du retard
        double die = d.buys != null && d.buys.turn == s.turn ? d.buys.base.die : 0; if (die >= 5) { bonus -= die * 0.05; r.danger = Math.round(die) + " % de risque d'être éliminé au prochain combat avec ton plateau actuel."; }
        for (GameTracker.Minion m : weak) { String id = base(m.cardId); if (!r.kept.containsKey(id) || kv.get(m) < r.kept.get(id)) r.kept.put(id, kv.get(m)); } r.gold1 = gv;
        if (tempo) { bonus -= 2.5 + 3.5 * Math.min(1, hit(s.turn) / Math.max(1, s.hp)); if (r.danger.length() == 0) r.danger = String.format(Locale.FRANCE, edge >= 0.5 && s.turn >= 9 ? "Attention : une défaite coûte jusqu'à %3$.0f PV. Mais ton plateau gagne : renforce-le sans le casser." : "Danger : ton plateau fait %1$.0f de stats, la partie environ %2$.0f, et une défaite coûte jusqu'à %3$.0f PV. Priorité à la force.", raw, need, hit(s.turn)); }
        double[][] ws = new double[80][]; double mean = 0; for (double[] q : shops(s.tier)) mean += Math.max(0, q[0]) / SHOPS; Line bestUp = null, bestStay = null; hero = hero(w, spell, weak, kv, mean); if (s.powerCost >= 0 && hero.keep.length() > 0) r.notes.add(hero.keep);
        for (int mask = 0; mask < 1 << n; mask++) for (int u = 0; u < (canUp ? 2 : 1); u++) for (int h = 0; h < (s.powerCost >= 0 && hero.value > 0 ? 2 : 1); h++) {
            int spent = (u == 1 ? s.upCost : 0) + (h == 1 ? s.powerCost : 0), minions = 0; double v = u == 1 ? bonus : 0; Map<String, Integer> twice = new HashMap<String, Integer>();
            for (int i = 0; i < n; i++) if ((mask >> i & 1) == 1) { spent += cost[i]; v += w[i]; if (spell[i]) v -= 0.12; /* pas de sort pour un gain insignifiant */ else { minions++; String id = base(s.shop.get(i).cardId); add(twice, id, 1); if (get(twice, id) == 2 && get(s.mine, id) == 1) v += 3; if (get(s.mine, id) >= 2) minions -= 2; } }
            int space = 7 - s.board.size(), room0 = Math.max(0, space - s.handMinions), full = Math.max(0, minions - room0), sell = Math.max(full, spent - s.gold); if (sell > weak.size() || sell > 4) continue;
            for (int i = 0; i < sell; i++) v -= kv.get(weak.get(i)) + (i >= full ? 0.4 : 0); int gold = Math.min(MAX, s.gold + sell - spent); if (gold < 0) continue;
            if (h == 1) { v += hero.value + (hero.up && u == 1 ? 0.3 : 0); if (hero.steal >= 0 && (mask >> hero.steal & 1) == 1) v -= hero.value - 0.1; if (hero.later && spent + 3 > s.gold + sell) v -= 0.6 * hero.value; if (hero.cleans && sell > 0) v -= 0.5 * hero.value; }
            int room = Math.max(0, Math.min(3, room0 - minions + sell)); double loss = sell < weak.size() ? Math.max(0, (kv.get(weak.get(sell)) + kv.get(weak.get(Math.min(weak.size() - 1, sell + 1)))) / 2 - gv) : 0; int k = u * 40 + room * 8 + sell; double[] z = ws[k]; if (z == null) z = ws[k] = rolls(s.tier + u, loss, price, room); v += z[gold] * (s.turn <= 3 ? 0.85 : 0.94); /* on ne tombe pas toujours sur ce que la moyenne promet */ if (s.turn >= 5 && room0 > 0) v += 0.6 * Math.min(room0, minions - sell); /* une place vide ne se bat pas */
            double cold = 0; int ice = -1; if (gold < 3) for (int i = 0; i < n; i++) if ((mask >> i & 1) == 0 && (w[i] - mean) * 0.7 > Math.max(cold, 0.35)) { cold = (w[i] - mean) * 0.7; ice = i; } // geler une bonne carte trop chere
            for (int i = 0; i < n; i++) if ((mask >> i & 1) == 1) top(r, "buy" + base(s.shop.get(i).cardId), v); if (u == 1) top(r, "up", v); if (h == 1) top(r, "power", v); if (mask == 0 && u == 0 && h == 0 && sell == full && gold >= price) top(r, "roll", v); for (int i = 0; i < sell; i++) top(r, "sell" + base(weak.get(i).cardId), v); if (gold < 3) top(r, "freeze", v + cold);
            v += cold; Line b = u == 1 ? bestUp : bestStay; if (b != null && b.value >= v) continue;
            Line l = new Line(); l.value = v; l.up = u == 1; l.rolls = ice >= 0 || price > 0 && gold < price ? 0 : gold; for (int i = 0; i < sell; i++) l.steps.add(step("sell", base(weak.get(i).cardId), weak.get(i).name, -1, i < full ? "Ton serviteur le moins utile, pour faire de la place." : "Il manque " + (spent - s.gold) + " or pour ce plan."));
            Step ps = h == 1 ? step("power", s.power, s.powerName, s.powerCost, hero.why) : null; if (ps != null && hero.first) l.steps.add(ps);
            for (int pass = 0; pass < 2; pass++) { if (pass == 1 && u == 1) l.steps.add(step("up", "", "" + (s.tier + 1), s.upCost, "")); for (int i = 0; i < n; i++) if ((mask >> i & 1) == 1 && (eco(i) ? 0 : 1) == pass) l.steps.add(step("buy", base(s.shop.get(i).cardId), s.shop.get(i).name, cost[i], "")); }
            if (ps != null && !hero.first && (hero.later || ice >= 0 || l.rolls == 0)) l.steps.add(ps); if (ice >= 0) l.steps.add(step("freeze", base(s.shop.get(ice).cardId), s.shop.get(ice).name, 0, "Bonne carte que tu ne peux pas payer ce tour : tu la retrouveras au suivant.")); else if (l.rolls > 0) l.steps.add(step("roll", "", "" + gold, gold, "")); if (ps != null && !l.steps.contains(ps)) l.steps.add(ps);
            if (u == 1) bestUp = l; else bestStay = l;
        }
        r.best = bestUp != null && (bestStay == null || bestUp.value > bestStay.value) ? bestUp : bestStay; r.other = r.best == bestUp ? bestStay : bestUp; if (r.best == null) return r;
        for (Line l : new Line[]{r.best, r.other}) if (l != null) for (Step q : l.steps) explain(q, a, bonus);
        future(s.turn + 1, s.tier + (r.best.up ? 1 : 0), r.best.up ? UP[s.tier + 1] : Math.max(0, s.upCost - 1), turnsLeft, path); r.curve = path.toString();
        double top = 0; for (int i = 0; i < n; i++) if (!spell[i]) top = Math.max(top, w[i]); hunts(r, r.best.up ? s.tier + 1 : s.tier, weak, kv, top); return r;
    }
    private static void top(Result r, String k, double v) { Double o = r.tried.get(k); if (o == null || o < v) r.tried.put(k, v); }
    /** A acheter avant de monter : ce qui rend de l'or tout de suite. */
    private boolean eco(int i) { Card c = cards.get(base(s.shop.get(i).cardId)); return c != null && c.spell && c.eco > 0; }
    private Step step(String kind, String id, String text, int cost, String why) { Step q = new Step(); q.kind = kind; q.id = id; String n = id.length() > 0 ? Stats.name(id) : null; q.text = text == null || text.length() == 0 ? n == null ? id : n : text; q.cost = cost; q.why = why; return q; }
    private void explain(Step q, Tavern.Advice a, double bonus) {
        if (q.kind.equals("up")) { q.why = (s.turn <= 4 ? "Monter tôt coûte peu de force et ouvre de meilleures cartes." : bonus > 0.8 ? "Sur tes prochains tours, les cartes du niveau au-dessus valent plus que ce que tu achèterais maintenant." : "Rien en vente ne vaut autant que le niveau suivant.") + (a == null ? "" : String.format(Locale.FRANCE, " %.0f %% des joueurs montent ici.", a.percent)); return; }
        if (q.kind.equals("power")) return; if (!q.kind.equals("buy")) return;
        List<String> w = new ArrayList<String>(); Card c = cards.get(q.id); GameTracker.ShopCard x = new GameTracker.ShopCard(); x.cardId = q.id; Advisor.Tip t = Advisor.tip(x, s, p.ways, Advisor.families(s));
        if (c != null && c.how.length() > 0 && (c.spell || c.eco >= 0.5 && s.turn <= 7)) w.add("Éco : " + c.how + "."); for (String y : t.why) if (w.size() < 3 && !y.startsWith("Rien de") && !y.startsWith("Pas de")) w.add(y);
        if (d.buys != null && d.buys.turn == s.turn && d.buys.cards.containsKey(q.id)) { double g = gain(d.buys.cards.get(q.id)); if (g >= 3) w.add(String.format(Locale.FRANCE, "En combat simulé : +%.0f points de victoire contre %s.", g, d.buys.name(s))); }
        if (c != null && w.size() < 3) for (String m : c.want) if (get(count, m) >= 2 && !c.fam.contains(m)) { w.add("Profite de tes " + get(count, m) + " cartes « " + m + " »."); break; }
        double gr = growth(q.id); if (s.turn >= 5 && gr >= 0.05 * need) w.add(0, String.format(Locale.FRANCE, "Grossit : environ +%.0f de stats par tour avec ton plateau.", gr)); if (boost >= 4 && c != null && !c.spell && s.turn >= 6) w.add("Vendu avec des stats gonflées par ta taverne."); if (w.size() > 3) w = w.subList(0, 3);
        if (guard(q.id, true) > 1) w.add(0, "Annule les dégâts que " + name(hurter) + " inflige à ton héros."); if (w.size() > 3) w = w.subList(0, 3);
        if (w.isEmpty()) w.add(c != null && c.spell ? "Bon sort pour son prix." : s.turn <= 5 ? "Meilleur corps disponible pour tenir les premiers combats." : "Meilleure carte en vente pour ton plateau."); q.why = join(w, " ");
    }
    // ---- pouvoir du heros et sorts : notes sur leur effet
    private static class Hero { double value; boolean first, later, cleans, up; int steal = -1; String why = "", keep = ""; } private Hero hero = new Hero();
    /** Valeur de stats gagnees une fois pour toutes, comparees a un plateau normal a ce tour. */
    private double stats(double g) { return 4.5 * g / Math.max(25, expected(s, s.turn)) * (tempo ? 1.3 : 1); }
    /** Valeur d'un renfort qui dure un seul combat : forte quand le combat est serre. */
    private double brawl() { if (s.board.isEmpty()) return 0; double e = edge < 0 ? 0.5 : edge; return (0.35 + 2.2 * Math.max(0, 0.5 - Math.abs(e - 0.5))) * (s.hp <= hit(s.turn) * 1.5 ? 1.5 : 1); }
    /** Une carte qui arrive en main : elle ne vaut presque rien si le plateau est plein de meilleurs serviteurs. */
    private double card(int tier, double plus) { double v = BASE[Math.max(1, Math.min(7, tier))] + plus; if (s.board.size() + s.handMinions >= 7) { double low = 99; for (GameTracker.Minion m : s.board) low = Math.min(low, keep(m)); v = Math.max(0.35 + 0.3 * gv, v - 0.9 * low + gv); } return v; }
    private double cast(Card c) {
        String[] f = Powers.spell(c.id); if (f == null) return c.eco > 0 ? 0.05 + (c.tags.contains("Utilitaire") ? c.cost * gv * 0.8 : 0) : 0.05 + c.cost * gv * 0.45; double a = Double.parseDouble(f[1]); String k = f[0]; int n = s.board.size();
        if (k.equals("card")) return 0.75 * card(a > 0 ? (int) a : s.tier, 0); if (k.equals("disc")) return card(a > 0 ? (int) a : s.tier, 0.4); if (k.equals("two")) return 1.3 * card(a > 0 ? (int) a : Math.max(1, s.tier - 1), 0); if (k.equals("lasso")) { double t = 0; int m = 0; for (GameTracker.ShopCard q : s.shop) { Card x = cards.get(base(q.cardId)); if (x != null && !x.spell) { t += Math.min(BASE[s.tier] + 1.5, BASE[x.tier] + 0.3); m++; } } return m == 0 ? 0 : 0.8 * t / m; }
        if (k.equals("fight")) return a * brawl(); if (k.equals("gold")) return n < 2 ? 0 : 1.1 * BASE[Math.min(6, s.tier)]; if (k.equals("armor")) return s.hp <= hit(s.turn) * 2 ? 2 : 0.4; if (k.equals("eat")) { double t = 0; int m = 0; for (GameTracker.ShopCard q : s.shop) if (q.atk + q.hp > 0) { t += q.atk + q.hp; m++; } return get(count, "Démon") == 0 ? 0 : stats(a * (m == 0 ? 6 : t / m)); }
        double plus = tag("TAVERN_SPELL_ATTACK_INCREASE") + tag("TAVERN_SPELL_HEALTH_INCREASE"); a += plus; for (GameTracker.ShopCard q : s.shop) if (q.cardId.equals(c.id)) a = Math.max(a, q.boost);
        if (k.equals("grow") || k.startsWith("growfam:")) { double g = a * (k.equals("grow") ? Math.min(1, n) : Math.min(7, get(count, k.substring(8)))) ; return 1.9 * Math.min(1.5, g / (0.11 * expectedNext())) * (turnsLeft <= 2 ? 0.4 : 1); } if (k.equals("always")) return Math.min(2, 0.05 * a * Math.min(5, turnsLeft)) * Math.min(1, 60 / expectedNext()); if (k.equals("shop")) return 0.15;
        double m = k.equals("one") ? Math.min(1, n) : k.equals("all") ? n : k.equals("type") ? Math.min(4, n) : k.equals("four") ? Math.min(4, n) : k.equals("shield") ? get(count, "Bouclier divin") : k.startsWith("fam:") ? 0.5 + get(count, k.substring(4)) : 1; return stats(a * m);
    }
    private int tag(String t) { Integer n = s.tags.get(t); return n == null ? 0 : n; }
    private GameTracker.Minion biggest() { GameTracker.Minion b = null; for (GameTracker.Minion m : s.board) if (b == null || m.atk + m.health > b.atk + b.health) b = m; return b; }
    private static String called(GameTracker.Minion m) { return m.name != null && m.name.length() > 0 ? m.name : name(base(m.cardId)); }
    /** Ce que vaut le pouvoir ce tour, quand le jouer et sur quoi, ou pourquoi le garder. */
    private Hero hero(double[] w, boolean[] spell, List<GameTracker.Minion> weak, Map<GameTracker.Minion, Double> kv, double mean) {
        Hero h = new Hero(); if (s.powerCost < 0) return h; Powers.Power p = Powers.of(s.power); int n = s.board.size(); double cost = s.powerCost * gv; if (p == null) { h.value = Math.max(0.2, cost * 0.95); h.why = "Effet que je ne sais pas noter : à toi de juger."; return h; }
        if (s.turn < p.turn) { h.keep = "Pouvoir : disponible au tour " + p.turn + "."; return h; } if (s.tier < p.tier) { h.keep = "Pouvoir : disponible en taverne ★" + p.tier + "."; return h; } h.first = p.first; String k = p.what; double fam = p.fam.length() == 0 ? 0 : 0.15 * Math.min(4, get(count, p.fam)); GameTracker.Minion big = biggest(), low = weak.isEmpty() ? null : weak.get(0); double lost = low == null ? 0 : kv.get(low);
        if (k.equals("disc") || k.equals("card") || k.equals("undead")) { boolean disc = k.equals("disc"); h.value = card(s.tier + (int) p.a, disc ? 0.4 + fam : fam) * (disc ? 1 : 0.8); if (k.equals("undead")) { if (get(count, "Mort-vivant") == 0) { h.value = 0; h.keep = "Pouvoir : garde-le, il te faut un Mort-vivant."; } else h.value -= Math.min(h.value, lost); } h.why = disc ? "Avant d'acheter : la carte découverte peut changer tes achats." : "Avant d'acheter : regarde d'abord ce que tu reçois."; if (n + s.handMinions >= 7) h.why = "Plateau plein : cherche une carte meilleure que ton plus faible, ou un triple."; }
        else if (k.equals("bought")) { h.value = card(Math.max(1, Math.min(6, Math.max(s.powerN1, 1) + 1)), 0.4); h.later = false; h.why = "Après tes achats : chaque serviteur acheté ce tour améliore la découverte."; }
        else if (k.equals("steal") || k.equals("heist")) { int b = -1; double t = 0; for (int i = 0; i < w.length; i++) { if (!spell[i] && (b < 0 || w[i] > w[b])) b = i; t += Math.max(0, w[i]) * 0.45; } if (b >= 0) { h.value = Math.max(0, (k.equals("heist") ? t : w[b] + p.a) - (n >= 7 ? lost : 0)); if (k.equals("steal")) h.steal = b; h.why = k.equals("heist") ? "Prends toute la taverne quand plusieurs cartes te servent." : "Prends " + shopName(b) + " sans payer ses 3 or."; if (h.value < cost + 0.3) { h.keep = "Pouvoir : garde-le, rien en vente ne le mérite."; h.value = 0; } } }
        else if (k.equals("fresh") || k.equals("foe") || k.equals("spells")) { double up = 0; if (k.equals("fresh")) { for (double[] q : shops(Math.min(6, s.tier + 1))) up += Math.max(0, q[0]) / SHOPS; up = Math.max(0, up - mean); } h.later = true; h.value = k.equals("fresh") ? 0.4 * gv + 0.75 * up : k.equals("foe") ? 0.4 * gv + 0.5 * Math.max(0, best(foe()) - mean) : 0.9 * gv + 0.15 * Math.min(4, get(count, "Sorts de taverne")); h.why = k.equals("fresh") ? "Achète d'abord ce qui te plaît, puis joue-le à la place d'une actualisation en gardant 3 or." : k.equals("foe") ? "À la place d'une actualisation, en gardant 3 or : tu vois les cartes de ton dernier adversaire." : "Quand tu veux des sorts : garde de l'or pour les acheter."; }
        else if (k.equals("upgrade") || k.equals("replace")) { h.value = (k.equals("upgrade") ? BASE[Math.min(6, s.tier + 1)] - BASE[s.tier] + 0.3 : 0.5 * gv) * (s.gold >= s.powerCost + 3 ? 1 : 0.25); h.why = k.equals("upgrade") ? "Avant d'acheter, sur la carte la moins utile : tu en choisis une meilleure à la place." : "Avant d'acheter, sur la carte la moins utile de la taverne."; }
        else if (k.equals("stat") || k.equals("random") || k.equals("tier") || k.equals("gems") || k.equals("plain")) { double g = k.equals("stat") || k.equals("random") ? Math.max(p.a, s.powerN1 + s.powerN2) : k.equals("tier") ? p.a * s.tier : k.equals("gems") ? p.a * (2 + tag("BACON_BLOODGEMBUFFATKVALUE") + tag("BACON_BLOODGEMBUFFHEALTHVALUE")) : 0; if (k.equals("plain")) for (GameTracker.Minion m : s.board) { Card c = cards.get(base(m.cardId)); if (c != null && c.fam.isEmpty()) g += p.a; } h.value = n == 0 ? 0 : 1.2 * stats(g) + (k.equals("gems") ? 0.12 * Math.min(4, get(count, "+Gemmes de sang")) : 0); if (h.value > 0 && s.powerCost == 0) h.value += 0.15; h.why = target(big, k.equals("random") ? "Après tes achats : il renforce des serviteurs au hasard." : k.equals("plain") ? "Après tes achats : il renforce tes serviteurs sans famille." : "Après tes achats, sur un serviteur que tu vas garder : "); if (h.value <= 0) h.keep = "Pouvoir : garde-le, il faut un serviteur à renforcer."; else if (h.value < 0.6 * cost) { h.keep = "Pouvoir : peu utile à ce stade, ton or sert mieux ailleurs."; h.value = 0; } }
        else if (k.equals("shield") || k.equals("reborn") || k.equals("fight")) { h.value = brawl() + (p.a > 0 && s.turn <= 6 ? 0.3 : 0); GameTracker.Minion t = big; if (!k.equals("fight")) for (GameTracker.Minion m : s.board) { Card c = cards.get(base(m.cardId)); if (c != null && (k.equals("reborn") ? c.tags.contains("Repop") || c.has.contains("Râles d’agonie") : c.tags.contains("Cleave") || c.has.contains("Venimeux"))) { t = m; h.value += 0.35; break; } } h.why = n == 0 ? "" : k.equals("fight") ? "En dernier, juste avant le combat, une fois ton plateau placé." : target(t, "En dernier, juste avant le combat, sur "); if (n == 0) h.keep = "Pouvoir : garde-le, tu n'as pas encore de serviteur."; else if (h.value < 0.5 * cost) { h.keep = edge > 0.5 ? "Pouvoir : pas besoin, tu gagnes déjà ce combat." : "Pouvoir : il ne changerait pas ce combat, garde ton or."; h.value = 0; } }
        else if (k.equals("cry")) { GameTracker.Minion t = null; double b = 0; for (GameTracker.Minion m : s.board) { Card c = cards.get(base(m.cardId)); if (c == null || !c.has.contains("Cris de guerre")) continue; double g = 0.35 + (c.tags.contains("Pioche") ? 0.8 * BASE[Math.max(1, s.tier - 1)] : c.eco > 0 ? 0.8 * c.eco * gv : 0) + Math.max(0.15, 0.6 * stats(growth(c.id))); if (g > b) { b = g; t = m; } } h.value = Math.min(3, b); if (t == null) h.keep = "Pouvoir : garde-le, tu n'as aucun Cri de guerre en jeu."; else h.why = target(t, "Relance le meilleur Cri de guerre : "); }
        else if (k.equals("third")) { String two = ""; for (Map.Entry<String, Integer> e : s.mine.entrySet()) if (e.getValue() == 2) { Card c = cards.get(e.getKey()), o = cards.get(two); if (c != null && (o == null || c.tier > o.tier)) two = c.id; } if (two.length() == 0) h.keep = "Pouvoir : garde-le jusqu'à avoir une paire."; else { h.first = true; h.value = 2.2 + 0.5 * BASE[Math.min(6, s.tier + 1)]; h.why = "Tu as deux " + name(two) + " : il te donne la troisième, donc un triple."; } }
        else if (k.equals("golden")) { GameTracker.Minion t = null; double b = 0; for (GameTracker.Minion m : s.board) { if (m.golden) continue; Card c = cards.get(base(m.cardId)); int tier = c == null ? 0 : c.tier; boolean core = false; for (Advisor.Way y : this.p.ways.subList(0, Math.min(2, this.p.ways.size()))) core |= y.have >= 2 && y.comp.core.contains(base(m.cardId)); double g = 0.55 * BASE[Math.max(1, tier)] + (core ? 2.2 : 0) + (tier >= 5 ? 1 : 0) + 0.4 * scaling(base(m.cardId), false); if (g > b) { b = g; t = m; } } if (t != null && (b >= 4 || tempo || s.turn >= 10)) { h.value = b; h.why = target(t, "Une seule fois dans la partie. Meilleure cible : "); } else h.keep = "Pouvoir : une seule fois dans la partie, garde-le pour une carte clé de ta compo."; }
        else if (k.equals("bank")) { int g = Math.max(s.powerN1, s.turn); if (tempo || s.turn >= 8 || g >= 7 && s.tier >= 3) { h.first = true; h.value = 0.7 * g * gv; h.why = "Une seule fois dans la partie : " + g + " or pour un gros tour."; } else h.keep = "Pouvoir : une seule fois, il gagne 1 or par tour. Garde-le pour un gros tour."; }
        else if (k.equals("gold") || k.equals("guess") || k.equals("rich") || k.equals("discount")) { h.value = cost + (k.equals("gold") ? 2 : k.equals("guess") ? p.a : k.equals("rich") ? Math.min(3, 0.5 * turnsLeft) : 0.6) * gv * (s.turn >= 9 ? 0.5 : 1); h.why = k.equals("rich") ? "Plus tôt tu augmentes ton or, plus il rapporte." : k.equals("guess") ? "À chaque tour : mise sur le plateau le plus fort." : k.equals("discount") ? "Juste avant d'acheter un sort." : "Au début du tour, pour profiter de l'or tout de suite."; if (k.equals("discount")) { boolean any = false; for (boolean x : spell) any |= x; if (!any) { h.value = 0; h.keep = "Pouvoir : garde-le, aucun sort en vente."; } } }
        else if (k.equals("cheaper")) { h.up = true; if (s.tier >= 6 || s.upCost <= 0) h.keep = "Pouvoir : inutile, ta montée ne coûte plus rien."; else { h.value = cost + 0.25 * gv; h.why = "Avant de monter : chaque or dépensé ici baisse le prix de la taverne."; } }
        else if (k.equals("trash") || k.equals("swap") || k.equals("devour") || k.equals("feed") || k.equals("discard") || k.equals("larva") || k.equals("pot")) { h.cleans = true; double in = k.equals("trash") ? BASE[Math.max(1, low == null ? 1 : Math.max(1, tierOf(low) - 1))] + 0.4 + 0.5 * gv : k.equals("swap") ? 0.8 * mean : k.equals("devour") ? 0.8 * lost + gv + 0.2 : k.equals("feed") ? stats(p.a) + 0.2 : k.equals("pot") ? 0.45 * BASE[s.tier] + 0.6 : k.equals("discard") ? 0.8 * BASE[s.tier] : cost + 0.6 * gv; double out = k.equals("larva") ? 0 : k.equals("discard") ? 0.6 * BASE[Math.max(1, s.tier - 1)] : lost; if (low == null && !k.equals("larva")) { h.keep = "Pouvoir : garde-le, tu n'as pas encore de serviteur."; return h; } h.value = in - out; if (k.equals("discard") && s.handMinions == 0) h.value = 0; if (h.value <= 0.1) { h.value = 0; h.keep = "Pouvoir : garde-le, tes serviteurs valent plus que l'échange."; } else h.why = k.equals("larva") ? "Chaque niveau rend tes Zergs meilleurs." : k.equals("discard") ? "Défausse la carte la moins utile de ta main." : target(low, "Sur ton serviteur le moins utile : "); }
        else if (k.equals("spell")) { h.value = 1.4 * gv + 0.15 * Math.min(4, get(count, "+Sorts de taverne")); h.why = p.first ? "Avant d'acheter : le sort reçu peut changer ton tour." : "Après ton meilleur sort du tour : il en donne une copie."; }
        else if (k.equals("dig")) { h.value = cost + 0.8 * gv; h.why = "Dès que tu as de l'or en trop : un serviteur doré au bout."; }
        return h;
    }
    private int tierOf(GameTracker.Minion m) { Card c = cards.get(base(m.cardId)); return c == null ? 1 : c.tier; }
    private String shopName(int i) { GameTracker.ShopCard c = s.shop.get(i); return c.name != null && c.name.length() > 0 ? c.name : name(base(c.cardId)); }
    private static String target(GameTracker.Minion m, String before) { return m == null || before.endsWith(".") ? before : before + called(m) + "."; }
    private GameTracker.Board foe() { GameTracker.Board b = null; for (GameTracker.Player q : s.players) if (!q.me && q.board != null && (b == null || q.board.turn > b.turn)) b = q.board; return b; }
    private double best(GameTracker.Board b) { double v = 0; if (b != null) for (GameTracker.Minion m : b.minions) v = Math.max(v, worth(base(m.cardId), true)); return v; }
    static String join(List<String> l, String by) { StringBuilder b = new StringBuilder(); for (String x : l) b.append(b.length() > 0 ? by : "").append(x); return b.toString(); }

    /** Cartes a chercher en actualisant, avec leur vraie chance d'apparaitre. */
    private void hunts(Result r, int tier, List<GameTracker.Minion> weak, Map<GameTracker.Minion, Double> kv, double top) {
        int all = 0; List<Card> l = new ArrayList<Card>(); for (Card c : pool) if (!c.spell && c.tier <= tier && left(c) > 0) { all += left(c); l.add(c); } if (all == 0) return;
        Collections.sort(l, new Comparator<Card>() { public int compare(Card a, Card b) { return Double.compare(worth(b.id, true), worth(a.id, true)); } }); int free = Math.max(0, s.maxGold - 3); r.rolls = s.rollCost == 0 ? 1 : Math.max(1, r.best.rolls >= 4 ? (r.best.rolls - 3) / s.rollCost : free);
        double floor = s.board.size() >= 7 && !weak.isEmpty() ? kv.get(weak.get(0)) : 0, bar = Math.max(floor + 0.4, top + 0.1); int good = 0;
        for (Card c : l) { if (worth(c.id, true) < bar) break; good += left(c); if (r.hunts.size() < 5) { Hunt h = new Hunt(); h.id = c.id; h.left = left(c); double q = 1 - Math.pow(1 - left(c) / (double) all, SLOTS[tier]); h.chance = 100 * q; h.all = 100 * (1 - Math.pow(1 - q, r.rolls)); int own = get(s.mine, c.id); h.why = own >= 2 ? "complète un triple" : own == 1 ? "fait une paire" : ""; r.hunts.add(h); } }
        r.good = 100 * (1 - Math.pow(1 - good / (double) all, SLOTS[tier]));
    }

    // ---- guides
    private void guide(Result r) {
        if (s.turn <= 7) { for (Card c : pool) if (c.eco >= 1 && c.tier <= Math.min(6, s.tier + 1)) r.eco.add(c); final Set<String> on = new HashSet<String>(); for (GameTracker.ShopCard c : s.shop) on.add(base(c.cardId)); Collections.sort(r.eco, new Comparator<Card>() { public int compare(Card a, Card b) { return Double.compare(b.eco + (on.contains(b.id) ? 9 : 0) + (b.tier <= s.tier ? 1 : 0), a.eco + (on.contains(a.id) ? 9 : 0) + (a.tier <= s.tier ? 1 : 0)); } }); while (r.eco.size() > 4) r.eco.remove(r.eco.size() - 1); }
        int pairs = 0; for (Integer v : s.mine.values()) if (v == 2) pairs++;
        if (s.turn <= 5) r.notes.add("Dépense tout ton or : il ne se garde pas d'un tour à l'autre. Un serviteur acheté 3 or se revend 1.");
        if (s.turn <= 6) r.notes.add("Les cartes qui donnent quelque chose à la vente se jouent puis se revendent : elles paient ta montée.");
        if (pairs > 0) r.notes.add("Tu as " + pairs + " paire" + (pairs > 1 ? "s" : "") + " : garde-" + (pairs > 1 ? "les" : "la") + " tant que la place le permet, un triple découvre une carte du niveau au-dessus.");
        if (s.tier < 6 && s.golden.size() + pairs > 0) r.notes.add("Si tu peux monter et finir un triple au même tour, monte d'abord puis pose le doré : la découverte sera un niveau plus haut.");
        if (s.turn >= 7) r.notes.add("Actualise tant qu'il te reste de quoi acheter (3 or). Avec le dernier or, actualise et gèle si une bonne carte sort.");
        Map<String, Integer> hand = new LinkedHashMap<String, Integer>(s.mine); for (GameTracker.Minion m : s.board) if (!m.golden) add(hand, base(m.cardId), -1); String in = null; GameTracker.Minion out = null; for (String id : hand.keySet()) if (hand.get(id) > 0 && cards.containsKey(id) && (in == null || worth(id, false) > worth(in, false))) in = id; for (GameTracker.Minion m : s.board) if (out == null || keep(m) < keep(out)) out = m;
        for (GameTracker.Minion m : s.board) { Card c = cards.get(base(m.cardId)); if (c == null || c.grow == null || !c.grow[0].equals("summon") || c.fam.isEmpty()) continue; for (String id : hand.keySet()) { Card k = cards.get(id); if (hand.get(id) > 0 && k != null && k.fam.contains(c.fam.get(0))) { r.notes.add(0, "Pose " + name(id) + " : ça fait grossir " + name(c.id) + ". Revends-la ensuite si tu n'en as pas besoin."); break; } } break; }
        if (in != null && out != null && s.board.size() >= 7 && worth(in, false) + body(cards.get(in).atk + cards.get(in).hp) > keep(out) + 0.6) r.notes.add(0, "Plateau plein : vends " + name(base(out.cardId)) + " et pose " + name(in) + " de ta main.");
        for (GameTracker.Minion m : s.board) if (guard(base(m.cardId), false) > 1) { String id = base(m.cardId), why = name(id) + " annule les dégâts que " + name(hurter) + " inflige à ton héros"; r.guard.put(id, why); r.notes.add(0, "Garde " + why.replace(" annule", " : il annule") + "."); break; }
        if (wound >= 1 && shields == 0 && s.hp <= 20) r.notes.add(0, name(hurter) + " te coûte des PV et rien ne les annule : attention à " + s.hp + " PV.");
        ideas(r); r.scale = scale(r.best, r); if (!d.light && s.turn >= 3) combos(r);
    }
    private static List<String> wishLast = new ArrayList<String>(); private static String comboKey = ""; private static List<Graph.Combo> comboLast = new ArrayList<Graph.Combo>();
    private void combos(Result r) {
        Set<String> ids = new LinkedHashSet<String>(); for (GameTracker.Minion m : s.board) ids.add(base(m.cardId)); ids.addAll(s.golden); for (String i : s.mine.keySet()) ids.add(base(i)); String key = s.seed + s.turn + s.tier + new TreeSet<String>(ids) + d.tribes; if (!key.equals(comboKey)) { Set<String> gone = new HashSet<String>(); for (Card c : cards.values()) if (left(c) == 0) gone.add(c.id); if (net == null) net(); comboLast = Graph.combos(new ArrayList<String>(ids), d.complete ? new HashSet<String>(d.tribes) : new HashSet<String>(), s.tier, s.turn, expectedNext(), net.c, gone); comboKey = key; wishLast = net.wish(s.turn, d.complete ? new HashSet<String>(d.tribes) : new HashSet<String>(), 0.03 * expectedNext()); } r.combos = comboLast; r.wish = wishLast;
    }
    // ---- cap de milieu de partie : ou j'en suis, vers quoi aller, quoi chercher, quoi lacher
    static class Goal { String name; boolean known; double score; int have, all; List<Hunt> find = new ArrayList<Hunt>(); List<String> held = new ArrayList<String>(); int tier; }
    static class Scale { double mine, need, now, wish; String status = "", todo = ""; int level; boolean end; List<Goal> goals = new ArrayList<Goal>(); List<Hunt> cards = new ArrayList<Hunt>(); List<String> keep = new ArrayList<String>(), drop = new ArrayList<String>(), big = new ArrayList<String>(); }
    private Hunt hunt(Card c, int tier, int rolls) { Hunt h = new Hunt(); h.id = c.id; h.left = left(c); int all = 0; for (Card k : pool) if (!k.spell && k.tier <= tier) all += left(k); if (c.tier > tier || all == 0) h.why = "à partir de ★" + c.tier; else { double q = 1 - Math.pow(1 - left(c) / (double) all, SLOTS[tier]); h.chance = 100 * q; h.all = 100 * (1 - Math.pow(1 - q, rolls)); } return h; }
    private static String heldKey = "", heldGoal = "", heldCard = ""; private static int heldTurn; // dernier cap affiche : on n'en change que pour nettement mieux
    private Scale scale(Line best, Result all) {
        String key = s.seed; boolean same = key.length() > 0 && key.equals(heldKey) && s.turn - heldTurn >= 0 && s.turn - heldTurn <= 1; String goal0 = same ? heldGoal : "", card0 = same ? heldCard : "";
        if (s.turn < 4) return null; Scale r = new Scale(); r.mine = power; r.need = need; r.wish = Math.max(0, expectedNext() - power); int rolls = Math.max(2, s.maxGold - 3); final Map<String, Double> g = new HashMap<String, Double>();
        for (GameTracker.Minion m : s.board) { String id = base(m.cardId); double x = growth(id) * (m.golden && !grown.containsKey(id) ? 2 : 1); r.now += x; if ((x >= 0.05 * need || guard(id, false) > 1) && !r.keep.contains(id)) r.keep.add(id); }
        r.now = Math.max(r.now, observed); double q = power / Math.max(1, need); r.level = q >= 1.15 ? 1 : q >= 0.8 ? 2 : q >= 0.55 ? 3 : 4; boolean slow = r.now < 0.35 * r.wish;
        r.status = String.format(Locale.FRANCE, "%.0f de stats, contre environ %.0f dans cette partie : %s.", raw, need, r.level == 1 ? "tu es en avance" : r.level == 2 ? "tu es dans le rythme" : r.level == 3 ? "tu prends du retard" : "tu es loin derrière");
        // objectifs : les compos connues d'abord, notees aussi sur ce qui est trouvable maintenant
        for (Advisor.Way w : p.ways) { Goal x = new Goal(); x.name = w.comp.name; x.known = true; x.all = w.comp.core.size(); List<String> ids = new ArrayList<String>(w.comp.core); ids.addAll(w.comp.addon); double reach = 0; for (String id : ids) { boolean core = w.comp.core.contains(id); if (s.mine.containsKey(id) || s.golden.contains(id)) { x.held.add(id); if (core) x.have++; continue; } Card c = cards.get(id); if (c == null || !available(c) || left(c) == 0) continue; Hunt h = hunt(c, s.tier, rolls); reach += h.all / 100 * (core ? 1 : 0.4); if (core && c.tier > s.tier) x.tier = Math.max(x.tier, Math.min(c.tier, s.tier + 1)); if (x.find.size() < 5) x.find.add(h); } x.score = w.score + 0.5 * Math.min(2, reach) + (x.name.equals(goal0) ? 0.6 : 0); r.goals.add(x); }
        Collections.sort(r.goals, new Comparator<Goal>() { public int compare(Goal a, Goal b) { return Double.compare(b.score, a.score); } });
        final List<Card> l = new ArrayList<Card>(); for (Card c : pool) if (!c.spell && left(c) > 0 && c.tier <= s.tier + 1) { double x = Graph.nodes.containsKey(c.id) ? (growth(c.id) + linked(c.id, true)) / 2 : growth(c.id); if (x >= 0.05 * need && !(s.mine.containsKey(c.id))) { g.put(c.id, (x * (c.tier > s.tier ? 0.6 : 1) + 0.07 * need * Advisor.tipScore(c.id, s, p.ways)) * (c.id.equals(card0) ? 1.3 : 1)); l.add(c); } }
        Collections.sort(l, new Comparator<Card>() { public int compare(Card a, Card b) { return Double.compare(g.get(b.id), g.get(a.id)); } }); for (Card c : l) if (r.cards.size() < 4) { Hunt h = hunt(c, s.tier, rolls); h.gain = Graph.nodes.containsKey(c.id) ? (growth(c.id) + linked(c.id, true)) / 2 : growth(c.id); if (net != null) h.link = net.why(c.id); r.cards.add(h); }
        List<GameTracker.Minion> b = new ArrayList<GameTracker.Minion>(s.board); Collections.sort(b, new Comparator<GameTracker.Minion>() { public int compare(GameTracker.Minion x, GameTracker.Minion y) { return Double.compare(keep(x), keep(y)); } }); Goal top = r.goals.isEmpty() ? null : r.goals.get(0); for (GameTracker.Minion m : b) { String id = base(m.cardId); if (r.drop.size() < 2 && m.atk + m.health < avg && !r.drop.contains(id) && !r.keep.contains(id) && (top == null || !top.held.contains(id)) && get(s.mine, id) < 2 && s.board.size() >= 5) r.drop.add(id); }
        heldKey = key; heldTurn = s.turn; heldGoal = r.goals.isEmpty() ? "" : r.goals.get(0).name; heldCard = r.cards.isEmpty() ? "" : r.cards.get(0).id;
        int up = 0; for (Hunt h : r.cards) if (h.chance == 0) up++;
        boolean ups = false; if (best != null) for (Step q0 : best.steps) if (q0.kind.equals("up")) ups = true; r.todo = tempo && ups ? "Tu es en danger, mais rien en vente ne te sauve : monter est un pari, garde de l'or pour acheter ensuite." : tempo ? (r.now >= 0.45 * r.wish && r.now > 0.15 * power ? "Une défaite peut t'éliminer, mais ton moteur tourne : garde ses pièces, soigne le placement et prends du renfort immédiat." : "Une ou deux défaites suffisent à t'éliminer. Survis d'abord : gros corps et effets immédiats" + (s.tier < 6 ? ", ne monte pas ce tour." : ".")) : slow ? (ups ? "Il te manque un moteur : monte en ★" + (s.tier + 1) + " maintenant, puis cherche une carte de la liste." : up >= 3 && s.gold >= s.upCost && s.upCost >= 0 ? "Il te manque un moteur : cherche-en un en ★" + s.tier + " ce tour, puis vise ★" + (s.tier + 1) + ", où sont les meilleurs." : up >= 3 ? "Il te manque un moteur, et les bons sont en ★" + (s.tier + 1) + " : monte dès que tu peux, puis cherche." : "Il te manque un moteur : actualise en ★" + s.tier + " pour trouver une carte de la liste plutôt qu'un simple gros corps.") : r.level >= 3 ? "Ton moteur tourne mais tu es en retard : garde-le et ajoute des cartes de la même famille." : r.level <= 2 && r.wish > 0 && r.now >= r.wish ? "Ton moteur tourne à plein : protège-le, et améliore le placement avant tout." : "Ton moteur suit : complète la compo et cherche tes triples."; if (s.turn >= 8) for (GameTracker.Minion m : s.board) { double one = m.atk + m.health; String id = base(m.cardId); if (one > 0.18 * raw && one > 1.3 * raw / s.board.size() && !r.big.contains(id)) { boolean sold = false; if (best != null) for (Step q0 : best.steps) if (q0.kind.equals("sell") && q0.id.equals(id)) sold = true; if (!sold) r.big.add(id); r.drop.remove(id); } } late(r, all); return r;
    }
    /** Fin de partie : plus le temps de construire un moteur. On juge le plateau sur ses vraies chances et on vise le prochain combat. */
    private void late(Scale r, Result all) {
        if (s.turn < 10 || edge < 0) return; SimView.Odds last = d.fights.get(s.turn - 1); String pct = String.format(Locale.FRANCE, "%.0f %%", 100 * edge); boolean dead = s.hp > 0 && s.hp <= hit(s.turn);
        r.end = true; r.level = edge >= 0.8 ? 1 : edge >= 0.45 ? 2 : edge >= 0.2 ? 3 : 4;
        r.status = "Tes combats récents : environ " + pct + " de chances de gagner en moyenne" + (raw < 0.6 * need && edge >= 0.45 ? ", malgré moins de stats que les autres : ce sont tes effets de combat qui gagnent." : raw >= 0.6 * need && edge < 0.3 ? ", malgré de bonnes stats : il te manque des effets de combat." : ".");
        r.cards.clear(); for (Hunt h : all.hunts) if (r.cards.size() < 4) { Card c = cards.get(h.id); if (c == null || s.mine.containsKey(h.id) && h.why.length() == 0) continue; Hunt x = new Hunt(); x.id = h.id; x.left = h.left; x.chance = h.chance; x.all = h.all; x.gain = 0; x.link = trick(h.id) ? "effet de combat" : h.why; r.cards.add(x); }
        if (tricks) for (GameTracker.Minion m : s.board) { String id = base(m.cardId); if (trick(id) && !r.keep.contains(id)) r.keep.add(id); r.drop.remove(id); }
        String head = dead ? "Une défaite peut t'éliminer. " : ""; double gain = last == null ? 0 : last.gain;
        r.todo = head + (edge >= 0.8 ? "Ton plateau gagne : n'y touche presque pas. Remplace seulement ta pièce la plus faible, puis soigne l'ordre." : edge >= 0.45 ? "Combats serrés : garde tes pièces clés, dépense tout ton or pour ta place la plus faible, et soigne l'ordre." : raw < 0.6 * need ? "Tu n'auras plus le temps de rattraper leurs stats : cherche Bouclier divin, Venin, dégâts de zone ou invocations." : "Ton plateau perd ses combats : change une ou deux pièces faibles pour des effets de combat.") + (gain >= 8 ? String.format(Locale.FRANCE, " Au dernier combat, un autre ordre te donnait %.0f %% au lieu de %.0f %%.", last.betterWon, last.won) : "");
    }
    /** Pistes au-dela des compos connues : familles, mecaniques et croisements des deux, d'apres le texte des cartes. */
    private void ideas(Result r) {
        List<String> fam = new ArrayList<String>(), mec = new ArrayList<String>(); Set<String> names = new LinkedHashSet<String>(); for (Card c : pool) { names.addAll(c.has); for (String f : c.fam) if (!f.equals("Tous types") && !fam.contains(f) && (!d.complete || d.tribes.contains(f))) fam.add(f); } mec.addAll(names); List<String[]> all = new ArrayList<String[]>(); for (String m : mec) all.add(new String[]{m}); for (String f : fam) for (String m : mec) all.add(new String[]{f, m});
        for (String[] t : all) {
            final List<Card> l = new ArrayList<Card>(), extra = new ArrayList<Card>(); int pay = 0; for (Card c : pool) { if (c.spell) continue; int hit = 0; boolean w = false; for (String x : t) { if (c.has.contains(x) || c.fam.contains(x)) hit++; else if (c.want.contains(x)) hit++; if (c.want.contains(x) && !c.fam.contains(x)) w = true; if (c.want.contains(x) && c.has.contains(x)) w = true; } if (hit == t.length) { l.add(c); if (w) pay++; } else if (w && hit > 0 && t.length > 1 && c.want.contains(t[1]) && c.fam.isEmpty()) { extra.add(c); pay++; } }
            if (l.size() < 4 || pay < 2) continue; for (List<Card> z : Arrays.asList(l, extra)) Collections.sort(z, new Comparator<Card>() { public int compare(Card a, Card b) { return Double.compare(worth(b.id, true), worth(a.id, true)); } });
            for (int k = 0; k < Math.min(2, extra.size()); k++) l.add(Math.min(3 + k, l.size()), extra.get(k)); // moteurs neutres utiles a cette piste
            Idea i = new Idea(); i.name = t.length == 1 ? t[0] : plural(t[0]) + " + " + t[1].toLowerCase(Locale.FRANCE); for (Card c : l) if (s.mine.containsKey(c.id) || s.golden.contains(c.id)) i.have++;
            double top = 0; for (int k = 0; k < 6; k++) top += k < l.size() ? worth(l.get(k).id, true) - BASE[l.get(k).tier] * 0.6 : 0; i.score = top / 6 + 0.55 * Math.min(5, i.have) + 0.06 * Math.min(8, pay) + (t.length > 1 ? 0.15 : 0); for (Card c : l.subList(0, Math.min(5, l.size()))) i.cards.add(c.id); r.ideas.add(i);
        }
        Collections.sort(r.ideas, new Comparator<Idea>() { public int compare(Idea a, Idea b) { return Double.compare(b.score, a.score); } });
        List<Idea> keep = new ArrayList<Idea>(); for (Idea i : r.ideas) { boolean same = false; for (Idea k : keep) { int n = 0; for (String c : i.cards) if (k.cards.contains(c)) n++; if (n >= 3) same = true; } if (!same) keep.add(i); if (keep.size() == 6) break; } r.ideas = keep;
    }
    private static String plural(String f) { return f.equals("Mort-vivant") ? "Morts-vivants" : f + "s"; }
}
