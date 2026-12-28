package fr.perso.bgtracker;

import java.util.*;

/** Compteurs de partie : ce que le jeu compte sans toujours le montrer. Java pur, testable sur PC. */
class Counters {
    static class Count { String id, name, value, why; boolean main; }
    /** Sorts qui donnent de l'or quand on les joue. 0 : la valeur est portee par la carte (elle grandit). */
    private static final String[][] COINS = {{"BG37_Giant_880", "0"}, {"BG27_Anomaly_302t", "0"}, {"BGS_Treasures_025", "0"}, {"BG28_810", "1"}, {"BG28_571", "1"}, {"BG33_815", "2"}, {"BG36_303", "2"}, {"BG28_513", "3"}, {"BGS_200t", "1"}, {"TB_BaconUps_256t", "2"}, {"BGS_Treasures_014", "1"}, {"TB_BaconShop_HP_008a", "1"}, {"TB_BaconShop_HP_080t", "1"}, {"BG28_521t", "1"}, {"BG27_Anomaly_574t2", "3"}, {"BG32_MagicItem_205t", "3"}, {"BG33_Reward_012t", "5"}, {"BG37_Giant_910t2", "3"}, {"BG24_HERO_100_Buddyt", "8"}, {"BG24_HERO_100_Buddy_Gt", "16"}};
    /** Or donne par cette carte, -1 si ce n'est pas son role ; data est le nombre ecrit sur la carte. */
    static int coin(String id, int data) { for (String[] c : COINS) if (c[0].equals(id)) { int n = Integer.parseInt(c[1]); return n > 0 ? n : Math.max(0, data); } return -1; }
    static boolean grows(String id) { return id.equals("BG37_Giant_880") || id.equals("BG27_Anomaly_302t"); }
    /** Etiquettes du joueur a suivre : le journal ecrit tantot le nom, tantot le numero. */
    static final String[][] TAGS = {{"BACON_BLOODGEMBUFFATKVALUE", "1844"}, {"BACON_BLOODGEMBUFFHEALTHVALUE", "2827"}, {"TAVERN_SPELL_ATTACK_INCREASE", "3989"}, {"TAVERN_SPELL_HEALTH_INCREASE", "3990"}, {"BACON_ELEMENTAL_BUFFATKVALUE", "4002"}, {"BACON_ELEMENTAL_BUFFHEALTHVALUE", "4001"}, {"BACON_PIRATE_BUFFATKVALUE", "4567"}, {"BACON_PIRATE_BUFFHEALTHVALUE", "4568"}, {"BACON_PLAYER_EXTRA_GOLD_NEXT_TURN", "4286"}, {"BACON_PLAYER_OVERDRAWN_GOLD_NEXT_TURN", "4287"}, {"BACON_FREE_REFRESH_COUNT", "4536"}, {"BACON_ELEMENTAL_PLAY_COUNTER", "2878"}, {"NUM_SPELLS_PLAYED_THIS_GAME", "1780"}, {"NUM_RESOURCES_SPENT_THIS_GAME", "418"}, {"NUM_FRIENDLY_MINIONS_THAT_DIED_THIS_GAME", "412"}};
    static boolean enchant(String id) { return id.endsWith("pe") || id.startsWith("BG_ShopBuff") && !id.endsWith("_Ench") || id.equals("BG28_884e") || id.equals("Bacon_Free_Refresh_Player_Ench"); }

