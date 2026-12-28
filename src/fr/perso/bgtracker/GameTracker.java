package fr.perso.bgtracker;

import java.util.*;
import java.util.regex.*;

/** Lit Power.log ligne par ligne. Java pur : aucune dependance Android, donc testable sur PC. */
public class GameTracker {
    public static class Entity {
        public final int id; public String cardId = "", name = "";
        final Map<String, String> tags = new HashMap<String, String>();
        Entity(int id) { this.id = id; }
        public int num(String t) {
            String v = tags.get(t);
            if (v == null) return 0;
            try { return Integer.parseInt(v); } catch (NumberFormatException e) { return 0; }
        }
        String str(String t) { String v = tags.get(t); return v == null ? "" : v; }
        int hp() { return num("HEALTH") + num("ARMOR") - num("DAMAGE"); }
    }
    public static class Minion {
        public int entityId, atk, health, tier; public String cardId, name; public boolean golden;
        public String keywords = "";
    }
    public static class Board {
        public int turn; public List<Minion> minions = new ArrayList<Minion>();
    }
    public static class Combat {
        public int turn, opponentId, result, damage; public String opponent; // result : 1 gagne, 0 egalite, -1 perdu
    }
    public static class Player {
        public Map<Integer, Integer> ups = new TreeMap<Integer, Integer>(); public int playerId, place, tier, hp; public String cardId = "", name = "";
        public boolean me, next, dead; public Board board;
    }
    /** Heros jouables parmi les choix ; tous si le jeu n'en marque aucun comme ouvert. */
    static List<HeroChoice> open(State s) { List<HeroChoice> r = new ArrayList<HeroChoice>(); for (HeroChoice h : s.choices) if (!h.locked) r.add(h); return r.isEmpty() ? s.choices : r; }
    public static class HeroChoice { public boolean locked; /* reserve au passe payant */ public String cardId = "", name = ""; public int position; }
    public static class ShopCard { public int cost = -1, atk, hp, boost; /* boost : stats ecrites sur un sort */ public boolean spell; public String cardId = "", name = ""; public int position; }
    /** Carte en main qui donne de l'or. */
    public static class Coin { public String id = "", name = ""; public int gold; }
    public static class State implements Cloneable {
        public List<Coin> coins = new ArrayList<Coin>(); public Map<String, Integer> tags = new HashMap<String, Integer>(); public Map<String, int[]> enchants = new HashMap<String, int[]>(); public int untilChrono; // compteurs
        /** Copie de surface : seuls les nombres peuvent changer sans toucher l'original. */
        State copy() { try { return (State) clone(); } catch (CloneNotSupportedException e) { throw new RuntimeException(e); } }
        public double grew = -1; /* stats gagnees par tour par mon plateau, mesurees sur mes derniers combats ; -1 = inconnu */ public List<Minion> before = new ArrayList<Minion>(); // mon plateau a la fin du tour precedent
        public List<ShopCard> shop = new ArrayList<ShopCard>(); public List<ShopCard> options = new ArrayList<ShopCard>(); public String source = "", power = "", powerName = ""; public String passive = ""; public int powerN1, powerN2; /* pouvoir passif et nombres ecrits sur le pouvoir actif */ public int maxGold, upCost = -1, rollCost = 1, powerCost = -1, handMinions; public int gold; public List<Minion> board = new ArrayList<Minion>(); public boolean discover; public int tier, hp, tierTurn = -1; public Map<String, Integer> mine = new HashMap<String, Integer>(); public Set<String> golden = new HashSet<String>();
        public boolean inGame, battlegrounds, duos, over, inCombat, choosing;
        public int turn, place; public String seed = "", myHero = "", myHeroCard = "";
        public List<Player> players = new ArrayList<Player>();
        public List<Combat> combats = new ArrayList<Combat>();
        public List<HeroChoice> choices = new ArrayList<HeroChoice>();
    }

