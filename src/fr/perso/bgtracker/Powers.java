package fr.perso.bgtracker;

import java.util.*;

/** Ce que fait chaque pouvoir de heros et chaque sort de taverne, pour les noter sur leur effet et non sur leur prix. Java pur. */
class Powers {
    /** what : type d'effet. a : ampleur (stats, or, decalage de niveau). turn / tier : deblocage. first : a jouer avant les achats, sinon apres. once : une seule fois dans la partie. */
    static class Power { String what; double a; int turn, tier; boolean first, once; String fam = ""; }
    private static final Map<String, Power> ALL = new HashMap<String, Power>();
    /** id, effet, ampleur, options : F avant les achats, 1 une seule fois, Tn debloque au tour n, Nn a la taverne n, autre : famille. */
    private static final String[] ACTIVE = {
        "TB_BaconShop_HP_047 disc 0 F", "BG21_HERO_010p disc 0 F", "BG23_HERO_306p disc 0 F T3", "BG25_HERO_105p disc 0 F N2", "TB_BaconShop_HP_015 disc 0 F N4 Méca", "TB_BaconShop_HP_064 disc 0 F N4 Dragon", "TB_BaconShop_HP_041 disc 0 F", "TB_BaconShop_HP_041a disc 0 F Bête", "TB_BaconShop_HP_041b disc 0 F Méca", "TB_BaconShop_HP_041c disc 0 F Murloc", "TB_BaconShop_HP_041d disc 0 F Démon", "TB_BaconShop_HP_041f disc 0 F Dragon", "TB_BaconShop_HP_041g disc 0 F Pirate", "TB_BaconShop_HP_041h disc 0 F Élémentaire", "TB_BaconShop_HP_041i disc 0 F Huran", "TB_BaconShop_HP_041j disc 0 F Naga", "TB_BaconShop_HP_041k disc 0 F Mort-vivant", "TB_BaconShop_HP_041l disc 0 F Aberration", "BG22_HERO_007p2 disc 0 F Naga", "BG25_HERO_100p disc 1 F", "BG37_HERO_300p bought 0",
        "TB_BaconShop_HP_072 card 0 F Pirate", "BG36_HERO_002p card 0 F", "TB_BaconShop_HP_702t undead 0", "BG36_HERO_000p discard 0", "BG21_HERO_020p pot 0",
        "TB_BaconShop_HP_049 steal 0 F", "TB_BaconShop_HP_040 steal 0.5 F", "BG20_HERO_101p steal -0.6 F", "TB_BaconShop_HP_068 steal -1.2 F", "BG23_HERO_305p heist 0 F",
        "TB_BaconShop_HP_028 fresh 1", "TB_BaconShop_HP_077 foe 0", "BG34_HERO_001p spells 0", "TB_BaconShop_HP_011 upgrade 0 F", "TB_BaconShop_HP_052 replace 0 F",
        "TB_BaconShop_HP_001 stat 2", "TB_BaconShop_HP_702 stat 2", "BG21_HERO_000p random 2", "BG26_HERO_102p tier 1", "BG26_HERO_102p2 tier 1", "TB_BaconShop_HP_085 tier 2", "BG20_HERO_103p gems 2", "TB_BaconShop_HP_051 plain 2", "TB_BaconShop_HP_050 feed 4",
        "TB_BaconShop_HP_010 shield 0", "TB_BaconShop_HP_018 fight 10", "TB_BaconShop_HP_024 reborn 0", "TB_BaconShop_HP_017 fight 0", "TB_BaconShop_HP_020 fight 0", "BG20_HERO_201p fight 0", "BG20_HERO_201p2 fight 0", "BG22_HERO_000p fight 0", "BG22_HERO_000p_Alt fight 0", "BG22_HERO_001p fight 0", "BG25_HERO_103p reborn 0", "TB_BaconShop_HP_053 fight 0",
        "TB_BaconShop_HP_022 cry 0 T3", "TB_BaconShop_HP_102 third 0", "TB_BaconShop_HP_046 golden 0 1", "BG31_HERO_005p golden 0 1", "TB_BaconShop_HP_076 bank 0 1", "BG28_HERO_400p gold 3.5 F", "TB_BaconShop_HP_009 cheaper 0 F", "TB_BaconShop_HP_081 guess 1.5 F", "BG23_HERO_303p2 guess 0.6 F", "BG27_Anomaly_805t guess 0.6 F",
        "TB_BaconShop_HP_075 trash 0 F", "TB_BaconShop_HP_084 swap 0", "BG20_HERO_301p devour 0", "BG28_HERO_801p spell 0 F", "BG31_HERO_003p spell 0", "BG31_HERO_006p discount 0 F T3", "BG32_HERO_001p rich 0 F", "TB_BaconShop_HP_074 dig 0 F", "BG31_HERO_811p larva 0", "BG31_HERO_811p2 larva 0"};
    static { for (String l : ACTIVE) { String[] f = l.split(" "); Power p = new Power(); p.what = f[1]; p.a = Double.parseDouble(f[2]); for (int i = 3; i < f.length; i++) if (f[i].equals("F")) p.first = true; else if (f[i].equals("1")) p.once = true; else if (f[i].matches("T\\d+")) p.turn = Integer.parseInt(f[i].substring(1)); else if (f[i].matches("N\\d")) p.tier = Integer.parseInt(f[i].substring(1)); else p.fam = f[i]; ALL.put(f[0], p); } }
    static Power of(String id) { return ALL.get(id); }

