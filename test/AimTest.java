package fr.perso.bgtracker;
import java.util.*; import org.json.*;
/** Objectif de croissance sur des parties enregistrees : toujours present des le tour 4, coherent, stable. Arguments : fichiers de partie. */
public class AimTest { static int bad; static void no(String w) { bad++; System.out.println("ERREUR " + w); }
  static void see(int turn, Engine.Aim a) { if (a == null) { if (turn >= 4) no("T" + turn + " sans objectif"); return; } if (turn < 4) no("trop tot"); if (a.title.length() == 0 || a.how.length() == 0) no("T" + turn + " texte vide " + a.title); if (a.pace < 4 || a.now < 0 || Double.isNaN(a.now) || a.later <= 0) no("T" + turn + " chiffres " + a.now + " " + a.pace); if (a.phase == 2 && (a.main.length() == 0 || a.now < 0.19 * a.pace)) no("T" + turn + " moteur trop faible"); if (a.phase == 2 && a.main.equals(a.id)) no("cherche ce qu'il a deja"); for (String t : new String[]{a.title, a.how, a.more}) if (t.contains("null") || t.contains("  ") || t.indexOf(" : ") != t.lastIndexOf(" : ") && t.split("\\. ").length < 2) no("phrase : " + t); }
}