    private static final String PT = "PowerTaskList.DebugPrintPower() - ";
    private static final String GS = "GameState.";
    private static final Pattern REF = Pattern.compile("\\[entityName=(.*?) id=(\\d+) zone=(\\w+) zonePos=(\\d+) cardId=(\\S*) player=(\\d+)\\]");
    private static final Pattern CHANGE = Pattern.compile("^TAG_CHANGE Entity=(.+) tag=(\\S+) value=(\\S*)");
    private static final Pattern TAG = Pattern.compile("^tag=(\\S+) value=(\\S*)");
    private static final Pattern PLAYER = Pattern.compile("^Player EntityID=(\\d+) PlayerID=(\\d+) GameAccountId=\\[hi=(\\d+) lo=(\\d+)\\]");
    private static final Pattern ID_CARD = Pattern.compile(" ID=(\\d+) CardID=(\\S*)");
    private static final Pattern CARD = Pattern.compile("\\] CardID=(\\S*)");
    private static final Pattern PNAME = Pattern.compile("PlayerID=(\\d+), PlayerName=(.*)$");

    private final Map<Integer, Entity> ents = new HashMap<Integer, Entity>();
    private final Map<String, String> names = new HashMap<String, String>();
    private final Map<Integer, String> playerNames = new HashMap<Integer, String>();
    private Map<Integer, Board> boards = new HashMap<Integer, Board>();
    private List<Combat> combats = new ArrayList<Combat>();
    private Map<Integer, Board> oldBoards; private List<Combat> oldCombats; private String oldSeed = "";
    private String source = ""; private final List<Integer> choiceIds = new ArrayList<Integer>(), findIds = new ArrayList<Integer>();
    private Entity current;
    private int lastTier = 1; private String upSeed = ""; private final Map<Integer, Map<Integer, Integer>> ups = new HashMap<Integer, Map<Integer, Integer>>();
    private int gameId, meEnt, bobEnt, meId, bobId;
    private boolean discover, waiting; // waiting : choix annonce par le jeu mais pas encore a l'ecran (combat en cours)
    private boolean started, over, bg, duos, choosing, readingChoices, inCombat, setupDone;
    private int tierTurn = -1; private String tierSeed = "";
    private int combatOpp, myStart, oppStart, myMin, oppMin, oppHero;
    public boolean truncated;
    private long version;

    public synchronized long version() { return version; }
    public synchronized String nameOf(String cardId) { return names.get(cardId); }

    private void reset() {
        if (gameId != 0) { oldSeed = seed(); oldBoards = boards; oldCombats = combats; }
        boards = new HashMap<Integer, Board>(); combats = new ArrayList<Combat>();
        ents.clear(); playerNames.clear(); choiceIds.clear(); findIds.clear(); current = null;
        gameId = meEnt = bobEnt = meId = bobId = 0;
        started = true; truncated = discover = waiting = false; over = bg = duos = choosing = readingChoices = inCombat = setupDone = false;
        combatOpp = oppHero = 0;
    }
    private String seed() { Entity g = ents.get(gameId); return g == null ? "" : g.str("GAME_SEED"); }
    private Entity ent(int id) {
        Entity e = ents.get(id);
        if (e == null) { e = new Entity(id); ents.put(id, e); }
        return e;
    }
    /** "[entityName=... id=..]", numero, GameEntity ou nom de joueur. */
    private Entity resolve(String ref) {
        ref = ref.trim();
        Matcher m = REF.matcher(ref);
        if (m.find()) return fromRef(m);
        if (ref.equals("GameEntity")) return ent(gameId);
        if (ref.matches("\\d+")) return ent(Integer.parseInt(ref));
        if (mine(ref)) return ent(meEnt);
        // Tout autre nom designe l'adversaire "factice" (Bob, puis l'adversaire du combat).
        return ent(bobEnt);
    }
    /** Mon nom : apres une reconnexion, le jeu peut l'annoncer « inconnu » puis ecrire le vrai pseudo. Seul mon pseudo porte un numero (Nom#1234). */
    private boolean mine(String ref) {
        String n = playerNames.get(meId); if (n == null) n = ""; if (ref.equals(n)) return true; int i = ref.lastIndexOf('#'), j = n.lastIndexOf('#');
        if (i > 0 && ref.substring(i + 1).matches("\\d+")) { if (duos && j > 0) return false; playerNames.put(meId, ref); return true; }
        return j > 0 && ref.equals(n.substring(0, j));
    }
    private Entity fromRef(Matcher m) {
        Entity e = ent(Integer.parseInt(m.group(2)));
        String n = m.group(1), c = m.group(5);
        if (c.length() > 0) e.cardId = c;
        if (n.length() > 0 && !n.startsWith("UNKNOWN ENTITY")) {
            e.name = n;
            if (c.length() > 0) names.put(c, n);
        }
        return e;
    }