    /** Pouvoirs passifs : ce qu'ils ajoutent a un achat, en or. */
    static double passive(String id, Engine.Card c, int tier) {
        if (c == null) return 0; if (c.spell) return id.equals("BG28_HERO_800p") ? 0.35 : id.equals("TB_BaconShop_HP_087") || id.equals("BG20_HERO_242p") || id.equals("BG31_HERO_802p") ? 0.25 : 0; boolean any = c.fam.contains("Tous types");
        if (id.equals("BG26_HERO_101p")) return any || c.fam.contains("Pirate") ? 1 : 0; if (id.equals("TB_BaconShop_HP_072")) return any || c.fam.contains("Pirate") ? 0.6 : 0; if (id.equals("TB_BaconShop_HP_088")) return tier < 6 && (any || c.fam.contains("Élémentaire")) ? 0.9 : 0;
        if (id.equals("TB_BaconShop_HP_066") || id.equals("BG20_HERO_280p5")) return id.startsWith("TB") ? 0.35 : 0.8; if (id.equals("TB_BaconShop_HP_048")) return c.has.contains("Cris de guerre") ? 0.8 : 0; if (id.equals("BG20_HERO_242p")) return 0.12 * c.tier; if (id.equals("TB_BaconShop_HP_087") || id.equals("BG31_HERO_802p") || id.equals("BG20_HERO_102p") || id.equals("TB_BaconShop_HP_001")) return 0.3;
        if (id.equals("TB_BaconShop_HP_105")) return c.has.contains("Râles d’agonie") || c.has.contains("Râles d'agonie") ? 0.9 : 0; if (id.equals("TB_BaconShop_HP_107") || id.equals("BG22_HERO_200p") || id.equals("BG22_HERO_305p")) return c.tags.contains("Repop") ? 0.8 : 0; if (id.equals("TB_BaconShop_HP_051")) return c.fam.isEmpty() ? 0.8 : 0; if (id.equals("TB_BaconShop_HP_008") || id.equals("TB_BaconShop_HP_056")) return 0.25; return 0;
    }

    // ---- sorts : effet, stats par cible, cibles
    private static final Map<String, String[]> SPELLS = new HashMap<String, String[]>();
    private static final String[] CAST = {"BG28_168 all 2", "BG28_169 all 4", "BG28_503 one 3", "BG28_520 one 3", "BG28_825 one 5", "BG28_845 type 4", "BG28_888 type 4", "BG28_897 one 4", "BG28_966 shop 2", "BG31_881 all 4", "BG31_886 one 12", "BG32_337 one 5", "BG32_815 one 6", "BG33_811 four 3", "BG33_812 four 3", "BG33_813 one 8", "BG33_817 shield 4", "BG34_272 all 6", "BG34_990 all 4", "BG35_149 fam:Murloc 4", "BG35_922 fam:Naga 4", "BG35_951 four 2", "BG36_624 one 6", "BG36_883 one 6", "BG37_890 one 6", "BG37_891 one 6", "BG37_892 one 6", "BG37_893 one 6", "EBG_Spell_014 one 4", "BG36_884 one 12", "BG37_894 one 24",
        "BG28_814 grow 6", "BG37_311 growfam:Dragon 4", "BG28_886 always 4", "BG35_912 always 5", "BG34_444 always 3", "BG37_320 fam:Bête 6", "BG28_607 eat 3", "BG36_880 eat 2",
        "BG28_504 card 1", "BG33_101 card 1", "BG28_518 card 0", "BG33_814 card 0", "BG34_330 disc 0", "BG28_521 disc 0", "BG28_882 disc 0", "BG28_GIL_836 disc 0", "BG34_888 disc 0", "BG31_896 disc 7", "BG28_601 two 0", "BG31_819 two 3", "BG28_512 lasso 0",
        "BG28_573 fight 1", "BG34_889 fight 0.8", "BG31_889 fight 1", "BG37_900 fight 0.4", "BG28_507 fight 0.7", "BG28_830 gold 0", "EBG_Spell_017 gold 0", "BG28_500 armor 0"};
    static { for (String l : CAST) { String[] f = l.split(" "); SPELLS.put(f[0], new String[]{f[1], f[2]}); } }
    static String[] spell(String id) { return SPELLS.get(id); }
}
