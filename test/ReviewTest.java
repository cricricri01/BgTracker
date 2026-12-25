package fr.perso.bgtracker;
import java.io.*; import java.nio.file.*; import java.util.*; import org.json.*;
public class ReviewTest { public static void main(String[] a) throws Exception {
  GameTracker t = new GameTracker(); for (int i = 0; i < 2; i++) { BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(a[i]), "UTF-8")); String l; while ((l = r.readLine()) != null) t.line(l); }
  GameTracker.State s = t.state(); System.out.println("a moi " + s.mine + " dorees " + s.golden + " taverne " + s.shop.size());
  JSONArray cs = new JSONArray(new String(Files.readAllBytes(Paths.get(a[4])), "UTF-8")); for (int i = 0; i < cs.length(); i++) { JSONObject o = cs.getJSONObject(i); Stats.Info x = new Stats.Info(); x.name = o.optString("name"); x.tier = o.optInt("techLevel"); Stats.info.put(o.getString("id"), x); }
  String[][] k = {{"dragon_x", "Dragons", "BG24_500", "BG33_924", "BG36_245", "BG29_813"}, {"beast_x", "Beasts", "BG36_210", "BG36_202", "BG26_805"}, {"mech_x", "Mechs", "BG32_172", "BG26_149"}, {"murloc_x", "Murlocs", "BG27_556", "BG33_318", "BG26_354"}};
  List<Stats.Comp> l = new ArrayList<Stats.Comp>(); double p = 2.8; for (String[] q : k) { Stats.Comp c = new Stats.Comp(); c.id = q[0]; c.name = q[1]; c.tribe = Stats.race(q[0].split("_")[0]); c.avg = p += 0.1; c.core.addAll(Arrays.asList(q).subList(2, q.length)); l.add(c); } l.get(1).heroes.put("TB_BaconShop_HERO_56", new double[]{900, 2.1}); Stats.comps = l;
  JSONObject o = new JSONObject(new String(Files.readAllBytes(Paths.get(a[2])))); SimView.Data d = new SimView.Data(); JSONArray tr = o.getJSONArray("tribes"); for (int i = 0; i < tr.length(); i++) d.tribes.add(Stats.race(tr.getString(i))); d.complete = tr.length() >= 5;
  JSONArray g = o.getJSONArray("fights"); for (int i = 0; i < g.length(); i++) { JSONObject x = g.getJSONObject(i); SimView.Odds y = new SimView.Odds(); y.won = x.getDouble("won"); y.tied = x.getDouble("tied"); y.lost = x.getDouble("lost"); d.fights.put(x.getInt("turn"), y); }
  System.out.println(d.tribes); for (Stats.Comp c : Stats.forHero("TB_BaconShop_HERO_56_SKIN_A", d)) System.out.printf("%s %.2f%n", c.name, Stats.fit(c, "TB_BaconShop_HERO_56"));
  System.out.println(Review.make(s, d, new String(Files.readAllBytes(Paths.get(a[3])))).text()); } }
