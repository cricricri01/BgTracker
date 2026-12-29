package fr.perso.bgtracker;

import android.content.*;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.regex.*;
import org.json.*;

/** Regarde sur GitHub si une version plus recente est publiee. Sur demande, telecharge le fichier, controle son empreinte et ouvre l'installateur du systeme. */
class Update {
    static final String VERSION = "1.45", REPO = "cricricri01/BgTracker", PAGE = "https://github.com/" + REPO + "/releases/";
    static volatile String version = "", url = "", notes = "", digest = "", state = ""; private static volatile long size; private static volatile boolean busy, failed; private static volatile String seen = ""; private static volatile boolean asking; private static final java.util.Map<Context, TextView> LINES = new java.util.WeakHashMap<Context, TextView>(); private static long last;

    static int[] parts(String v) { Matcher m = Pattern.compile("^v?(\\d{1,4})\\.(\\d{1,4})(?:\\.(\\d{1,4}))?$").matcher(v); return m.find() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3) == null ? 0 : Integer.parseInt(m.group(3))} : null; }
    static boolean newer(String a, String b) { int[] x = parts(a), y = parts(b); if (x == null || y == null) return false; for (int i = 0; i < 3; i++) if (x[i] != y[i]) return x[i] > y[i]; return false; }
    /** Rend {version, adresse, notes, empreinte SHA-256, taille}, ou null s'il n'y a rien de plus recent pour cet appareil. N'accepte que des fichiers de notre depot. */
    static String[] read(String json, String now, String ext) throws JSONException {
        JSONObject o = new JSONObject(json); String v = o.optString("tag_name"); if (o.optBoolean("draft") || o.optBoolean("prerelease") || !newer(v, now)) return null;
        JSONArray a = o.optJSONArray("assets"); for (int i = 0; a != null && i < a.length(); i++) { JSONObject f = a.getJSONObject(i); String u = f.optString("browser_download_url"), h = f.optString("digest"); if (u.toLowerCase(java.util.Locale.ROOT).startsWith((PAGE + "download/").toLowerCase(java.util.Locale.ROOT)) && u.endsWith(ext)) { String n = o.isNull("body") ? "" : o.optString("body").trim(); return new String[]{v.replaceFirst("^v", ""), u, n.length() > 400 ? n.substring(0, 400) + "…" : n, h.startsWith("sha256:") ? h.substring(7) : "", "" + f.optLong("size")}; } }
        return null;
    }
    /** Une fois par heure au plus. Sans reseau ou sans version publiee : silence. */
    static void check(Runnable found) { if (url.length() == 0) check(found, false); }
    /** force : demande par le joueur, on repond toujours quelque chose. */
    static void check(final Runnable found, final boolean force) {
        synchronized (Update.class) { long t = System.currentTimeMillis(); if (busy || asking || !force && t - last < 3600000L) return; last = t; asking = true; } if (force) found.run();
        new Thread("mise a jour") { @Override public void run() { try {
            InputStream in = Stats.open(System.getProperty("bg.update", "https://api.github.com/repos/" + REPO + "/releases/latest")); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] k = new byte[8192]; int n; try { while ((n = in.read(k)) > 0 && b.size() < 1000000) b.write(k, 0, n); } finally { in.close(); }
            String[] r = read(b.toString("UTF-8"), VERSION, Ui.WIN ? ".exe" : Ui.MAC ? ".pkg" : ".apk"); if (r == null) { url = ""; state = ""; seen = "Tu as la dernière version."; return; } seen = ""; if (!r[1].equals(url)) { state = ""; failed = false; } version = r[0]; notes = r[2]; digest = r[3]; size = Long.parseLong(r[4]); url = r[1];
        } catch (Throwable t) { synchronized (Update.class) { last = 0; } seen = (t.getMessage() + "").contains("HTTP 403") ? "Trop de vérifications. Réessaie dans une heure." : "Vérification impossible. Regarde ta connexion."; } finally { asking = false; Ui.MAIN.post(found); } } }.start();
    }
    static File file(Context c) { return new File(new File(c.getCacheDir(), "maj"), Ui.WIN ? "BGTracker-Windows.exe" : Ui.MAC ? "BGTracker-Mac.pkg" : "BGTracker.apk"); }
    /** L'installateur vient d'etre ouvert. */
    static boolean ready() { return !busy && !failed && state.length() > 0; }
    /** Change quand l'affichage doit etre refait ; la progression, elle, est ecrite directement. */
    static String stamp() { return url + asking + busy + failed + seen + (busy ? "" : state); }
    static String answer() { return asking ? "Vérification…" : seen; }
    static boolean asking() { return asking; }
    /** Telecharge vers f ; echoue si la taille ou l'empreinte annoncee par GitHub ne correspond pas. */
    static void fetch(InputStream in, File f, long size, String digest) throws Exception {
        f.getParentFile().mkdirs(); File t = new File(f.getPath() + ".part"); MessageDigest m = MessageDigest.getInstance("SHA-256"); long n = 0, shown = 0;
        try { OutputStream out = new FileOutputStream(t); try { byte[] k = new byte[65536]; int r; while ((r = in.read(k)) > 0) { out.write(k, 0, r); m.update(k, 0, r); n += r; if (n > size) break; long now = System.currentTimeMillis(); if (now - shown > 300) { shown = now; say("Téléchargement : " + n * 100 / Math.max(1, size) + " %"); } } } finally { out.close(); } } finally { in.close(); }
        StringBuilder h = new StringBuilder(); for (byte x : m.digest()) h.append(String.format("%02x", x)); if (n != size || digest.length() != 64 || !h.toString().equalsIgnoreCase(digest)) { t.delete(); throw new IOException("fichier incomplet ou modifié"); }
        f.delete(); if (!t.renameTo(f)) throw new IOException("espace insuffisant ?");
    }
    private static void say(final String s) { state = s; Ui.MAIN.post(new Runnable() { public void run() { for (TextView t : LINES.values()) t.setText(s); } }); }
    private static void start(final Context c, final Runnable draw) {
        if (busy) return; busy = true; failed = false; state = "Téléchargement…"; draw.run(); final Context app = c.getApplicationContext();
        new Thread("telechargement") { @Override public void run() { String e = null; try { File f = file(app); if (f.exists() && f.length() == size) fetch(new FileInputStream(f), new File(f.getPath() + ".ok"), size, digest); else fetch(Stats.open(url), f, size, digest); } catch (Throwable t) { file(app).delete(); e = t.getMessage() == null ? "" + t : t.getMessage(); } new File(file(app).getPath() + ".ok").delete(); final String err = e;
            Ui.MAIN.post(new Runnable() { public void run() { busy = false; failed = err != null; state = failed ? "Échec du téléchargement (" + err + ")." : Ui.MAC ? "L'installateur s'ouvre et BG Tracker se ferme. Il se relancera tout seul après l'installation." : "Confirme l'installation à l'écran. " + (OverlayService.instance != null ? "Le tracker redémarrera tout seul. " : "") + "Si Android le demande, autorise BG Tracker à installer des applis, puis reviens ici."; draw.run(); if (!failed) try { ShareProvider.install(c, file(app)); } catch (Throwable t) { failed = true; state = "Installateur impossible à ouvrir."; draw.run(); } } }); } }.start();
    }
    /** Remplit la carte de l'accueil. */
    static void card(final Context c, LinearLayout box, final Runnable draw) {
        box.addView(Ui.text(c, "Tu as la " + VERSION + "." + (notes.length() > 0 ? "\n" + notes : ""), 14, Ui.DIM, false), Ui.row(c, 4)); LINES.remove(c);
        if (state.length() > 0) { TextView t = Ui.text(c, state, 14, failed ? Ui.RED : Ui.GREEN, true); LINES.put(c, t); box.addView(t, Ui.row(c, 8)); } if (busy) return;
        box.addView(Ui.button(c, failed ? "Réessayer" : state.length() > 0 ? "Relancer l'installation" : "Mettre à jour", new View.OnClickListener() { public void onClick(View v) { start(c, draw); } }, true), Ui.row(c, 10));
        if (failed) box.addView(Ui.button(c, "Télécharger avec le navigateur", new View.OnClickListener() { public void onClick(View v) { try { c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Throwable t) { state = "Impossible d'ouvrir le navigateur."; draw.run(); } } }, false), Ui.row(c, 8));
    }
}
