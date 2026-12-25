package mac;
import java.io.File; import java.lang.foreign.*; import java.lang.invoke.*;
/** Reglages que Java ne propose pas : laisser les panneaux au-dessus d'un jeu en plein ecran. Facultatif : si ca echoue, l'appli continue sans. */
public class Cocoa {
  private static final Object LOCK = new Object(); private static boolean dead, ready, proven; public static volatile boolean accessory; public static volatile String state = "non essayé"; private static MethodHandle cls, sel, o0, oi, l0, v1, async; private static MemorySegment queue, up; private static volatile boolean queued;
  private static File flag() { return new File(Main.APP.getFilesDir(), "cocoa.essai"); }
  private static void init() throws Throwable {
    String os = System.getProperty("os.name"); String l = System.getProperty("bg.objc"); if (!os.startsWith("Mac") && l == null) { dead = true; state = "pas sur Mac"; return; }
    if (flag().exists()) { dead = true; state = "désactivé après un arrêt brutal"; return; } flag().createNewFile();
    Arena a = Arena.global(); Linker k = Linker.nativeLinker(); SymbolLookup ob = SymbolLookup.libraryLookup(l == null ? "/usr/lib/libobjc.A.dylib" : l, a), sy = SymbolLookup.libraryLookup(l == null ? "/usr/lib/libSystem.B.dylib" : l, a); AddressLayout P = ValueLayout.ADDRESS; ValueLayout.OfLong L = ValueLayout.JAVA_LONG;
    cls = k.downcallHandle(ob.find("objc_getClass").get(), FunctionDescriptor.of(P, P)); sel = k.downcallHandle(ob.find("sel_registerName").get(), FunctionDescriptor.of(P, P)); MemorySegment m = ob.find("objc_msgSend").get();
    o0 = k.downcallHandle(m, FunctionDescriptor.of(P, P, P)); oi = k.downcallHandle(m, FunctionDescriptor.of(P, P, P, L)); l0 = k.downcallHandle(m, FunctionDescriptor.of(L, P, P)); v1 = k.downcallHandle(m, FunctionDescriptor.ofVoid(P, P, L));
    async = k.downcallHandle(sy.find("dispatch_async_f").get(), FunctionDescriptor.ofVoid(P, P, P)); queue = sy.find("_dispatch_main_q").get(); up = k.upcallStub(MethodHandles.lookup().findStatic(Cocoa.class, "work", MethodType.methodType(void.class, MemorySegment.class)), FunctionDescriptor.ofVoid(P), a); ready = true;
  }
  private static MemorySegment s(String n) throws Throwable { try (Arena a = Arena.ofConfined()) { return (MemorySegment) sel.invokeExact(a.allocateUtf8String(n)); } }
  /** Sur le fil principal de macOS. */
  static void work(MemorySegment ignored) { queued = false; try {
    MemorySegment c; try (Arena a = Arena.ofConfined()) { c = (MemorySegment) cls.invokeExact(a.allocateUtf8String("NSApplication")); } MemorySegment app = (MemorySegment) o0.invokeExact(c, s("sharedApplication")); long want = accessory ? 1 : 0; if ((long) l0.invokeExact(app, s("activationPolicy")) != want) v1.invokeExact(app, s("setActivationPolicy:"), want);
    MemorySegment w = (MemorySegment) o0.invokeExact(app, s("windows")); long n = (long) l0.invokeExact(w, s("count")); int k = 0;
    for (long i = 0; i < n; i++) { MemorySegment x = (MemorySegment) oi.invokeExact(w, s("objectAtIndex:"), i); long v = (long) l0.invokeExact(x, s("level")); if (v < 3) continue; k++; long b = (long) l0.invokeExact(x, s("collectionBehavior")), t = b & ~(2L | 128L | 512L) | 1L | 16L | 256L; if (b != t) v1.invokeExact(x, s("setCollectionBehavior:"), t); }
    state = "actif, " + k + " fenêtres"; if (!proven) { proven = true; new android.os.Handler().postDelayed(new Runnable() { public void run() { flag().delete(); } }, 1500); }
  } catch (Throwable t) { dead = true; state = "échec : " + t; flag().delete(); } }
  public static void floatAll() { if (dead || queued) return; new android.os.Handler().postDelayed(GO, 60); }
  private static final Runnable GO = new Runnable() { public void run() { synchronized (LOCK) { if (dead || queued) return; try { if (!ready) init(); if (!ready) return; queued = true; async.invokeExact(queue, MemorySegment.NULL, up); } catch (Throwable t) { dead = true; state = "échec : " + t; flag().delete(); } } } };
}
