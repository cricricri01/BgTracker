package fr.perso.bgtracker;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

/**
 * Echange des parties entre deux appareils, sans serveur.
 * Premiere fois : cles ephemeres + engagement, et les deux ecrans affichent le meme code a comparer (comme en Bluetooth).
 * Ensuite : un secret garde sur les deux appareils suffit. Tout le contenu est chiffre et authentifie (AES-GCM).
 */
class Sync {
    interface Store { JSONArray history(); Map<String, Integer> index(); JSONObject game(String seed); long time(String seed); int merge(JSONArray history, Map<String, JSONObject> games, Map<String, Long> times); }
    interface Peers { byte[] secret(String id); void add(String id, String name, byte[] secret); }
    interface Ask { boolean same(String code, String name) throws IOException; }
    static class Refused extends IOException { Refused(String s) { super(s); } }
    static class Result { String id = "", name = ""; int got, sent; }
    static final int MAX = 64 << 20, GAMES = 400;

    // ---- choix de la meilleure version d'une partie
    static int rank(JSONObject g) { int n = 0; JSONObject t = g == null ? null : g.optJSONObject("turns"); if (t == null) return 0; for (Iterator<String> i = t.keys(); i.hasNext();) { JSONObject o = t.optJSONObject(i.next()); if (o == null) continue; JSONArray s = o.optJSONArray("steps"); n += 1 + (s == null ? 0 : s.length()); JSONObject f = o.optJSONObject("fight"); if (f != null) n += f.has("won") ? 2 : 1; } return n * 2 + (g.optBoolean("over") ? 1 : 0); }
    static boolean good(String seed) { return seed != null && seed.matches("[0-9A-Za-z-]{1,40}"); }
    /** Union des deux historiques, par partie. L'heure de la premiere action departage les parties d'un meme jour. */
    static JSONArray union(JSONArray mine, JSONArray other, final Map<String, String> first) {
        final Map<String, JSONObject> m = new LinkedHashMap<String, JSONObject>(); final List<String> order = new ArrayList<String>();
        for (JSONArray a : new JSONArray[]{mine, other}) for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); String s = o == null ? null : o.optString("seed"); if (!good(s) || o.optInt("place") < 1 || o.optInt("place") > 8) continue; JSONObject had = m.get(s); if (had == null) { m.put(s, o); order.add(s); } else { JSONObject win = had.optString("review").length() == 0 && o.optString("review").length() > 0 ? o : had, lose = win == o ? had : o; try { win = new JSONObject(win.toString()); keep(win, lose); if (win.optLong("at") == 0 && lose.optLong("at") > 0) win.put("at", lose.optLong("at")); } catch (JSONException e) { win = had; } m.put(s, win); } }
        final Map<String, String> key = new HashMap<String, String>(); for (String s : order) { long at = m.get(s).optLong("at"); if (at > 0) { key.put(s, new java.text.SimpleDateFormat("yyyyMMdd/HH:mm:ss", Locale.FRANCE).format(new Date(at))); continue; } String d = m.get(s).optString("date"); key.put(s, (d.matches("\\d\\d/\\d\\d/\\d{4}") ? d.substring(6) + d.substring(3, 5) + d.substring(0, 2) : "0") + "/" + (first.get(s) == null ? "" : first.get(s))); }
        Collections.sort(order, new Comparator<String>() { public int compare(String a, String b) { return key.get(a).compareTo(key.get(b)); } }); JSONArray r = new JSONArray(); for (String s : order) r.put(m.get(s)); return r;
    }
    /** Garde la cote notee le plus recemment. */
    static void keep(JSONObject to, JSONObject from) throws JSONException { if (from.optLong("mmrAt") <= to.optLong("mmrAt")) return; for (String k : new String[]{"mmr", "mmr0", "mmrAt"}) if (from.has(k)) to.put(k, from.get(k)); }
    static String first(JSONObject g) { JSONObject t = g == null ? null : g.optJSONObject("turns"); if (t == null) return ""; for (int n = 1; n < 6; n++) { JSONObject o = t.optJSONObject("" + n); JSONArray s = o == null ? null : o.optJSONArray("steps"); if (s != null && s.length() > 0) return s.optJSONObject(0).optString("at"); } return ""; }

    // ---- fichier
    static byte[] pack(Store s) throws Exception { JSONObject g = new JSONObject(), t = new JSONObject(); for (String k : s.index().keySet()) { JSONObject x = s.game(k); if (x != null) { g.put(k, x); t.put(k, s.time(k)); } } return zip(new JSONObject().put("app", "bgtracker").put("v", 1).put("history", s.history()).put("games", g).put("times", t).toString()); }
    static int unpack(Store s, InputStream in) throws Exception {
        String x; try { x = unzip(in, 4L * MAX); } catch (ZipException e) { throw new IOException("ce n'est pas un fichier BG Tracker"); } catch (EOFException e) { throw new IOException("fichier incomplet"); } JSONObject o; try { o = new JSONObject(x); } catch (JSONException e) { throw new IOException("fichier abîmé"); } if (!o.optString("app").equals("bgtracker")) throw new IOException("ce n'est pas un fichier BG Tracker"); if (o.optInt("v") != 1) throw new IOException("fichier d'une version plus récente : mets l'appli à jour");
        Map<String, JSONObject> g = new HashMap<String, JSONObject>(); Map<String, Long> t = new HashMap<String, Long>(); Map<String, Integer> mine = s.index(); JSONObject a = o.optJSONObject("games"), b = o.optJSONObject("times"); if (a != null) for (Iterator<String> i = a.keys(); i.hasNext();) { String k = i.next(); JSONObject q = a.optJSONObject(k); if (!good(k) || q == null || mine.containsKey(k) && mine.get(k) >= rank(q)) continue; g.put(k, q); t.put(k, b == null ? 0 : b.optLong(k)); }
        JSONArray h = o.optJSONArray("history"); return s.merge(h == null ? new JSONArray() : h, g, t);
    }
    private static byte[] zip(String s) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); GZIPOutputStream z = new GZIPOutputStream(b); z.write(s.getBytes("UTF-8")); z.close(); return b.toByteArray(); }
    private static String unzip(InputStream in, long max) throws IOException { GZIPInputStream z = new GZIPInputStream(in); ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] q = new byte[16384]; int n; long all = 0; while ((n = z.read(q)) > 0) { if ((all += n) > max) throw new IOException("données trop grosses"); b.write(q, 0, n); } return b.toString("UTF-8"); }

    // ---- canal
    private static byte[] hash(Object... l) throws GeneralSecurityException { MessageDigest d = MessageDigest.getInstance("SHA-256"); for (Object o : l) { byte[] b; try { b = o instanceof byte[] ? (byte[]) o : String.valueOf(o).getBytes("UTF-8"); } catch (UnsupportedEncodingException e) { throw new GeneralSecurityException(e); } d.update(new byte[]{(byte) (b.length >> 24), (byte) (b.length >> 16), (byte) (b.length >> 8), (byte) b.length}); d.update(b); } return d.digest(); }
    private static byte[] random(int n) { byte[] b = new byte[n]; new SecureRandom().nextBytes(b); return b; }
    private static class Wire {
        final DataInputStream in; final DataOutputStream out; SecretKeySpec tx, rx; long nt, nr;
        Wire(Socket s) throws IOException { in = new DataInputStream(new BufferedInputStream(s.getInputStream())); out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream())); }
        void raw(byte[] b) throws IOException { out.writeInt(b.length); out.write(b); out.flush(); }
        byte[] raw(int max) throws IOException { int n = in.readInt(); if (n < 0 || n > max) throw new IOException("message invalide"); byte[] b = new byte[n]; in.readFully(b); return b; }
        void keys(byte[] base, boolean client) throws GeneralSecurityException { byte[] c = hash("client", base), s = hash("server", base); tx = new SecretKeySpec(client ? c : s, "AES"); rx = new SecretKeySpec(client ? s : c, "AES"); }
        private Cipher cipher(int mode, SecretKeySpec k, long n) throws GeneralSecurityException { byte[] iv = new byte[12]; for (int i = 0; i < 8; i++) iv[11 - i] = (byte) (n >> 8 * i); Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(mode, k, new GCMParameterSpec(128, iv)); return c; }
        void send(JSONObject o) throws Exception { raw(cipher(Cipher.ENCRYPT_MODE, tx, nt++).doFinal(zip(o.toString()))); }
        JSONObject read() throws Exception { byte[] b = raw(MAX), p; try { p = cipher(Cipher.DECRYPT_MODE, rx, nr++).doFinal(b); } catch (GeneralSecurityException e) { throw new Refused("l'autre appareil n'est plus associé : refais l'association"); } return new JSONObject(unzip(new ByteArrayInputStream(p), MAX)); }
    }
    /** Une synchronisation complete. client : c'est moi qui ai ouvert la connexion. ask null = pas d'association possible maintenant. */
    static Result talk(Socket s, boolean client, String id, String name, Peers peers, Ask ask, Store st) throws Exception { return talk(new Result(), s, client, id, name, peers, ask, st); }
    /** r est rempli au fur et a mesure : l'appelant sait a qui il parlait meme si l'echange echoue. */
    static Result talk(final Result r, Socket s, boolean client, String id, String name, Peers peers, Ask ask, final Store st) throws Exception {
        s.setSoTimeout(15000); s.setTcpNoDelay(true); final Wire w = new Wire(s); byte[] nonce = random(16); JSONObject me = new JSONObject().put("app", "bgtracker").put("v", 1).put("id", id).put("name", name).put("n", hex(nonce)).put("pair", ask != null);
        byte[] a = me.toString().getBytes("UTF-8"), b; if (client) { w.raw(a); b = w.raw(4096); } else { b = w.raw(4096); w.raw(a); } JSONObject you = new JSONObject(new String(b, "UTF-8")); r.id = you.optString("id"); r.name = clean(you.optString("name"));
        if (!you.optString("app").equals("bgtracker") || !r.id.matches("[0-9a-f]{16}") || r.id.equals(id)) throw new IOException("appareil inconnu"); if (you.optInt("v") != 1) throw new Refused("les deux appareils n'ont pas la même version de BG Tracker");
        byte[] hc = client ? a : b, hs = client ? b : a, secret = peers.secret(r.id); w.raw(new byte[]{(byte) (secret != null ? 1 : 0)}); boolean both = w.raw(1)[0] == 1 && secret != null;
        if (both) w.keys(hash("auto", secret, hc, hs), client);
        else {
            if (ask == null || !you.optBoolean("pair")) throw new Refused("ouvre l'écran Synchroniser sur les deux appareils pour les associer");
            KeyPairGenerator kg = KeyPairGenerator.getInstance("EC"); kg.initialize(new ECGenParameterSpec("secp256r1")); KeyPair kp = kg.generateKeyPair(); byte[] pub = kp.getPublic().getEncoded(), rnd = random(16), op, or;
            if (client) { byte[] commit = w.raw(32); w.raw(pub); w.raw(rnd); op = w.raw(512); or = w.raw(16); if (!MessageDigest.isEqual(commit, hash("commit", op, or))) throw new Refused("vérification échouée"); } else { w.raw(hash("commit", pub, rnd)); op = w.raw(512); or = w.raw(16); w.raw(pub); w.raw(rnd); }
            KeyAgreement ka = KeyAgreement.getInstance("ECDH"); ka.init(kp.getPrivate()); ka.doPhase(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(op)), true); byte[] t = client ? hash(hc, hs, pub, rnd, op, or) : hash(hc, hs, op, or, pub, rnd), base = hash("pair", ka.generateSecret(), t);
            int code = ((t[0] & 127) << 24 | (t[1] & 255) << 16 | (t[2] & 255) << 8 | t[3] & 255) % 1000000; w.keys(base, client); s.setSoTimeout(130000); boolean ok = ask.same(String.format(Locale.US, "%03d %03d", code / 1000, code % 1000), r.name); w.send(new JSONObject().put("ok", ok)); if (!ok) throw new Refused("association annulée"); if (!w.read().optBoolean("ok")) throw new Refused("association annulée sur l'autre appareil"); peers.add(r.id, r.name, hash("long", base));
        }
        s.setSoTimeout(60000); Map<String, Integer> mine = st.index(); JSONObject g = new JSONObject(); for (Map.Entry<String, Integer> e : mine.entrySet()) g.put(e.getKey(), e.getValue());
        w.send(new JSONObject().put("history", st.history()).put("games", g)); JSONObject o = w.read(), og = o.optJSONObject("games"); JSONArray want = new JSONArray(); if (og != null) for (Iterator<String> i = og.keys(); i.hasNext();) { String k = i.next(); if (good(k) && want.length() < GAMES && (!mine.containsKey(k) || og.optInt(k) > mine.get(k))) want.put(k); }
        w.send(new JSONObject().put("want", want)); final JSONArray give = w.read().optJSONArray("want"); final Exception[] bad = new Exception[1];
        Thread up = new Thread("envoi") { @Override public void run() { try { for (int i = 0; give != null && i < give.length(); i++) { String k = give.optString(i); JSONObject x = good(k) ? st.game(k) : null; if (x != null) { w.send(new JSONObject().put("seed", k).put("game", x).put("time", st.time(k))); r.sent++; } } w.send(new JSONObject().put("end", true)); } catch (Exception e) { bad[0] = e; } } }; up.start();
        Set<String> asked = new HashSet<String>(); for (int i = 0; i < want.length(); i++) asked.add(want.optString(i)); Map<String, JSONObject> games = new HashMap<String, JSONObject>(); Map<String, Long> times = new HashMap<String, Long>();
        while (true) { JSONObject x = w.read(); if (x.optBoolean("end")) break; String k = x.optString("seed"); JSONObject q = x.optJSONObject("game"); if (asked.remove(k) && q != null) { games.put(k, q); times.put(k, x.optLong("time")); } }
        up.join(60000); if (bad[0] != null) throw bad[0]; JSONArray h = o.optJSONArray("history"); r.got = st.merge(h == null ? new JSONArray() : h, games, times); w.send(new JSONObject().put("done", true)); w.read(); return r; // les deux ont tout enregistre
    }
    static String clean(String s) { s = s.replaceAll("[\\p{Cntrl}]", " ").trim(); return s.length() == 0 ? "Autre appareil" : s.length() > 40 ? s.substring(0, 40) : s; }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format(Locale.US, "%02x", x)); return s.toString(); }
    static byte[] unhex(String s) { byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }
    static String newId() { return hex(random(8)); }
}
