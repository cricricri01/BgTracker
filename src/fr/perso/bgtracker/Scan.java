package fr.perso.bgtracker;

import java.util.*;
import java.util.regex.*;

/** Balayage du dossier de Hearthstone : quels fichiers existent, et lesquels parlent de cotes ou de pseudos. Lecture seule. Java pur, testable sur PC. */
class Scan {
    interface Source { /** Une ligne par fichier : taille, espace, chemin depuis le dossier du jeu. */ String files() throws Exception; void read(String path, Lines to) throws Exception; }
    interface Lines { /** Faux pour arreter la lecture. */ boolean line(String l); }
    static class Report { String text = "", summary = ""; }
    private static class Log { int lines, hits; boolean rating; final List<String> first = new ArrayList<String>(), found = new ArrayList<String>(); final Set<String> kinds = new HashSet<String>(); }

    private static final Pattern RATING = Pattern.compile("(?i)(?<![a-z])(mmr|(?:[a-z]+_|bacon|player|current|new|old|season|battlegrounds)?rating|leaderboard|medal)(?![a-z])"), WHO = Pattern.compile("(?i)battle_?tag|player_?name|opponent|nickname"), KIND = Pattern.compile("[0-9]+");
    private static final Pattern NAME = Pattern.compile("(?i)((?:battle_?tag|(?:player|opponent|account|user|display|full|first|last)_?(?:name|id)?|nickname|login|email|address|(?<![a-z])name)\"?\\s*[=:]\\s*\"?)([^\\s,;\"\\]})]+)"), SECRET = Pattern.compile("(?i)((?:token|secret|password|auth[a-z]*|session[a-z]*|cookie|ticket|key)\"?\\s*[=:]\\s*\"?)([^\\s,;\"\\]})]+)");
    /** Masque pseudos, identifiants, jetons, adresses et longs numeros : le rapport doit pouvoir etre partage. */
    static String mask(String l) {
        l = SECRET.matcher(l).replaceAll("$1<secret>"); Matcher m = NAME.matcher(l); StringBuffer b = new StringBuffer(); while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(m.group(1) + "<" + m.group(2).length() + " car.>")); m.appendTail(b); l = b.toString();
        l = l.replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "<mail>").replaceAll("[\\p{L}\\p{N}]{2,}#[0-9]{3,}", "<pseudo>").replaceAll("\\b[0-9]{1,3}(\\.[0-9]{1,3}){3}\\b", "<ip>").replaceAll("[A-Za-z0-9+/_=-]{24,}", "<long>").replaceAll("[0-9]{8,}", "<numero>");
        return l.length() > 220 ? l.substring(0, 220) + "…" : l;
    }
    /** Un chemin garde ses noms de fichiers : seuls les longs numeros et les adresses en sortent. */
    static String path(String p) { return p.replaceAll("[^/@ ]+@[^/ ]+", "<mail>").replaceAll("[\\p{L}\\p{N}]{2,}#[0-9]{3,}", "<pseudo>").replaceAll("[0-9]{8,}", "<numero>").replaceAll("[0-9a-fA-F]{24,}", "<long>"); }
    private static String size(long n) { return n >= 1048576 ? n / 1048576 + " Mo" : n >= 1024 ? n / 1024 + " Ko" : n + " o"; }

    static boolean rated(String l) { return RATING.matcher(l).find(); }
    static Report run(Source s) throws Exception {
        final TreeMap<String, Long> all = new TreeMap<String, Long>(); for (String l : s.files().split("\n")) { int i = l.indexOf(' '); if (i <= 0) continue; try { String p = l.substring(i + 1).trim(); all.put(p.startsWith("./") ? p.substring(2) : p, Long.parseLong(l.substring(0, i))); } catch (NumberFormatException ignored) { } }
        Report r = new Report(); if (all.isEmpty()) { r.summary = "Aucun fichier trouvé. Lance Hearthstone une fois, puis réessaie."; return r; }
        TreeMap<String, long[]> dirs = new TreeMap<String, long[]>(); TreeSet<String> days = new TreeSet<String>(); for (Map.Entry<String, Long> e : all.entrySet()) { String p = e.getKey(); int i = p.indexOf('/'); String d = i < 0 ? "." : p.substring(0, i); long[] n = dirs.get(d); if (n == null) dirs.put(d, n = new long[2]); n[0]++; n[1] += e.getValue(); if (p.startsWith("Logs/") && p.indexOf('/', 5) > 0) days.add(p.substring(5, p.indexOf('/', 5))); }
        while (days.size() > 2) days.remove(days.first());
        StringBuilder b = new StringBuilder("Rapport de balayage BG Tracker " + Update.VERSION + "\nPseudos, identifiants et longs numéros sont masqués.\n\nDOSSIERS\n"); for (Map.Entry<String, long[]> e : dirs.entrySet()) b.append(path(e.getKey())).append(" : ").append(e.getValue()[0]).append(" fichiers, ").append(size(e.getValue()[1])).append('\n');
        b.append("\nFICHIERS LISIBLES\n"); int shown = 0; for (Map.Entry<String, Long> e : all.entrySet()) if (e.getKey().matches("(?i).*\\.(log|txt|json|config|cfg|ini|xml|dat|db|csv)") && shown++ < 150) b.append(size(e.getValue())).append("  ").append(path(e.getKey())).append('\n');
        int logs = 0; TreeSet<String> rated = new TreeSet<String>(), named = new TreeSet<String>(); b.append("\nCONTENU DES JOURNAUX (2 dernières sessions)\n");
        for (String p : all.keySet()) {
            if (!p.startsWith("Logs/") || !p.toLowerCase(Locale.ROOT).endsWith(".log")) continue; int i = p.indexOf('/', 5); if (i > 0 && !days.contains(p.substring(5, i))) continue; final boolean power = p.endsWith("/Power.log") || p.equals("Logs/Power.log"); final Log g = new Log(); logs++; final Set<String> players = new HashSet<String>();
            try { s.read(p, new Lines() { public boolean line(String l) {
                g.lines++; if (power) { int k = l.indexOf("PlayerName="); if (k > 0) players.add(l.substring(k + 11).trim()); return g.lines < 3000000; } if (g.first.size() < 3 && l.trim().length() > 0) g.first.add(mask(l));
                boolean a = RATING.matcher(l).find(), w = WHO.matcher(l).find(); if (a || w) { g.hits++; if (a) g.rating = true; String m = mask(l); if (g.found.size() < 12 && g.kinds.add(KIND.matcher(m).replaceAll("0"))) g.found.add(m); } return g.lines < 400000; } }); } catch (Throwable t) { b.append("\n## ").append(path(p)).append(" : illisible, ").append(mask("" + t)).append('\n'); continue; }
            b.append("\n## ").append(path(p)).append(" : ").append(g.lines).append(" lignes, ").append(power ? players.size() + " noms de joueurs" : g.hits + " lignes utiles").append('\n'); for (String l : g.first) b.append("  ").append(l).append('\n'); if (!g.found.isEmpty()) b.append("  -- cotes ou pseudos\n"); for (String l : g.found) b.append("  > ").append(l).append('\n');
            String name = p.substring(p.lastIndexOf('/') + 1); if (g.rating) rated.add(name); if (g.hits > 0) named.add(name);
        }
        r.text = b.toString(); r.summary = all.size() + " fichiers, " + logs + " journaux lus. " + (rated.isEmpty() ? named.isEmpty() ? "Rien sur les cotes ni les pseudos." : "Peut-être des pseudos : " + Engine.join(new ArrayList<String>(named), ", ") + "." : "Peut-être des cotes : " + Engine.join(new ArrayList<String>(rated), ", ") + "."); return r;
    }
}
