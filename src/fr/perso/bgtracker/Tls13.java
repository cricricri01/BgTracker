package fr.perso.bgtracker;

import java.io.*;
import java.math.BigInteger;
import java.net.Socket;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/**
 * Client TLS 1.3 minimal (P-256, AES-128-GCM, SHA-256), uniquement pour l'appairage du debogage sans fil :
 * il faut la "cle exportee" de la session, qu'Android ne donne pas aux applis. Le certificat du serveur n'est pas
 * verifie ici : c'est l'echange SPAKE2 avec le code a 6 chiffres, lie a cette cle, qui authentifie la tablette.
 */
class Tls13 implements Closeable {
    private final Socket s; private final DataInputStream in; private final OutputStream out; private final ByteArrayOutputStream log = new ByteArrayOutputStream();
    private byte[] rk, ri, wk, wi, exporter; private long rn, wn; private ByteArrayOutputStream hs = new ByteArrayOutputStream(); private byte[] app = new byte[0]; private int pos;

    Tls13(Socket socket, PrivateKey key, byte[] cert) throws IOException, GeneralSecurityException {
        s = socket; in = new DataInputStream(new BufferedInputStream(s.getInputStream())); out = s.getOutputStream();
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC"); g.initialize(new ECGenParameterSpec("secp256r1")); KeyPair kp = g.generateKeyPair(); byte[] rnd = new byte[32]; new SecureRandom().nextBytes(rnd); ECPublicKey pub = (ECPublicKey) kp.getPublic(); byte[] point = cat(new byte[]{4}, fix(pub.getW().getAffineX()), fix(pub.getW().getAffineY()));
        byte[] ext = cat(ext(43, new byte[]{2, 3, 4}), ext(10, new byte[]{0, 2, 0, 0x17}), ext(13, new byte[]{0, 12, 8, 4, 4, 3, 8, 5, 8, 6, 5, 3, 4, 1}), ext(51, vec2(cat(new byte[]{0, 0x17}, vec2(point)))));
        byte[] hello = msg(1, cat(new byte[]{3, 3}, rnd, new byte[]{0, 0, 2, 0x13, 1, 1, 0}, vec2(ext))); log.write(hello); record(22, hello);
        byte[] sh = next(2); byte[] peer = share(sh); log.write(sh);
        KeyFactory f = KeyFactory.getInstance("EC"); ECPoint w = new ECPoint(new BigInteger(1, Arrays.copyOfRange(peer, 1, 33)), new BigInteger(1, Arrays.copyOfRange(peer, 33, 65))); KeyAgreement ka = KeyAgreement.getInstance("ECDH"); ka.init(kp.getPrivate()); ka.doPhase(f.generatePublic(new ECPublicKeySpec(w, pub.getParams())), true);
        byte[] z = new byte[32], none = sha(new byte[0]), h = hash(); byte[] early = hmac(z, z), hk = hmac(label(early, "derived", none, 32), ka.generateSecret()), cs = label(hk, "c hs traffic", h, 32), ss = label(hk, "s hs traffic", h, 32), master = hmac(label(hk, "derived", none, 32), z); read(ss);
        byte[] ctx = null; while (true) { byte[] m = next(-1); if (m[0] == 20) { if (!MessageDigest.isEqual(Arrays.copyOfRange(m, 4, m.length), hmac(label(ss, "finished", new byte[0], 32), hash()))) throw new IOException("TLS : fin invalide"); log.write(m); break; } if (m[0] == 13) ctx = Arrays.copyOfRange(m, 5, 5 + (m[4] & 255)); log.write(m); }
        byte[] done = hash(); exporter = label(master, "exp master", done, 32); byte[] ca = label(master, "c ap traffic", done, 32), sa = label(master, "s ap traffic", done, 32); write(cs);
        if (ctx != null) {
            byte[] c = msg(11, cat(new byte[]{(byte) ctx.length}, ctx, vec3(cat(vec3(cert), new byte[]{0, 0})))); log.write(c); record(22, c); byte[] pad = new byte[64]; Arrays.fill(pad, (byte) 32);
            byte[] v = msg(15, cat(new byte[]{8, 4}, vec2(pss(key, cat(pad, "TLS 1.3, client CertificateVerify".getBytes("US-ASCII"), new byte[]{0}, hash()))))); log.write(v); record(22, v);
        }
        record(22, msg(20, hmac(label(cs, "finished", new byte[0], 32), hash()))); write(ca); read(sa); hs = new ByteArrayOutputStream();
    }
    private static byte[] pss(PrivateKey k, byte[] d) throws GeneralSecurityException {
        Signature g; try { g = Signature.getInstance("SHA256withRSA/PSS"); } /* Android : deja bien regle */ catch (NoSuchAlgorithmException e) { g = Signature.getInstance("RSASSA-PSS"); g.setParameter(new PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1)); } g.initSign(k); g.update(d); return g.sign();
    }
    byte[] export(byte[] label, int n) throws GeneralSecurityException { return label(label(exporter, label, sha(new byte[0]), 32), "exporter", sha(new byte[0]), n); }

    // ---- donnees
    void send(byte[] d) throws IOException, GeneralSecurityException { for (int i = 0; i < d.length; i += 16000) record(23, Arrays.copyOfRange(d, i, Math.min(d.length, i + 16000))); }
    byte[] receive(int n) throws IOException, GeneralSecurityException {
        byte[] r = new byte[n]; int k = 0; while (k < n) { if (pos == app.length) { byte[][] t = new byte[1][]; int ty = open(t); if (ty == 23) { app = t[0]; pos = 0; } continue; } int c = Math.min(n - k, app.length - pos); System.arraycopy(app, pos, r, k, c); k += c; pos += c; } return r;
    }
    public void close() throws IOException { s.close(); }

    // ---- enregistrements
    private void record(int type, byte[] d) throws IOException, GeneralSecurityException {
        if (wk != null) { byte[] p = cat(d, new byte[]{(byte) type}); byte[] h = {23, 3, 3, (byte) (p.length + 16 >> 8), (byte) (p.length + 16)}; d = gcm(1, wk, wi, wn++, h, p); out.write(cat(h, d)); } else out.write(cat(new byte[]{(byte) type, 3, 3, (byte) (d.length >> 8), (byte) d.length}, d)); out.flush();
    }
    private int open(byte[][] to) throws IOException, GeneralSecurityException {
        while (true) {
            byte[] h = new byte[5]; in.readFully(h); byte[] d = new byte[(h[3] & 255) << 8 | h[4] & 255]; in.readFully(d); int t = h[0]; if (t == 20) continue;
            if (rk != null && t == 23) { d = gcm(2, rk, ri, rn++, h, d); int n = d.length - 1; while (n >= 0 && d[n] == 0) n--; if (n < 0) throw new IOException("TLS : message vide"); t = d[n]; d = Arrays.copyOf(d, n); }
            if (t == 21) throw new IOException("TLS : refusé par la tablette (alerte " + (d.length > 1 ? d[1] & 255 : -1) + ")"); to[0] = d; return t;
        }
    }
    private byte[] next(int want) throws IOException, GeneralSecurityException {
        while (true) {
            byte[] b = hs.toByteArray(); if (b.length >= 4) { int n = 4 + ((b[1] & 255) << 16 | (b[2] & 255) << 8 | b[3] & 255); if (b.length >= n) { hs = new ByteArrayOutputStream(); hs.write(b, n, b.length - n); if (want >= 0 && b[0] != want) throw new IOException("TLS : message inattendu " + b[0]); return Arrays.copyOf(b, n); } }
            byte[][] t = new byte[1][]; if (open(t) != 22) throw new IOException("TLS : poignée de main interrompue"); hs.write(t[0]);
        }
    }
    private static byte[] share(byte[] m) throws IOException {
        int p = 4 + 2 + 32; p += 1 + (m[p] & 255); if (m[p] != 0x13 || m[p + 1] != 1) throw new IOException("TLS : chiffrement non géré"); p += 3; int end = p + 2 + u2(m, p); p += 2;
        while (p < end) { int t = u2(m, p), n = u2(m, p + 2); p += 4; if (t == 51 && n >= 69 && u2(m, p) == 0x17) return Arrays.copyOfRange(m, p + 4, p + 69); p += n; } throw new IOException("TLS : clé de la tablette absente");
    }
    private void read(byte[] sec) throws GeneralSecurityException { rk = label(sec, "key", new byte[0], 16); ri = label(sec, "iv", new byte[0], 12); rn = 0; }
    private void write(byte[] sec) throws GeneralSecurityException { wk = label(sec, "key", new byte[0], 16); wi = label(sec, "iv", new byte[0], 12); wn = 0; }
    private static byte[] gcm(int mode, byte[] k, byte[] iv, long n, byte[] aad, byte[] d) throws GeneralSecurityException { byte[] v = iv.clone(); for (int i = 0; i < 8; i++) v[11 - i] ^= (byte) (n >>> 8 * i); Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(mode, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, v)); c.updateAAD(aad); return c.doFinal(d); }

    // ---- derivation
    private byte[] hash() throws GeneralSecurityException { return sha(log.toByteArray()); }
    static byte[] sha(byte[] d) throws GeneralSecurityException { return MessageDigest.getInstance("SHA-256").digest(d); }
    static byte[] hmac(byte[] k, byte[] d) throws GeneralSecurityException { Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(k, "HmacSHA256")); return m.doFinal(d); }
    static byte[] expand(byte[] k, byte[] info, int n) throws GeneralSecurityException { byte[] r = new byte[0], t = new byte[0]; for (int i = 1; r.length < n; i++) { t = hmac(k, cat(t, info, new byte[]{(byte) i})); r = cat(r, t); } return Arrays.copyOf(r, n); }
    private static byte[] label(byte[] k, String l, byte[] c, int n) throws GeneralSecurityException { try { return label(k, l.getBytes("US-ASCII"), c, n); } catch (UnsupportedEncodingException e) { throw new GeneralSecurityException(e); } }
    private static byte[] label(byte[] k, byte[] l, byte[] c, int n) throws GeneralSecurityException { byte[] p = {'t', 'l', 's', '1', '3', ' '}; return expand(k, cat(new byte[]{(byte) (n >> 8), (byte) n, (byte) (6 + l.length)}, p, l, new byte[]{(byte) c.length}, c), n); }
    static byte[] cat(byte[]... a) { int n = 0; for (byte[] x : a) n += x.length; byte[] r = new byte[n]; n = 0; for (byte[] x : a) { System.arraycopy(x, 0, r, n, x.length); n += x.length; } return r; }
    private static int u2(byte[] b, int i) { return (b[i] & 255) << 8 | b[i + 1] & 255; }
    private static byte[] vec2(byte[] d) { return cat(new byte[]{(byte) (d.length >> 8), (byte) d.length}, d); }
    private static byte[] vec3(byte[] d) { return cat(new byte[]{(byte) (d.length >> 16), (byte) (d.length >> 8), (byte) d.length}, d); }
    private static byte[] ext(int t, byte[] d) { return cat(new byte[]{(byte) (t >> 8), (byte) t}, vec2(d)); }
    private static byte[] msg(int t, byte[] d) { return cat(new byte[]{(byte) t}, vec3(d)); }
    private static byte[] fix(BigInteger v) { byte[] b = v.toByteArray(), r = new byte[32]; int n = Math.min(32, b.length); System.arraycopy(b, b.length - n, r, 32 - n, n); return r; }
}
