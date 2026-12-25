import fr.perso.bgtracker.*; import java.io.*; import java.util.*;
public class T { 
 static void dump(GameTracker t){ GameTracker.State s=t.state(); System.out.println("tour="+s.turn+" bg="+s.battlegrounds+" combat="+s.inCombat+" fini="+s.over+" place="+s.place+" seed="+s.seed+" moi="+s.myHero);
  for(GameTracker.HeroChoice h:s.choices) System.out.println("  choix "+h.name+" "+h.cardId);
  for(GameTracker.Player p:s.players){ System.out.print("  #"+p.place+" "+p.name+" (j"+p.playerId+") taverne "+p.tier+" pv "+p.hp+(p.me?" MOI":"")+(p.next?" <- PROCHAIN":"")); if(p.board!=null){System.out.print(" | vu tour "+p.board.turn+":"); for(GameTracker.Minion m:p.board.minions) System.out.print(" "+m.name+" "+m.atk+"/"+m.health+(m.golden?"*":"")+"["+m.keywords+"]");} System.out.println(); }
  for(GameTracker.Combat c:s.combats) System.out.println("  combat tour "+c.turn+" vs "+c.opponent+" -> "+c.result+" ("+c.damage+")"); }
 public static void main(String[] a) throws Exception { GameTracker t=new GameTracker(); long t0=System.nanoTime(); int n=0;
  BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(a[0]),"UTF-8")); String l; Set<String> seen=new HashSet<String>(); String last="";
  while((l=r.readLine())!=null){ t.line(l); n++; GameTracker.State s=(l.contains("tag=TURN")||l.contains("Entities[")||l.contains("tag=3533")||l.contains("COMBAT_PHASE value"))?t.state():null; if(s!=null){String k=s.turn+"/"+s.choosing+"/"+s.choices.size()+"/"+s.inCombat; if(!k.equals(last)){last=k; if(a.length>1) System.out.println("-- "+l.substring(2,14)+" "+k);}} }
  System.out.println(n+" lignes en "+(System.nanoTime()-t0)/1000000+" ms"); dump(t);} }
