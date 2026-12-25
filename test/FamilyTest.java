package fr.perso.bgtracker;
import java.util.*;
public class FamilyTest { static Stats.Comp k(String id, double avg, String... core) { Stats.Comp c = new Stats.Comp(); c.id = c.name = id; c.tribe = Stats.race(id.split("_")[0]); c.avg = avg; c.core.addAll(Arrays.asList(core)); return c; }
  static void i(String id, String race) { Stats.Info x = new Stats.Info(); x.name = id; x.tier = 3; x.race = race; Stats.info.put(id, x); }
  static void show(String... f) { SimView.Data d = new SimView.Data(); d.tribes.addAll(Arrays.asList(f)); d.complete = f.length >= 5; StringBuilder b = new StringBuilder(f.length + " familles :"); for (Stats.Comp c : Stats.forHero("H", d)) b.append(' ').append(c.name).append(Review.seen(c, d) ? "" : "(?)"); System.out.println(b); }
  public static void main(String[] a) { i("m", "Méca"); i("d", "Dragon"); i("b", "Bête"); i("dn", "Dragon / Naga"); i("x", ""); i("e", "Élémentaire");
    Stats.comps = Arrays.asList(k("mech_magnet", 2.8, "m", "m"), k("dragon_evoker", 3.0, "d", "dn"), k("beast_beetle", 3.2, "b", "x"), k("naga_x", 2.9, "dn", "dn"), k("neutral_tea_set", 3.3, "x"), k("neutral_mecha", 3.1, "m", "m", "x"), k("undead_butcher", 2.7, "x"));
    show(); show("Bête"); show("Bête", "Dragon", "Pirate"); show("Bête", "Dragon", "Pirate", "Démon", "Murloc"); } }
