package fr.perso.bgtracker;
import java.io.*;
public class ClientTest { static String all(InputStream i) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[5000]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); return o.toString("UTF-8"); }
  public static void main(String[] a) throws Exception { Adb.Key k = new Adb.Key(new File(a[0]));
    try { new Adb.Link("127.0.0.1", 45002, k); System.out.println("ERREUR accepte sans appairage"); } catch (Adb.Refused e) { System.out.println("non apparie : refuse, " + e.getMessage()); }
    try { Adb.pair("127.0.0.1", 45001, "000000", k, "BG Tracker"); System.out.println("ERREUR mauvais code accepte"); } catch (IOException e) { System.out.println("mauvais code : " + e); }
    long t = System.nanoTime(); Adb.pair("127.0.0.1", 45001, "482913", k, "BG Tracker"); System.out.println("appairage OK " + (System.nanoTime() - t) / 1000000 + " ms");
    Adb.Link l = new Adb.Link("127.0.0.1", 45002, k); System.out.println("commande : " + all(l.open("exec:echo bonjour é; id -u 2>&1")).trim());
    t = System.nanoTime(); InputStream i = l.open("exec:cat journaux/Power.txt"); java.security.MessageDigest m = java.security.MessageDigest.getInstance("MD5"); byte[] b = new byte[7777]; long s = 0; int n; while ((n = i.read(b)) > 0) { m.update(b, 0, n); s += n; } System.out.println("journal " + s + " octets " + new java.math.BigInteger(1, m.digest()).toString(16) + " en " + (System.nanoTime() - t) / 1000000 + " ms");
    Adb.Stream z = l.open("exec:while :; do echo tic || exit; sleep 0.1; done"); byte[] q = new byte[4]; new DataInputStream(z).readFully(q); System.out.println("boucle : " + new String(q).trim()); z.close(); System.out.println("pendant ce temps : " + all(l.open("exec:echo encore la")).trim()); Thread.sleep(300); l.close(); try { l.open("exec:x"); } catch (IOException e) { System.out.println("fermee : " + e.getMessage()); } System.exit(0); } }
