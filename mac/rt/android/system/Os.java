package android.system;
import java.io.*; import java.nio.file.*;
/** Remplace un fichier par un autre d'un seul coup. Sous Windows, File.renameTo refuse si la cible existe, et un antivirus peut tenir le fichier un instant : on insiste un peu. */
public class Os { public static void rename(String a, String b) throws IOException { for (int i = 0; ; i++) try { Files.move(Paths.get(a), Paths.get(b), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); return; } catch (FileSystemException e) { if (i >= 20 || e instanceof NoSuchFileException) throw e; try { Thread.sleep(50); } catch (InterruptedException x) { throw e; } } } }