    public synchronized void line(String raw) {
        int p = raw.indexOf(PT);
        if (p >= 0) { if (started) power(raw.substring(p + PT.length()).trim()); return; }
        p = raw.indexOf(GS);
        if (p >= 0) { gameState(raw.substring(p + GS.length())); return; }
        if (raw.contains("ChoiceCardMgr.WaitThenShowChoices()")) { boolean w = raw.contains(" WAIT "); if (w || raw.contains(" BEGIN")) { waiting = w; version++; } return; }
        if (raw.contains("Truncating log")) { truncated = true; version++; }
    }

    private void gameState(String s) {
        if (s.startsWith("DebugPrintPower() - CREATE_GAME")) { reset(); version++; return; }
        if (!started) return;
        if (s.startsWith("DebugPrintGame() - ")) {
            String b = s.substring(19).trim();
            if (b.startsWith("GameType=")) { bg = b.contains("BATTLEGROUNDS"); duos = b.contains("DUO"); version++; }
            Matcher m = PNAME.matcher(b);
            if (m.find()) playerNames.put(Integer.parseInt(m.group(1)), m.group(2).trim());
        } else if (s.startsWith("DebugPrintEntityChoices() - ")) {
            String b = s.substring(28).trim();
            if (b.startsWith("id=")) {
                readingChoices = b.contains("ChoiceType=MULLIGAN");
                if (readingChoices) { choiceIds.clear(); choosing = true; } else { discover = true; waiting = false; source = ""; findIds.clear(); }
                version++;
            } else if (b.startsWith("Source=") && !readingChoices) {
                Matcher m = REF.matcher(b); if (m.find()) { fromRef(m); source = m.group(1); }
            } else if (b.startsWith("Entities[")) {
                Matcher m = REF.matcher(b);
                if (m.find()) { (readingChoices ? choiceIds : findIds).add(fromRef(m).id); version++; }
            }
        } else if (s.startsWith("DebugPrintEntitiesChosen() - ")) { choosing = discover = waiting = false; version++; }
    }

    private void power(String s) {
        Matcher m;
        if (s.startsWith("tag=")) {
            m = TAG.matcher(s);
            if (current != null && m.find()) set(current, m.group(1), m.group(2));
            return;
        }
        if (s.startsWith("TAG_CHANGE")) {
            current = null;
            m = CHANGE.matcher(s);
            if (m.find()) set(resolve(m.group(1)), m.group(2), m.group(3));
            return;
        }
        if (s.startsWith("FULL_ENTITY") || s.startsWith("SHOW_ENTITY") || s.startsWith("CHANGE_ENTITY")) {
            m = REF.matcher(s);
            if (m.find()) {
                current = fromRef(m);
                Matcher c = CARD.matcher(s);
                if (c.find() && c.group(1).length() > 0) current.cardId = c.group(1);
            } else {
                m = ID_CARD.matcher(s);
                if (m.find()) { current = ent(Integer.parseInt(m.group(1))); if (m.group(2).length() > 0) current.cardId = m.group(2); }
                else current = null;
            }
            return;
        }
        if (s.startsWith("GameEntity EntityID=")) {
            gameId = Integer.parseInt(s.substring(20).trim()); current = ent(gameId); return;
        }
        m = PLAYER.matcher(s);
        if (m.find()) {
            int e = Integer.parseInt(m.group(1)), id = Integer.parseInt(m.group(2));
            if (m.group(3).equals("0")) { bobEnt = e; bobId = id; } else { meEnt = e; meId = id; }
            current = ent(e); return;
        }
        if (s.startsWith("HIDE_ENTITY")) {
            current = null;
            m = Pattern.compile("^HIDE_ENTITY - Entity=(.+) tag=(\\S+) value=(\\S*)").matcher(s);
            if (m.find()) set(resolve(m.group(1)), m.group(2), m.group(3));
            return;
        }
        if (s.startsWith("BLOCK_START")) {
            current = null;
            if (s.contains("BlockType=ATTACK") && inCombat && !setupDone) snapshot();
        }
    }

