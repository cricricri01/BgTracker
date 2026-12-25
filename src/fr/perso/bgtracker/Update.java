package fr.perso.bgtracker;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.regex.*;
import org.json.*;

/** Regarde sur GitHub si une version plus recente est publiee. Ne telecharge et n'installe rien tout seul. */
class Update {
    static final String VERSION = "1.28", REPO = "cricricri01/BgTracker", PAGE = "https://github.com/" + REPO + "/releases/";
    static volatile String version = "", url = "", notes = ""; private static long last;

    static int[] parts(String v) { Matcher m = Pattern.compile("^v?(\\d{1,4})\\.(\\d{1,4})(?:\\.(\\d{1,4}))?$").matcher(v); return m.find() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3) == null ? 0 : Integer.parseInt(m.group(3))} : null; }
    static boolean newer(String a, String b) { int[] x = parts(a), y = parts(b); if (x == null || y == null) return false; for (int i = 0; i < 3; i++) if (x[i] != y[i]) return x[i] > y[i]; return false; }
    /** Rend {version, adresse, notes}, ou null s'il n'y a rien de plus recent pour cet appareil. N'accepte que des fichiers de notre depot. */
    static String[] read(String json, String now, String ext) throws JSONException {
        JSONObject o = new JSONObject(json); String v = o.optString("tag_name"); if (o.optBoolean("draft") || o.optBoolean("prerelease") || !newer(v, now)) return null;
        JSONArray a = o.optJSONArray("assets"); for (int i = 0; a != null && i < a.length(); i++) { String u = a.getJSONObject(i).optString("browser_download_url"); if (u.toLowerCase(java.util.Locale.ROOT).startsWith((PAGE + "download/").toLowerCase(java.util.Locale.ROOT)) && u.endsWith(ext)) { String n = o.isNull("body") ? "" : o.optString("body").trim(); return new String[]{v.replaceFirst("^v", ""), u, n.length() > 400 ? n.substring(0, 400) + "…" : n}; } }
        return null;
    }
    /** Une fois par heure au plus. Sans reseau ou sans version publiee : silence. */
    static void check(final Runnable found) {
        synchronized (Update.class) { long t = System.currentTimeMillis(); if (t - last < 3600000L) return; last = t; }
        new Thread("mise a jour") { @Override public void run() { try {
            InputStream in = Stats.open(System.getProperty("bg.update", "https://api.github.com/repos/" + REPO + "/releases/latest")); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] k = new byte[8192]; int n; try { while ((n = in.read(k)) > 0 && b.size() < 1000000) b.write(k, 0, n); } finally { in.close(); }
            String[] r = read(b.toString("UTF-8"), VERSION, Ui.MAC ? ".pkg" : ".apk"); if (r == null) return; version = r[0]; url = r[1]; notes = r[2]; Ui.MAIN.post(found);
        } catch (Throwable ignored) { synchronized (Update.class) { last = 0; } } } }.start();
    }
    static void open(Context c) { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
}
