package fr.perso.bgtracker;
/** Sur Mac, l'export est un simple fichier que l'on enregistre ou l'on veut. */
public class ShareProvider { public static final String NAME = "BGTracker-parties.bgt"; static final android.net.Uri URI = android.net.Uri.parse(NAME); public static java.io.File file(android.content.Context c) { return new java.io.File(c.getCacheDir(), NAME); }  static void install(android.content.Context c, java.io.File f) { mac.Main.install(f); } }