    private void set(Entity e, String tag, String value) {
        e.tags.put(tag, value);
        if (e.id == gameId && gameId != 0) {
            if (tag.equals("GAME_SEED") && value.equals(oldSeed) && oldBoards != null) {
                boards = oldBoards; combats = oldCombats; // reconnexion a la meme partie
            } else if (tag.equals("BACON_IN_COMBAT_PHASE")) {
                if (value.equals("1")) { inCombat = true; setupDone = false; combatOpp = 0; oppHero = 0; }
                else if (inCombat) endCombat();
            } else if (tag.equals("3533") && value.equals("0") && inCombat && !setupDone) snapshot();
            else if (tag.equals("STATE") && value.equals("COMPLETE")) { if (inCombat && setupDone) endCombat(); over = true; }
            version++;
            return;
        }
        if (e.id == meEnt && tag.equals("PLAYSTATE") && (value.equals("WON") || value.equals("LOST") || value.equals("CONCEDED") || value.equals("TIED"))) { /* la partie finit pendant le combat : la phase de combat ne se referme jamais */ if (inCombat && setupDone && !value.equals("CONCEDED")) { last = value.equals("WON") ? 1 : value.equals("LOST") ? -1 : 0; endCombat(); last = 9; } over = true; }
        if (inCombat && setupDone && e.str("ZONE").equals("PLAY") && (tag.equals("DAMAGE") || tag.equals("ARMOR") || tag.equals("HEALTH"))) {
            if (e.id == oppHero) oppMin = Math.min(oppMin, e.hp());
            else if (e.id == ent(meEnt).num("HERO_ENTITY")) myMin = Math.min(myMin, e.hp());
        }
        if (tag.equals("PLAYER_TECH_LEVEL") && current == null && e.num(tag) > 1 && turn() > 0 && e.num("PLAYER_ID") > 0 && e.num("BACON_COMBAT_PHASE_HERO") == 0) {
            if (!seed().equals(upSeed)) { upSeed = seed(); ups.clear(); }
            Map<Integer, Integer> u = ups.get(e.num("PLAYER_ID")); if (u == null) ups.put(e.num("PLAYER_ID"), u = new TreeMap<Integer, Integer>());
            if (!u.containsKey(e.num(tag))) u.put(e.num(tag), turn());
        }
        if (tag.equals("PLAYER_TECH_LEVEL") && e.id == ent(meEnt).num("HERO_ENTITY") && !inCombat && turn() > 0) {
            int v = e.num(tag);
            // current != null : etat recopie a la (re)connexion, pas une vraie montee
            if (v > 1 && v != lastTier) { tierTurn = current == null ? turn() : -1; tierSeed = seed(); } lastTier = v;
        }
        if (WATCHED.contains(tag)) version++;
    }
    private static final Set<String> WATCHED = new HashSet<String>(Arrays.asList("BACON_LOCKED_MULLIGAN_HERO", "3877", "PLAYER_LEADERBOARD_PLACE", "PLAYER_TECH_LEVEL",
            "NEXT_OPPONENT_PLAYER_ID", "DAMAGE", "ARMOR", "PLAYSTATE", "HERO_ENTITY", "PLAYER_ID"));