    private final GameTracker.State s; private final List<Count> out = new ArrayList<Count>();
    private Counters(GameTracker.State s) { this.s = s; }
    private int tag(String t) { Integer n = s.tags.get(t); return n == null ? 0 : n; }
    private int[] ench(String id) { int[] n = s.enchants.get(id); return n == null ? new int[3] : n; }
    private boolean own(String... ids) { for (String i : ids) if (s.mine.containsKey(i) || s.golden.contains(i)) return true; return false; }
    private int kin(String race) { int n = 0; Set<String> l = new HashSet<String>(s.mine.keySet()); l.addAll(s.golden); for (String i : l) { Stats.Info x = Stats.info.get(i); if (x != null && x.race.contains(race)) n++; } return n; }
    private void add(boolean main, String id, String name, String value, String why) { Count c = new Count(); c.main = main; c.id = id; c.name = name; c.value = value; c.why = why; out.add(c); }
    private static String two(int a, int h) { return "+" + a + "/+" + h; }
    private void buff(boolean main, String id, String name, int a, int h, String why) { if (a > 0 || h > 0) add(main, id, name, two(a, h), why); }

    static List<Count> of(GameTracker.State s) { Counters c = new Counters(s); if (s.inGame && s.battlegrounds && !s.over && !s.choosing && s.turn > 0) c.fill(); return c.out; }
    /** Les plus utiles d'abord ; en debut de partie on complete a deux avec les compteurs generaux. */
    static List<Count> top(GameTracker.State s, int max) { List<Count> l = of(s), r = new ArrayList<Count>(); for (Count c : l) if (c.main && r.size() < max) r.add(c); for (Count c : l) if (!c.main && r.size() < 2) r.add(c); return r; }
    private void fill() {
        int hand = 0; List<String> from = new ArrayList<String>(); String art = ""; for (GameTracker.Coin c : s.coins) { hand += c.gold; if (!from.contains(c.name)) from.add(c.name); if (art.length() == 0) art = c.id; }
        if (hand > 0) add(true, art, "Or en main", "+" + hand + " or", "À jouer quand tu veux : " + Engine.join(from, ", ") + ".");
        int next = tag("BACON_PLAYER_EXTRA_GOLD_NEXT_TURN") - tag("BACON_PLAYER_OVERDRAWN_GOLD_NEXT_TURN"), bet = ench("BG28_884e")[2];
        if (next != 0 || bet > 0) add(true, next < 0 ? "BG28_513" : bet > 0 && next == 0 ? "BG28_884" : "BG28_800", "Or au prochain tour", (next > 0 ? "+" : next < 0 ? "−" : "") + (next == 0 ? "+" + 3 * bet + " ?" : Math.abs(next) + " or"), bet > 0 ? "Et " + 3 * bet + " de plus si tu gagnes le combat." : "En plus de l'or normal du tour.");
        if (tag("BACON_FREE_REFRESH_COUNT") > 0) add(true, "BGS_116", "Actualisations gratuites", "×" + tag("BACON_FREE_REFRESH_COUNT"), "Utilise-les avant de dépenser ton or.");
        int ga = tag("BACON_BLOODGEMBUFFATKVALUE"), gh = tag("BACON_BLOODGEMBUFFHEALTHVALUE"); boolean boar = kin("Huran") > 0; if (ga + gh > 0 || boar) add(boar, "BG20_GEM", "Gemmes de sang", two(1 + ga, 1 + gh), "Ce que donne chaque gemme en ce moment.");
        buff(true, "BG28_168", "Sorts de taverne", tag("TAVERN_SPELL_ATTACK_INCREASE"), tag("TAVERN_SPELL_HEALTH_INCREASE"), "Bonus ajouté à chacun de tes sorts de taverne.");
        int[] n = ench("BG_ShopBuff"); buff(true, "BG28_886", "Serviteurs en taverne", n[0], n[1], "Bonus de tout serviteur proposé en taverne.");
        String[][] f = {{"Elemental", "Élémentaire", "BGS_104"}, {"Demon", "Démon", "BG27_016"}, {"Dragon", "Dragon", "BG33_924"}, {"Beast", "Bête", "BGS_018"}, {"Mech", "Méca", "BG26_147"}, {"Murloc", "Murloc", "BG21_015"}, {"Naga", "Naga", "BG32_860"}, {"Pirate", "Pirate", "BG26_810"}, {"Quilboar", "Huran", "BG20_100"}, {"Undead", "Mort-vivant", "BG25_011"}};
        for (String[] x : f) { n = ench("BG_ShopBuff_" + x[0]); buff(kin(x[1]) > 0, x[2], x[1] + " en taverne", n[0], n[1], "Bonus propre à cette famille quand elle est proposée."); }
        n = ench("BG34_854pe"); buff(true, "BG34_865", "À chaque actualisation", n[0], n[1], "Un serviteur au hasard de la taverne reçoit ce bonus.");
        n = ench("BG25_011pe"); if (n[0] > 0) add(kin("Mort-vivant") > 0, "BG25_011", "Attaque des Morts-vivants", "+" + n[0], "Où qu'ils soient, y compris ceux à venir.");
        buff(kin("Élémentaire") > 0, "BG32_841", "Effets des Élémentaires", tag("BACON_ELEMENTAL_BUFFATKVALUE"), tag("BACON_ELEMENTAL_BUFFHEALTHVALUE"), "Bonus ajouté à ce que donnent tes Élémentaires.");
        buff(kin("Pirate") > 0, "BG26_810", "Effets des Pirates", tag("BACON_PIRATE_BUFFATKVALUE"), tag("BACON_PIRATE_BUFFHEALTHVALUE"), "Bonus ajouté à ce que donnent tes Pirates.");
        n = ench("BG31_808pe"); buff(true, "BG31_808", "Scarabées", n[0], n[1], "Bonus de tes Scarabées pour la partie.");
        n = ench("BG25_008pe"); if (n[0] > 0) add(own("BG25_008"), "BG25_008", "Chevaliers éternels morts", "" + n[0], "Chaque mort renforce tous les autres.");
        n = ench("BG_TTN_401pe"); if (n[0] > 0) add(own("BG_TTN_401"), "BG_TTN_401", "Automates invoqués", "" + n[0], "Chaque automate de plus renforce tous les autres.");
        int e = tag("BACON_ELEMENTAL_PLAY_COUNTER"), z = tag("NUM_SPELLS_PLAYED_THIS_GAME"), g = tag("NUM_RESOURCES_SPENT_THIS_GAME"), m = tag("NUM_FRIENDLY_MINIONS_THAT_DIED_THIS_GAME");
        if (e > 0) add(own("BG37_014"), "BG37_014", "Élémentaires joués", "" + e, "Depuis le début de la partie."); if (z > 0) add(own("BG37_330", "BG31_035"), "BG28_168", "Sorts joués", "" + z, "Depuis le début de la partie.");
        if (s.untilChrono > 0) add(true, "BG34_Treasure_610", "Taverne chrono", s.untilChrono + (s.untilChrono > 1 ? " tours" : " tour"), s.untilChrono == 1 ? "Au prochain tour." : "Dans " + s.untilChrono + " tours.");
        if (g > 0) add(false, "BG28_810", "Or dépensé", "" + g, "Depuis le début de la partie."); if (m > 0) add(false, "BG25_013", "Serviteurs morts", "" + m, "Les tiens, depuis le début de la partie.");
    }
    /** Famille principale d'un plateau et nombre de serviteurs, "" si on ne sait pas. */
    static String family(GameTracker.Board b) {
        if (b == null || b.minions.isEmpty()) return ""; Map<String, Integer> n = new TreeMap<String, Integer>(); int all = 0; String best = ""; int top = 0;
        for (GameTracker.Minion m : b.minions) { String id = m.cardId.endsWith("_G") ? m.cardId.substring(0, m.cardId.length() - 2) : m.cardId; Stats.Info x = Stats.info.get(id); if (x == null) continue; for (String r : Stats.FAMILIES) if (x.race.contains(r)) { Integer k = n.get(r); n.put(r, k = k == null ? 1 : k + 1); if (k > top) { top = k; best = r; } } }
        return top >= 2 && top * 5 >= b.minions.size() * 2 ? best : b.minions.size() < 4 ? "" : "Mixte"; // trop peu de serviteurs : rien a en dire
    }
}
