package fr.perso.bgtracker;
import java.io.*; import java.nio.file.*; import org.json.*;
public class LobbyTest { public static void main(String[] a) throws Exception {
  Tavern.parse(new String(Files.readAllBytes(Paths.get(a[1])), "UTF-8")); GameTracker t = new GameTracker(); BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(a[0]), "UTF-8")); String l, last = "";
  SimView.Odds win = new SimView.Odds(), bad = new SimView.Odds(); win.won = 82; bad.lost = 70; bad.die = 14;
  while ((l = r.readLine()) != null) { t.line(l); if (!l.contains("EndCurrentTaskList")) continue; GameTracker.State s = t.state(); String k = s.turn + "/" + s.tier; if (s.inCombat || k.equals(last)) continue; last = k;
    System.out.println("tour " + s.turn + " ★" + s.tier + " pv " + s.hp + " adversaires " + Lobby.tiers(s)); win.turn = bad.turn = s.turn;
    for (SimView.Odds o : new SimView.Odds[]{null, win, bad}) { Tavern.Advice v = Tavern.advise(s.myHeroCard, s.turn, s.tier, s.hp, s.tierTurn); if (v == null) continue; Lobby.adjust(v, s, o); System.out.printf("   stat %.0f note %.0f %s%n", v.percent, v.score, v.why); } }
  for (GameTracker.Player p : t.state().players) System.out.println(p.name + (p.me ? " (moi)" : "") + " " + p.ups);
  System.out.println(Lobby.habits(new JSONArray("[{\"card\":\"X\",\"ups\":{\"2\":2,\"3\":5}},{\"card\":\"H\",\"ups\":{\"2\":3,\"3\":4}}]"), "H") + " | " + Lobby.habits(new JSONArray("[{\"card\":\"X\",\"ups\":{\"2\":2,\"3\":5}},{\"card\":\"H\",\"ups\":{\"2\":3,\"3\":4}}]"), "Z")); } }