    /** Plateau adverse au tout debut du combat, avant la premiere attaque. */
    private void snapshot() {
        Entity bob = ent(bobEnt);
        Entity hero = ents.get(bob.num("HERO_ENTITY"));
        combatOpp = bob.num("BACON_CURRENT_COMBAT_PLAYER_ID");
        if (combatOpp == 0 && hero != null) combatOpp = hero.num("PLAYER_ID");
        if (combatOpp == 0) return;
        setupDone = true;
        oppHero = hero == null ? 0 : hero.id;
        oppStart = oppMin = hero == null ? 0 : hero.hp();
        Entity mine = ents.get(ent(meEnt).num("HERO_ENTITY"));
        myStart = myMin = mine == null ? 0 : mine.hp();
        List<Entity> list = new ArrayList<Entity>();
        for (Entity e : ents.values())
            if (e.str("CARDTYPE").equals("MINION") && e.str("ZONE").equals("PLAY") && e.num("CONTROLLER") == bobId) list.add(e);
        Collections.sort(list, new Comparator<Entity>() {
            public int compare(Entity a, Entity b) { return a.num("ZONE_POSITION") - b.num("ZONE_POSITION"); }
        });
        Board b = new Board(); b.turn = turn();
        for (Entity e : list) {
            Minion x = new Minion();
            x.entityId = e.id; x.cardId = e.cardId; x.name = e.name; x.atk = e.num("ATK");
            x.health = e.num("HEALTH") - e.num("DAMAGE"); x.tier = e.num("TECH_LEVEL"); x.golden = e.num("PREMIUM") == 1;
            StringBuilder k = new StringBuilder();
            if (e.num("TAUNT") == 1) k.append("Prov ");
            if (e.num("DIVINE_SHIELD") == 1) k.append("Bouc ");
            if (e.num("REBORN") == 1) k.append("Réinc ");
            if (e.num("VENOMOUS") == 1 || e.num("POISONOUS") == 1) k.append("Venin ");
            if (e.num("WINDFURY") >= 1) k.append("FdV ");
            x.keywords = k.toString().trim();
            b.minions.add(x);
        }
        boards.put(combatOpp, b);
        version++;
    }
    private int last = 9; // issue annoncee par le jeu pour le dernier combat
    private void endCombat() {
        if (setupDone) {
            Combat c = new Combat(); c.turn = turn();
            Board b = boards.get(combatOpp); if (b != null) c.turn = b.turn;
            c.opponentId = combatOpp;
            Entity h = heroes().get(combatOpp); c.opponent = h == null ? "?" : h.name;
            int my = myStart - myMin, op = oppStart - oppMin;
            c.result = my > 0 ? -1 : op > 0 ? 1 : 0; c.damage = Math.max(my, op); if (last != 9 && c.result != last) { c.result = last; c.damage = 0; }
            boolean dup = false;
            for (Combat x : combats) if (x.turn == c.turn) dup = true;
            if (!dup) combats.add(c);
        }
        inCombat = setupDone = false; version++;
    }
    private int turn() { return turn(0); }
    private int turn(int delta) { Entity g = ents.get(gameId); return g == null ? 0 : (g.num("TURN") + delta + 1) / 2; }

    /** Heros "officiel" de chaque joueur : celui qui porte le classement, pas les copies de combat. */
    private Map<Integer, Entity> heroes() {
        Map<Integer, Entity> r = new TreeMap<Integer, Entity>();
        for (Entity e : ents.values()) {
            int id = e.num("PLAYER_ID");
            if (id < 1 || id > 8 || !e.str("CARDTYPE").equals("HERO") || e.num("PLAYER_LEADERBOARD_PLACE") == 0 || e.num("BACON_COMBAT_PHASE_HERO") == 1) continue;
            Entity o = r.get(id);
            if (o == null || e.id > o.id) r.put(id, e);
        }
        Entity mine = ents.get(ent(meEnt).num("HERO_ENTITY"));
        if (mine != null && r.containsKey(meId) && mine.num("PLAYER_LEADERBOARD_PLACE") > 0) r.put(meId, mine);
        return r;
    }

