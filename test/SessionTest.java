package fr.perso.bgtracker;
import java.util.*; import org.json.*;
/** Journees, cotes et synchro des cotes. */
public class SessionTest {
  static long at(int d, int h) { return new GregorianCalendar(2026, 11, d, h, 30).getTimeInMillis(); }
  static JSONObject g(String s, int place, long at, int mmr) throws Exception { JSONObject o = new JSONObject().put("seed", s).put("place", place).put("date", "26/12/2026").put("review", ""); if (at > 0) o.put("at", at); if (mmr > 0) o.put("mmr", mmr).put("mmrAt", at); return o; }
  static void is(Object a, Object b) throws Exception { if (!a.equals(b)) throw new Exception(a + " au lieu de " + b); }
  public static void main(String[] x) throws Exception {
    JSONArray a = new JSONArray().put(g("a", 3, at(25, 22), 6000)).put(g("b", 1, at(26, 20), 6110)).put(g("c", 6, at(26, 23), 0)).put(g("d", 2, at(27, 1), 6150));
    List<Session> l = Session.all(a); is(l.size(), 2); Session s = l.get(1); is(s.games.size(), 3); is(s.start, 6000); is(s.now, 6150); is(s.change(), "+150"); is(s.missing, 1); is(s.prior(0), 6000); is(s.prior(1), 6110); is(s.prior(2), 0); is(s.top, 2); is(s.won, 1); is(s.day, "20261226");
    is(Session.of(a, at(27, 3)).games.size(), 3); is(Session.of(a, at(27, 9)) == null, true); is(l.get(0).start, 0); is(l.get(0).change(), "");
    JSONArray season = new JSONArray().put(g("a", 3, at(25, 22), 9000)).put(g("b", 1, at(26, 20), 300)); is(Session.all(season).get(1).start, 0); season.optJSONObject(1).put("mmr0", 0 + 200); is(Session.all(season).get(1).change(), "+100");
    is(Session.change(100, 60), "−40"); is(Session.change(5, 5), "="); is(Session.curve(a, 2).length, 2); is(Session.curve(a, 9)[2], 6150); is(Session.all(new JSONArray()).size(), 0);
    JSONArray m = new JSONArray().put(g("a", 3, at(25, 22), 0)), o = new JSONArray().put(g("a", 3, 0, 0).put("mmr", 7000).put("mmrAt", 5L).put("review", "r")); JSONArray u = Sync.union(m, o, new HashMap<String, String>()); is(u.length(), 1); is(u.optJSONObject(0).optInt("mmr"), 7000); is(u.optJSONObject(0).optLong("at"), at(25, 22)); is(u.optJSONObject(0).optString("review"), "r");
    JSONArray n = new JSONArray().put(g("a", 3, 0, 0).put("mmr", 7050).put("mmrAt", 9L)); is(Sync.union(o, n, new HashMap<String, String>()).optJSONObject(0).optInt("mmr"), 7050); is(Sync.union(n, o, new HashMap<String, String>()).optJSONObject(0).optInt("mmr"), 7050);
    is(Sync.union(new JSONArray().put(a.get(3)), new JSONArray().put(a.get(2)).put(a.get(0)), new HashMap<String, String>()).optJSONObject(2).optString("seed"), "d"); System.out.println("sessions ok : " + s.line()); } }
