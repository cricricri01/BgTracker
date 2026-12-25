package fr.perso.bgtracker;
import java.util.*;
public class PickTest { static GameTracker.ShopCard c(String id) { GameTracker.ShopCard x = new GameTracker.ShopCard(); x.cardId = id; return x; }
  public static void main(String[] a) throws Exception { for (String l : new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("assets/powers.tsv")), "UTF-8").split("\n")) Stats.powers.put(l.split("\t")[0], l.split("\t")[1]);
    Stats.mean = 4.4; double v = 3.7; for (String p : new String[]{"BG20_HERO_100p", "BG20_HERO_101p", "BG20_HERO_102p"}) { Stats.Hero h = new Stats.Hero(); h.avg = v; v += 0.6; Stats.heroes.put(Stats.powers.get(p), h); }
    GameTracker.State s = new GameTracker.State(); s.turn = 4; s.myHeroCard = "H"; for (String p : new String[]{"BG20_HERO_102p", "BG20_HERO_100p", "BG20_HERO_101p", "BG34_Treasure_610"}) s.options.add(c(p));
    for (Advisor.Tip t : Advisor.plan(s, new SimView.Data(), new ArrayList<String>(), "").options) System.out.printf("%.2f %s %s%n", t.score, t.cardId, t.why); } }
