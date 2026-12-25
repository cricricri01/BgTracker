package fr.perso.bgtracker;

import android.content.Context;
import java.io.*;
import java.util.*;

/** Anglais : l'appli est ecrite en francais, chaque texte affiche passe par tr(). Les phrases a trous sont dans assets/en.tsv. */
class Lang {
    private static volatile boolean en; private static final Map<String, String> exact = new HashMap<String, String>(), memo = Collections.synchronizedMap(new LinkedHashMap<String, String>(512, 0.75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 4000; } });
    private static class Rule { String[] fr, en; int[] order; int weight; boolean word; } private static final List<Rule> rules = new ArrayList<Rule>(); static final Set<String> missed = Collections.synchronizedSet(new TreeSet<String>()); static boolean watch;
    static boolean en() { return en; }
    static String chosen(Context c) { return c.getSharedPreferences("lang", 0).getString("lang", ""); }
    static void choose(Context c, String l) { c.getSharedPreferences("lang", 0).edit().putString("lang", l).apply(); start(c); Stats.relabel(c); }
    static void start(Context c) { String l = chosen(c); if (l.length() == 0) l = Locale.getDefault().getLanguage().equals("fr") ? "fr" : "en"; if (l.equals("en") && exact.isEmpty()) try { parse(new BufferedReader(new InputStreamReader(c.getAssets().open("en.tsv"), "UTF-8"))); } catch (IOException e) { l = "fr"; } en = l.equals("en"); }
    static void force(boolean on) { en = on; }
    /** Une ligne : francais, tabulation, anglais. {} ou {1}, {2} marquent les trous. */
    static synchronized void parse(BufferedReader r) throws IOException {
        exact.clear(); rules.clear(); memo.clear(); String l; while ((l = r.readLine()) != null) { int i = l.indexOf('\t'); if (i <= 0 || l.startsWith("#")) continue; String f = l.substring(0, i).replace("\\n", "\n"), e = l.substring(i + 1).replace("\\n", "\n"); boolean one = f.contains("{w}"); f = f.replace("{w}", "{}"); if (f.indexOf("{}") < 0) { exact.put(f, e); continue; }
            Rule q = new Rule(); q.word = one; q.fr = f.split("\\{\\}", -1); for (String x : q.fr) q.weight += x.length(); List<String> p = new ArrayList<String>(); List<Integer> o = new ArrayList<Integer>(); int n = 0, at = 0; while (true) { int a = e.indexOf('{', at), b = a < 0 ? -1 : e.indexOf('}', a); if (a < 0 || b < 0) { p.add(e.substring(at)); break; } p.add(e.substring(at, a)); o.add(b == a + 1 ? n++ : Integer.parseInt(e.substring(a + 1, b)) - 1); at = b + 1; } q.en = p.toArray(new String[0]); q.order = new int[o.size()]; for (int k = 0; k < o.size(); k++) q.order[k] = o.get(k); rules.add(q); }
        Collections.sort(rules, new Comparator<Rule>() { public int compare(Rule a, Rule b) { return b.weight - a.weight; } }); r.close();
    }
    static String tr(CharSequence c) { if (c == null) return null; String s = c.toString(); if (!en || s.length() == 0) return s; String m = memo.get(s); if (m == null) memo.put(s, m = find(s, 0)); return m; }
    private static boolean word(String s) { for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) return true; return false; }
    /** Un trou ne deborde pas sur la phrase suivante. */
    private static boolean spans(String s) { for (int i = s.indexOf(". "); i >= 0; i = s.indexOf(". ", i + 1)) if (i >= 1 && Character.isDigit(s.charAt(i - 1)) || i >= 3 && Character.isLetterOrDigit(s.charAt(i - 1)) && s.charAt(i - 2) != ' ' && s.charAt(i - 3) != ' ') return true; return false; }
    private static String[] match(Rule q, String s) {
        String[] f = q.fr; int n = f.length - 1; if (!s.startsWith(f[0]) || !s.endsWith(f[n]) || s.length() < q.weight + n) return null; String[] g = new String[n]; int at = f[0].length(), end = s.length() - f[n].length();
        for (int i = 0; i < n; i++) { int z = i == n - 1 ? end : s.indexOf(f[i + 1], at + 1); if (z <= at || z > end) return null; g[i] = s.substring(at, z); if (g[i].indexOf('\n') >= 0 || q.word && g[i].contains(", ") || (i < n - 1 || f[n].length() > 0) && spans(g[i])) return null; at = z + (i == n - 1 ? 0 : f[i + 1].length()); } return g;
    }
    private static final String[] MARKS = {"• ", "✓ ", "⚠ "}, CUTS = {" · ", " / ", ", ", " : "};
    private static String rule(String s, int depth, int low, int high) { for (Rule q : rules) { if (q.weight >= high) continue; if (q.weight < low) return null; String[] g = match(q, s); if (g == null) continue; StringBuilder b = new StringBuilder(q.en[0]); for (int i = 0; i < q.order.length; i++) b.append(find(g[q.order[i]], depth + 1)).append(q.en[i + 1]); return b.toString(); } return null; }
    /** Phrase entiere, puis phrase a trous bien reconnaissable, puis ligne par ligne et phrase par phrase, puis petits morceaux. */
    private static String find(String s, int depth) {
        if (!word(s)) return number(s); String x = exact.get(s); if (x != null) return x; if (depth > 12) return s; for (String m : MARKS) if (s.startsWith(m)) return m + find(s.substring(m.length()), depth + 1); x = rule(s, depth, 14, 99999); if (x != null) return x;
        int i = s.indexOf('\n'); if (i >= 0) return find(s.substring(0, i), depth + 1) + "\n" + find(s.substring(i + 1), depth + 1); for (i = s.indexOf(". "); i > 0; i = s.indexOf(". ", i + 1)) if (i + 2 < s.length() && !Character.isDigit(s.charAt(i - 1)) || i > 3) return find(s.substring(0, i + 1), depth + 1) + " " + find(s.substring(i + 2), depth + 1);
        int a = 0, z = s.length(); while (a < z && s.charAt(a) == ' ') a++; while (z > a && s.charAt(z - 1) == ' ') z--; if (a > 0 || z < s.length()) return s.substring(0, a) + find(s.substring(a, z), depth + 1) + s.substring(z);
        if (!s.endsWith(".")) { x = exact.get(s + "."); if (x == null) x = rule(s + ".", depth, 14, 99999); if (x != null && x.endsWith(".")) return x.substring(0, x.length() - 1); }
        if (s.endsWith(".") && s.length() > 1) { String w = s.substring(0, s.length() - 1); x = exact.get(w); if (x == null) x = rule(w, depth, 14, 99999); if (x != null) return x + "."; }
        x = rule(s, depth, 0, 14); if (x != null) return x; for (String c : CUTS) { i = s.indexOf(c); if (i > 0 && i + c.length() < s.length()) return find(s.substring(0, i), depth + 1) + (c.equals(" : ") ? ": " : c) + find(s.substring(i + c.length()), depth + 1); }
        if (s.endsWith(".") && s.length() > 1) return find(s.substring(0, s.length() - 1), depth + 1) + "."; if (watch) missed.add(s); return s;
    }
    /** 3,69 devient 3.69 et « 65 % » devient 65%. */
    private static String number(String s) { return s.replaceAll("(\\d),(\\d)", "$1.$2").replace(" %", "%"); }
}
