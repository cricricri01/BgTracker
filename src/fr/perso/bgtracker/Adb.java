package fr.perso.bgtracker;

import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.security.cert.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import javax.net.ssl.*;
import io.github.muntashirakon.crypto.spake2.*;

/** Connexion au debogage sans fil de cette tablette, sans Shizuku. Java pur : teste hors Android avec l'outil adb officiel. */
class Adb {
    /** Cle propre a BG Tracker, gardee dans son dossier prive. */
    static class Key {
        final PrivateKey priv; final RSAPublicKey pub; final byte[] cert;
        Key(File dir) throws IOException, GeneralSecurityException {
            File k = new File(dir, "adbkey"), c = new File(dir, "adbcert"); if (!k.exists() || !c.exists()) { KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048); KeyPair p = g.generateKeyPair(); write(k, p.getPrivate().getEncoded()); write(c, selfSigned(p)); }
            priv = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(read(k))); cert = read(c); pub = (RSAPublicKey) x509().getPublicKey();
        }
        X509Certificate x509() throws GeneralSecurityException { return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(cert)); }
        /** Format de cle publique d'adb : tailles, n0inv, module et R2 en petit-boutiste. */
        byte[] line(String name) throws IOException {
            BigInteger n = pub.getModulus(), r32 = BigInteger.ONE.shiftLeft(32); ByteBuffer b = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN); b.putInt(64); b.putInt(r32.subtract(n.mod(r32).modInverse(r32)).intValue()); b.put(little(n)); b.put(little(BigInteger.ONE.shiftLeft(4096).mod(n))); b.putInt(pub.getPublicExponent().intValue());
            return (base64(b.array()) + " " + name + "\0").getBytes("UTF-8");
        }
        private static byte[] little(BigInteger v) { byte[] b = v.toByteArray(), r = new byte[256]; for (int i = 0; i < Math.min(256, b.length); i++) r[i] = b[b.length - 1 - i]; return r; }
    }
    static String base64(byte[] d) { String a = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"; StringBuilder s = new StringBuilder(); for (int i = 0; i < d.length; i += 3) { int n = Math.min(3, d.length - i), v = (d[i] & 255) << 16 | (n > 1 ? (d[i + 1] & 255) << 8 : 0) | (n > 2 ? d[i + 2] & 255 : 0); for (int k = 0; k < 4; k++) s.append(k <= n ? a.charAt(v >> 18 - 6 * k & 63) : '='); } return s.toString(); }
    private static byte[] read(File f) throws IOException { byte[] b = new byte[(int) f.length()]; DataInputStream i = new DataInputStream(new FileInputStream(f)); try { i.readFully(b); } finally { i.close(); } return b; }
    private static void write(File f, byte[] b) throws IOException { FileOutputStream o = new FileOutputStream(f); try { o.write(b); } finally { o.close(); } }

    // ---- certificat auto-signe, en DER
    private static byte[] der(int tag, byte[]... p) { byte[] d = Tls13.cat(p); int n = d.length; byte[] h = n < 128 ? new byte[]{(byte) tag, (byte) n} : n < 256 ? new byte[]{(byte) tag, (byte) 0x81, (byte) n} : new byte[]{(byte) tag, (byte) 0x82, (byte) (n >> 8), (byte) n}; return Tls13.cat(h, d); }
    static byte[] selfSigned(KeyPair p) throws IOException, GeneralSecurityException {
        byte[] alg = der(0x30, new byte[]{6, 9, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 1, 1, 11, 5, 0}), name = der(0x30, der(0x31, der(0x30, new byte[]{6, 3, 0x55, 4, 3}, der(0x0c, "BGTracker".getBytes("UTF-8"))))), when = der(0x30, der(0x17, "240101000000Z".getBytes("US-ASCII")), der(0x17, "491231235959Z".getBytes("US-ASCII")));
        byte[] tbs = der(0x30, new byte[]{(byte) 0xa0, 3, 2, 1, 2, 2, 1, 1}, alg, name, when, name, p.getPublic().getEncoded()); Signature s = Signature.getInstance("SHA256withRSA"); s.initSign(p.getPrivate()); s.update(tbs); return der(0x30, tbs, alg, der(3, new byte[]{0}, s.sign()));
    }

    // ---- appairage avec le code a 6 chiffres
    static class BadCode extends IOException { BadCode() { super("code refusé"); } }
    static void pair(String host, int port, String code, Key key, String name) throws IOException, GeneralSecurityException {
        Socket s = new Socket(); s.connect(new InetSocketAddress(host, port), 5000); s.setSoTimeout(10000); s.setTcpNoDelay(true);
        try {
            Tls13 t = new Tls13(s, key.priv, key.cert); byte[] c = "adb pair client\0".getBytes("UTF-8"), v = "adb pair server\0".getBytes("UTF-8"); Spake2Context x = new Spake2Context(Spake2Role.Alice, c, v); byte[] mine = x.generateMessage(Tls13.cat(code.getBytes("UTF-8"), t.export("adb-label\0".getBytes("UTF-8"), 64)));
            packet(t, 0, mine); byte[] k; try { k = secret(x.processMessage(packet(t, 0))); } catch (IllegalArgumentException e) { throw new IOException("appairage : réponse invalide"); }
            byte[] info = new byte[8192], line = key.line(name); System.arraycopy(line, 0, info, 1, line.length); packet(t, 1, seal(1, k, info)); byte[] r; try { r = packet(t, 1); } catch (EOFException e) { throw new BadCode(); } catch (SocketException e) { throw new BadCode(); }
            try { seal(2, k, r); } catch (GeneralSecurityException e) { throw new BadCode(); }
        } finally { s.close(); }
    }
    static byte[] secret(byte[] shared) throws IOException, GeneralSecurityException { return Tls13.expand(Tls13.hmac(new byte[32], shared), "adb pairing_auth aes-128-gcm key".getBytes("UTF-8"), 16); }
    static byte[] seal(int mode, byte[] k, byte[] d) throws GeneralSecurityException { Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(mode, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, new byte[12])); return c.doFinal(d); } // un seul message par sens : compteur 0
    private static void packet(Tls13 t, int type, byte[] d) throws IOException, GeneralSecurityException { t.send(Tls13.cat(ByteBuffer.allocate(6).put((byte) 1).put((byte) type).putInt(d.length).array(), d)); }
    private static byte[] packet(Tls13 t, int type) throws IOException, GeneralSecurityException { ByteBuffer h = ByteBuffer.wrap(t.receive(6)); if (h.get() != 1 || h.get() != type) throw new IOException("appairage : message inattendu"); int n = h.getInt(); if (n <= 0 || n > 16384) throw new IOException("appairage : taille invalide"); return t.receive(n); }

    // ---- connexion et commandes
    private static final int CNXN = 0x4e584e43, OPEN = 0x4e45504f, OKAY = 0x59414b4f, CLSE = 0x45534c43, WRTE = 0x45545257, STLS = 0x534c5453, AUTH = 0x48545541, MAX = 256 * 1024;
    static class Refused extends IOException { Refused(String m) { super(m); } }
    static class Link implements Closeable {
        private Socket s; private DataInputStream in; private OutputStream out; private final Map<Integer, Stream> streams = new ConcurrentHashMap<Integer, Stream>(); private int ids; volatile boolean alive; volatile String error = "";
        Link(String host, int port, final Key key) throws IOException, GeneralSecurityException {
            s = new Socket(); s.connect(new InetSocketAddress(host, port), 5000); s.setSoTimeout(10000); s.setTcpNoDelay(true);
            try {
                in = new DataInputStream(s.getInputStream()); out = s.getOutputStream(); send(CNXN, 0x01000001, MAX, "host::\0".getBytes("UTF-8")); int[] h = new int[6]; body(h); if (h[0] == AUTH) throw new Refused("ce port n'est pas celui du débogage sans fil"); if (h[0] != STLS) throw new IOException("réponse inattendue"); send(STLS, 0x01000000, 0, new byte[0]);
                SSLContext c = SSLContext.getInstance("TLSv1.3"); c.init(new KeyManager[]{keys(key)}, new TrustManager[]{any()}, new SecureRandom()); SSLSocket t = (SSLSocket) c.getSocketFactory().createSocket(s, host, port, true); t.setUseClientMode(true); t.setEnabledProtocols(new String[]{"TLSv1.3"});
                try { t.startHandshake(); s = t; in = new DataInputStream(new BufferedInputStream(t.getInputStream(), 65536)); out = t.getOutputStream(); body(h); } catch (SSLException e) { throw new Refused("association perdue"); } catch (EOFException e) { throw new Refused("association perdue"); } catch (SocketException e) { throw new Refused("association perdue"); }
                if (h[0] != CNXN) throw new IOException("connexion refusée"); s.setSoTimeout(0); alive = true;
            } catch (IOException e) { s.close(); throw e; } catch (GeneralSecurityException e) { s.close(); throw e; }
            Thread r = new Thread("adb") { @Override public void run() { loop(); } }; r.setDaemon(true); r.start();
        }
        private void loop() {
            try { int[] h = new int[6]; while (true) { byte[] d = body(h); Stream x = streams.get(h[2]); if (h[0] == OKAY) { if (x != null) { x.remote = h[1]; x.opened.countDown(); } } else if (h[0] == WRTE) { if (x != null) x.data.add(d); else send(CLSE, 0, h[1], new byte[0]); } else if (h[0] == CLSE && x != null) { streams.remove(h[2]); x.end(); } } }
            catch (IOException e) { error = "" + e.getMessage(); } finally { close(); }
        }
        Stream open(String service) throws IOException {
            if (!alive) throw new IOException("connexion fermée"); Stream x; synchronized (this) { x = new Stream(this, ++ids); } streams.put(x.id, x); send(OPEN, x.id, 0, (service + "\0").getBytes("UTF-8"));
            try { if (!x.opened.await(10, TimeUnit.SECONDS) || x.remote == 0) { streams.remove(x.id); throw new IOException("commande refusée"); } } catch (InterruptedException e) { x.close(); throw new InterruptedIOException(); } return x;
        }
        private byte[] body(int[] h) throws IOException { byte[] b = new byte[24]; in.readFully(b); ByteBuffer q = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); for (int i = 0; i < 6; i++) h[i] = q.getInt(); if (h[5] != ~h[0] || h[3] < 0 || h[3] > 1 << 20) throw new IOException("message abîmé"); byte[] d = new byte[h[3]]; in.readFully(d); return d; }
        private synchronized void send(int c, int a, int b, byte[] d) throws IOException { int sum = 0; for (byte x : d) sum += x & 255; ByteBuffer q = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN); q.putInt(c).putInt(a).putInt(b).putInt(d.length).putInt(sum).putInt(~c).put(d); out.write(q.array()); out.flush(); }
        public void close() { alive = false; try { s.close(); } catch (IOException ignored) { } for (Stream x : streams.values()) x.end(); streams.clear(); }
    }
    /** Sortie d'une commande. Chaque bloc n'est accuse qu'une fois lu : la tablette ralentit si on ne suit pas. */
    static class Stream extends InputStream {
        private static final byte[] END = new byte[0]; private final Link link; final int id; volatile int remote; final CountDownLatch opened = new CountDownLatch(1); final LinkedBlockingQueue<byte[]> data = new LinkedBlockingQueue<byte[]>(); private byte[] cur = END; private int pos; private boolean done;
        Stream(Link l, int i) { link = l; id = i; } void end() { data.add(END); opened.countDown(); }
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
        @Override public int read(byte[] b, int o, int n) throws IOException {
            if (n == 0) return 0; while (pos == cur.length) { if (done) return -1; try { cur = data.take(); } catch (InterruptedException e) { throw new InterruptedIOException(); } pos = 0; if (cur == END) { done = true; return -1; } if (link.alive) link.send(OKAY, id, remote, new byte[0]); } int k = Math.min(n, cur.length - pos); System.arraycopy(cur, pos, b, o, k); pos += k; return k;
        }
        @Override public int available() { return cur.length - pos; }
        @Override public void close() { if (link.streams.remove(id) != null) { try { link.send(CLSE, id, remote, new byte[0]); } catch (IOException ignored) { } end(); } }
    }
    private static KeyManager keys(final Key k) throws GeneralSecurityException {
        final X509Certificate[] c = {k.x509()}; return new X509ExtendedKeyManager() {
            public String[] getClientAliases(String t, Principal[] i) { return new String[]{"bg"}; } public String chooseClientAlias(String[] t, Principal[] i, Socket s) { for (String x : t) if (x.startsWith("RSA")) return "bg"; return null; } public String chooseEngineClientAlias(String[] t, Principal[] i, SSLEngine e) { return chooseClientAlias(t, i, null); } public String[] getServerAliases(String t, Principal[] i) { return null; } public String chooseServerAlias(String t, Principal[] i, Socket s) { return null; }
            public X509Certificate[] getCertificateChain(String a) { return c; } public PrivateKey getPrivateKey(String a) { return k.priv; }
        };
    }
    /** Le certificat de la tablette est cree au vol par Android : rien a verifier. Adresse locale uniquement (127.0.0.1). */
    private static TrustManager any() { return new X509TrustManager() { public void checkClientTrusted(X509Certificate[] c, String a) { } public void checkServerTrusted(X509Certificate[] c, String a) { } public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; } }; }
}
