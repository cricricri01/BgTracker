package fr.perso.bgtracker;

import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Parties jouees le meme jour, avec la cote que le joueur a notee. Une journee va de 5 h a 5 h : une soiree ne se coupe pas a minuit. Java pur, testable sur PC. */
class Session {
    String day = ""; final List<JSONObject> games = new ArrayList<JSONObject>(); /** Cote avant la premiere partie et apres la derniere notee, 0 si inconnue. */ int start, now; double avg; int top, won, missing; private int before;
    boolean known() { return start > 0 && now > 0; } int delta() { return known() ? now - start : 0; }
    private static String stamp(Date d) { return new SimpleDateFormat("yyyyMMdd", Locale.FRANCE).format(d); }
    static String day(long at) { return stamp(new Date(at - 5 * 3600000L)); }
    static String day(JSONObject o) { long at = o.optLong("at"); if (at > 0) return day(at); String d = o.optString("date"); return d.matches("\\d\\d/\\d\\d/\\d{4}") ? d.substring(6) + d.substring(3, 5) + d.substring(0, 2) : ""; }
    String title() { return day.substring(6) + "/" + day.substring(4, 6) + "/" + day.substring(0, 4); }

    /** De la plus ancienne a la plus recente ; les parties sans date connue sont laissees de cote. */
    static List<Session> all(JSONArray a) {
        TreeMap<String, Session> m = new TreeMap<String, Session>(); int last = 0; Session cur = null;
        for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o == null) continue; String d = day(o); if (d.length() == 0) { last = o.optInt("mmr"); continue; } cur = m.get(d); if (cur == null) { m.put(d, cur = new Session()); cur.day = d; cur.before = last; } cur.games.add(o); last = o.optInt("mmr"); }
        for (Session s : m.values()) s.count(); return new ArrayList<Session>(m.values());
    }
    private void count() {
        int n = games.size(), sum = 0, first = 0; for (JSONObject o : games) { int p = o.optInt("place"), r = o.optInt("mmr"); sum += p; if (p <= 4) top++; if (p == 1) won++; if (r > 0) { now = r; if (first == 0) first = r; } else missing++; } avg = sum / (double) n;
        start = games.get(0).optInt("mmr0"); if (start == 0 && before > 0 && (first == 0 || Math.abs(first - before) <= 500)) start = before; // un grand ecart : nouvelle saison ou autre compte
    }
    static Session of(JSONArray a, long time) { String d = day(time); for (Session s : all(a)) if (s.day.equals(d)) return s; return null; }
    /** Cote avant cette partie, 0 si inconnue. */
    int prior(int i) { return i > 0 ? games.get(i - 1).optInt("mmr") : start; }
    static int prior(JSONArray a, String seed) { for (Session s : all(a)) for (int i = 0; i < s.games.size(); i++) if (s.games.get(i).optString("seed").equals(seed)) return s.prior(i); return 0; }
    /** Points gagnes ou perdus, "" si l'une des deux cotes manque. */
    static String change(int from, int to) { return from <= 0 || to <= 0 ? "" : to > from ? "+" + (to - from) : to < from ? "−" + (from - to) : "="; }
    String change() { return change(start, now); }
    /** "2e, 5e, 1er · moyenne 2,7" */
    String line() { StringBuilder b = new StringBuilder(); int n = games.size(); for (int i = Math.max(0, n - 8); i < n; i++) b.append(b.length() > 0 ? ", " : n > 8 ? "… " : "").append(OverlayService.place(games.get(i).optInt("place"))); return b + String.format(Locale.FRANCE, " · moyenne %.1f", avg); }
    /** Dernieres cotes notees, dans l'ordre. */
    static int[] curve(JSONArray a, int max) { List<Integer> l = new ArrayList<Integer>(); for (int i = 0; i < a.length(); i++) { int r = a.optJSONObject(i).optInt("mmr"); if (r > 0) l.add(r); } int n = Math.min(max, l.size()); int[] v = new int[n]; for (int i = 0; i < n; i++) v[i] = l.get(l.size() - n + i); return v; }
}