    private String mineSeed = ""; private final Map<Integer, List<Minion>> mineAt = new HashMap<Integer, List<Minion>>();
    private String countSeed = ""; private Map<String, int[]> kept = new HashMap<String, int[]>();
    /** Compteurs du joueur, effets permanents et or en main. Les effets sont figes pendant le combat, ou le jeu en fait des copies. */
    private void counts(State s) {
        Entity me = ents.get(meEnt), g = ents.get(gameId); if (!bg || me == null) return; for (String[] t : Counters.TAGS) { String v = me.tags.get(t[0]); int n = v != null ? me.num(t[0]) : me.num(t[1]); if (n != 0) s.tags.put(t[0], n); }
        if (g != null) { int n = g.num("BACON_TURNS_UNTIL_ALT_TAVERN"); if (n > 0) s.untilChrono = (n + 1) / 2; } if (!countSeed.equals(s.seed)) { countSeed = s.seed; kept = new HashMap<String, int[]>(); }
        Map<String, int[]> now = new HashMap<String, int[]>(); for (Entity e : ents.values()) { if (e.cardId.length() == 0 || e.num("CONTROLLER") != meId) continue; String z = e.str("ZONE");
            if (z.equals("HAND")) { int n = Counters.coin(e.cardId, e.num("TAG_SCRIPT_DATA_NUM_1")); if (n > 0) { Coin c = new Coin(); c.id = e.cardId; c.name = e.name.length() > 0 ? e.name : String.valueOf(names.get(e.cardId)); c.gold = n; s.coins.add(c); } }
            else if (!inCombat && z.equals("PLAY") && e.str("CARDTYPE").equals("ENCHANTMENT") && Counters.enchant(e.cardId)) { int[] n = now.get(e.cardId); if (n == null) now.put(e.cardId, n = new int[3]); n[0] += e.num("TAG_SCRIPT_DATA_NUM_1"); n[1] += e.num("TAG_SCRIPT_DATA_NUM_2"); n[2]++; } }
        if (!inCombat) kept = now; s.enchants.putAll(kept); int[] free = kept.get("Bacon_Free_Refresh_Player_Ench"); if (free != null) for (Entity e : ents.values()) if (e.cardId.equals("Bacon_Free_Refresh_Player_Ench") && e.num("CONTROLLER") == meId && e.str("ZONE").equals("PLAY")) { int n = Math.max(e.num("BACON_FREE_REFRESH_COUNT"), e.num("4536")); if (n > 0) s.tags.put("BACON_FREE_REFRESH_COUNT", n); }
    }
    public synchronized State state() {
        State s = new State();
        s.inGame = started && gameId != 0; s.battlegrounds = bg; s.duos = duos; s.over = over; s.inCombat = inCombat;
        s.choosing = choosing && !over; s.turn = turn(); s.seed = seed();
        s.combats.addAll(combats); s.discover = discover && !waiting; s.source = source;
        if (s.discover) for (int id : findIds) { Entity e = ent(id); if (e.cardId.length() == 0) continue; ShopCard c = new ShopCard(); c.cardId = e.cardId; c.name = e.name; c.position = s.options.size() + 1; s.options.add(c); }
        if (bg && meId != 0 && !inCombat) {
            Entity m = ent(meEnt); s.gold = Math.max(0, m.num("RESOURCES") + m.num("TEMP_RESOURCES") - m.num("RESOURCES_USED")); s.maxGold = m.num("RESOURCES"); final Map<Minion, Integer> at = new HashMap<Minion, Integer>();
            int newest = 0; for (Entity e : ents.values()) {
                if (e.num("CONTROLLER") != meId) continue; String z = e.str("ZONE"), t = e.str("CARDTYPE"); if (z.equals("HAND") && t.equals("MINION")) s.handMinions++; if (!z.equals("PLAY")) continue;
                if (e.cardId.startsWith("TB_BaconShopTechUp")) { if (e.id > newest) { newest = e.id; s.upCost = e.num("COST"); } } else if (e.cardId.equals("TB_BaconShop_8p_Reroll_Button")) s.rollCost = e.num("COST");
                else if (t.equals("HERO_POWER") && e.num("HAS_ACTIVATE_POWER") == 1 && e.num("HIDE_COST") != 1) { s.power = e.cardId; s.powerName = e.name; s.powerCost = e.num("EXHAUSTED") == 1 ? -1 : e.num("COST"); s.powerN1 = e.num("TAG_SCRIPT_DATA_NUM_1"); s.powerN2 = e.num("TAG_SCRIPT_DATA_NUM_2"); if (s.passive.length() == 0) s.passive = e.cardId; }
                else if (t.equals("HERO_POWER") && e.cardId.length() > 0) s.passive = e.cardId;
            }
            for (Entity e : ents.values()) if (e.num("CONTROLLER") == meId && e.str("CARDTYPE").equals("MINION") && e.str("ZONE").equals("PLAY")) { Minion x = new Minion(); x.entityId = e.id; x.cardId = e.cardId; x.name = e.name; x.atk = e.num("ATK"); x.health = e.num("HEALTH") - e.num("DAMAGE"); x.golden = e.num("PREMIUM") == 1; at.put(x, e.num("ZONE_POSITION")); s.board.add(x); }
            Collections.sort(s.board, new Comparator<Minion>() { public int compare(Minion a, Minion b) { return at.get(a) - at.get(b); } });
        }
        if (bg && meId != 0) for (Entity e : ents.values()) {
            String z = e.str("ZONE"); if (e.num("CONTROLLER") != meId || !e.str("CARDTYPE").equals("MINION") || !z.equals("PLAY") && !z.equals("HAND") || e.cardId.length() == 0) continue;
            if (e.num("PREMIUM") == 1) { s.golden.add(e.cardId.endsWith("_G") ? e.cardId.substring(0, e.cardId.length() - 2) : e.cardId); continue; }
            Integer n = s.mine.get(e.cardId); s.mine.put(e.cardId, n == null ? 1 : n + 1);
        }
        if (bg && !over && !inCombat && s.turn > 0 && bobId != 0) {
            List<Entity> l = new ArrayList<Entity>();
            for (Entity e : ents.values()) if (e.str("ZONE").equals("PLAY") && e.num("CONTROLLER") == bobId && e.num("ZONE_POSITION") > 0
                    && (e.str("CARDTYPE").equals("MINION") || e.str("CARDTYPE").equals("BATTLEGROUND_SPELL"))) l.add(e);
            Collections.sort(l, new Comparator<Entity>() { public int compare(Entity a, Entity b) { return a.num("ZONE_POSITION") - b.num("ZONE_POSITION"); } });
            for (Entity e : l) { ShopCard c = new ShopCard(); c.cardId = e.cardId; c.name = e.name; c.position = e.num("ZONE_POSITION"); c.spell = !e.str("CARDTYPE").equals("MINION"); c.atk = e.num("ATK"); c.hp = e.num("HEALTH"); if (c.spell) c.boost = e.num("TAG_SCRIPT_DATA_NUM_1") + e.num("TAG_SCRIPT_DATA_NUM_2"); c.cost = e.num("BACON_OVERRIDE_BG_COST") > 0 ? e.num("BACON_OVERRIDE_BG_COST") : e.tags.containsKey("COST") ? e.num("COST") : -1; s.shop.add(c); }
        }
        if (s.choosing) for (int id : choiceIds) {
            Entity e = ent(id); HeroChoice h = new HeroChoice(); h.cardId = e.cardId; h.name = e.name; h.position = e.num("ZONE_POSITION"); h.locked = e.num("BACON_LOCKED_MULLIGAN_HERO") == 1 || e.num("3877") == 1; s.choices.add(h);
        }
        Collections.sort(s.choices, new Comparator<HeroChoice>() { public int compare(HeroChoice a, HeroChoice b) { return a.position - b.position; } });
        Entity me = ents.get(meEnt); int next = me == null ? 0 : me.num("NEXT_OPPONENT_PLAYER_ID");
        for (Map.Entry<Integer, Entity> x : heroes().entrySet()) {
            Entity e = x.getValue(); Player p = new Player();
            p.playerId = x.getKey(); p.cardId = e.cardId; p.name = e.name.length() > 0 ? e.name : String.valueOf(names.get(e.cardId));
            p.place = e.num("PLAYER_LEADERBOARD_PLACE"); p.tier = Math.max(1, e.num("PLAYER_TECH_LEVEL"));
            p.hp = e.hp(); p.dead = p.hp <= 0; p.me = p.playerId == meId; p.next = !p.me && p.playerId == next;
            p.board = boards.get(p.playerId); if (upSeed.equals(s.seed) && ups.containsKey(p.playerId)) p.ups.putAll(ups.get(p.playerId));
            if (p.board != null) for (Minion q : p.board.minions) if (q.name == null || q.name.length() == 0) { String n = names.get(q.cardId); if (n != null) q.name = n; }
            if (p.me) { s.tier = p.tier; s.hp = p.hp; s.tierTurn = p.tier == 1 ? 0 : tierSeed.equals(seed()) && lastTier == p.tier ? tierTurn : -1; }
            if (p.me) { s.place = p.place; s.myHero = p.name; s.myHeroCard = p.cardId; }
            s.players.add(p);
        }
        Collections.sort(s.players, new Comparator<Player>() { public int compare(Player a, Player b) { return a.place - b.place; } });
        counts(s); if (!mineSeed.equals(s.seed)) { mineSeed = s.seed; mineAt.clear(); } if (s.inGame && !s.over && !s.inCombat && !s.board.isEmpty()) mineAt.put(s.turn, new ArrayList<Minion>(s.board)); List<Minion> was = mineAt.get(s.turn - 1); if (was != null) s.before.addAll(was); s.grew = Engine.grew(mineAt.get(s.turn - 1), mineAt.get(s.turn - 2), mineAt.get(s.turn - 3));
        return s;
    }
}
