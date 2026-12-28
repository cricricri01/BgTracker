"""Graphe des synergies. Chaque carte = des regles  declencheur>effet:quantite:portee[:c]  separees par ;
effet = un evenement produit (cast, summon, discard...) ou 'stat' (portee : one all two type hand tavern deity fam=X), 'spells' / 'gems' (bonus durable), 'gold'.
c = seulement pendant le combat. Lancer depuis sim/ apres pool.py."""
import json,re
P={l.split('\t')[0]:l.rstrip('\n').split('\t') for l in open('../assets/pool.tsv',encoding='utf8')}
C={c['id']:c for c in json.load(open('../assets/cards.json'))}
W={'Bête':'Beast','Démon':'Demon','Dragon':'Dragon','Élémentaire':'Elemental','Méca':'Mech','Murloc':'Murloc','Naga':'Naga','Pirate':'Pirate','Huran':'Quilboar','Mort-vivant':'Undead','Aberration':'Aberration'}
FR={v.upper():k for k,v in W.items()}
def num(c): t=c.get('tags') or {}; return [t.get('TAG_SCRIPT_DATA_NUM_%d'%i,0) for i in range(1,7)]
def clean(c):
    x=re.sub(r'\s+',' ',re.sub(r'<[^>]*>|\[x\]|_','',c.get('text') or '')).split('@')[0]; n=num(c)
    x=re.sub(r'\{(\d)\} \|4\(\w+, ?\w+\)',r'{\1}',x); x=re.sub(r'\((?:Improved|\{\d\}|@)[^)]*(left!|Gold left!|per turn\.|per combat\.)\)','',x)
    return re.sub(r'\{(\d)\}',lambda m:str(n[int(m[1])]) if int(m[1])<6 else '1',x).strip()
SPELL={c['name']:i for i,c in C.items() if i in P and P[i][1]=='S'}
NAMES={'Lockbox':('gold',1),'Growing Ooze':('hand',1),'Spitescale Special':('cast',3),'Blood Gem Barrage':('gem',4),'Tavern Coin':('gold',1),'Cloning Conch':('hand',2),'Deep Blues':('cast',1),'Them Apples':('cast',1),'Temperature Shift':('sell',2),'Big Brann Play':('cast',1),'Elemental of Surprise':('hand',1),'Azerite Empowerment':('cast',1),'Evolving Tavern':('cast',1)}
WORDN={'a':1,'an':1,'one':1,'two':2,'three':3,'five':5,'2':2}
def n(s):
    s=s.strip().lower(); return WORDN.get(s,int(s) if s.isdigit() else 1)
def scope(x):
    if re.search(r'in the Tavern|minion in it',x): return 'tavern'
    if re.search(r'in your hand and board|in your hand|minion in your hand',x): return 'hand'
    if 'Deity' in x and not re.search(r'minions and Deity',x): return 'deity'
    if re.search(r'minion of each type',x): return 'type'
    if re.search(r'adjacent|neighbors',x): return 'two'
    for f,w in W.items():
        if re.search(r'(your|Your|other|all|all your|All your) (other )?%ss?\b'%w,x): return 'fam='+f
    if re.search(r'(your|other|all your other) (other )?minions|them this',x) and not re.search(r'to (a|another)',x): return 'all'
    return 'one'
def effects(x,combat):
    """phrase apres le declencheur -> liste (effet, quantite, portee, combat)"""
    r=[]; perm=bool(re.search(r'this game|permanent|wherever',x)); c='c' if combat and not perm else ''; add=lambda e,q=1,s='-',k='':r.append((e,q,s,k))
    m=re.search(r'\+(\d+)/\+(\d+)',x); v=int(m[1])+int(m[2]) if m else sum(int(i) for i in re.findall(r'\+(\d+) ?(?:Attack|Health)',x)[:1]); v=v*2 if re.search(r'(?<!and )improve this|Repeat|twice',x) else v
    if re.search(r'Tavern spells give an extra',x): add('spells',v or 2)
    elif re.search(r'Blood Gems (also )?(give|have)',x): add('gems',v or 1)
    elif re.search(r'Fodder',x): k=re.search(r'next (\d+)',x); add('tavern',1); add('stat',6*(int(k[1]) if k else 1),'tavern')
    elif re.search(r'consumes? .*(Tavern|stats)|[Cc]onsume it',x): add('consume',1); add('stat',14,'one')
    elif re.search(r'[Gg]ain (the|its|this|their)?.*stats|Double this|double (its|their|the)|gains? the stats',x): add('stat',12,'one',c)
    elif v: s='tavern' if re.search(r'offers .*extra',x) else scope(x); add('stat',v,s,'' if s=='deity' else c)
    if v and scope(x)=='tavern': add('tavern',1)
    if re.search(r'Deity',x) and 'minions and Deity' in x: add('stat',v,'deity')
    g=re.search(r'[Gg]ain (\d+) Gold|Get a Tavern Coin',x)
    if g: add('gold',int(g[1]) if g[1] else 1)
    if re.search(r'maximum Gold',x): add('gold',2)
    if re.search(r'damage to your hero|cost Health',x): add('hurt',2 if 'Two' in x else 1)
    d=re.search(r'[Dd]iscard (a card and its|all|your (\d)|a card|a )',x)
    if d and not re.search(r'discarded|discard the other',x): add('discard',3 if 'neighb' in x or 'all' in x or 'right-most' in x else 1)
    for q,t in re.findall(r'(?:[Gg]et|Add) (a|an|one|two|three|\d+) (?:copy of |copies of |random |additional |extra |plain )*([A-Z@\d][^.,;]*)',x):
        k=n(q); t=t.strip(); fam=next((f for f,w in W.items() if re.match(r'(Golden )?%s'%w,t)),None)
        sp=next((i for s,i in SPELL.items() if t.rstrip('s').startswith(s.rstrip('s'))),None); nm=next((z for z in NAMES if t.startswith(z)),None)
        if t.startswith('Blood Gem') and not nm: add('gem',k); add('hand',k); add('caston',k)
        elif sp:
            y=clean(C[sp]); add('hand',k); add('cast',k)
            if re.search(r'^(Give|Choose) (a|an) |Give a friendly',y): add('caston',k)
            if not re.search(r'end of your turn|next combat|Deathrattle:',y):
                for e,qq,s,cc in effects(y,False):
                    if e in('stat','spells','consume','discover','tavern'): add(e,qq*k,s,cc)
            elif 'end of your turn' in y: add('stat',v or 2,'one')
            if 'Deathrattle: Summon' in y: add('summon',2*k,'fam=Mort-vivant'); add('death',1)
        elif nm: e,w=NAMES[nm]; add(e,w*k); add('hand',k)
        elif re.match(r'(Tier \d )?Tavern spell|Bounty|Spellcraft|Elemental Invocation',t): add('hand',k); add('cast',k); add('caston',0.5*k); add('stat',4*k,'one')
        elif fam or re.match(r'minion|Magnetic|Tier|Chromadrake|Triple|\d/\d|Sellemental|Protoss|Undead|Growing',t):
            add('hand',k); add('play'+('='+fam if fam else '=Dragon' if 'Chroma' in t else '=Méca' if 'Magnetic' in t else ''),k); add('sell',0.6*k); add('gold',0.8*k)
            if 'Magnetic' in t: add('magnet',k)
    if re.search(r'random Tavern spells?|random Bount|Tavern spell from',x) and not any(e=='cast' for e,_,_,_ in r): k=re.search(r'(\d+|two|a) random',x); add('hand',n(k[1]) if k else 1); add('cast',n(k[1]) if k else 1)
    if re.search(r'Discover',x) and 'you Discover' not in x: add('discover',1); add('hand',1); add('gold',0.8); f=next((f for f,w in W.items() if re.search(r'Discover (a|an|\d) (Golden )?%s'%w,x)),None); add('cast' if 'Tavern spell' in x else 'play='+f if f else 'play',1)
    if re.search(r'[Ss]ummon',x) and not re.search(r'you summon|[Ss]ummon an excess|you.ve summoned',x):
        k=re.search(r'[Ss]ummon (?:and get )?(a|an|two|five|one|\d+)\b',x); fam=next((f for f,w in W.items() if re.search(w,x)),None) or ('Mort-vivant' if re.search('Skeleton|Hand',x) else 'Bête' if re.search('Cat|Cubling|Turtle|Rat|Monkey|Beetle',x) else 'Aberration' if 'Tentacle' in x else 'Démon' if 'Imps' in x else 'Méca' if re.search('Microbot|Automaton',x) else None)
        add('summon',n(k[1]) if k else 1,'fam='+fam if fam else '-')
        if 'Reborn' in x: add('summon',1,'fam='+fam if fam else '-'); add('reborn',1)
    if re.search(r'Divine Shield',x) and not re.search(r'loses? Divine|with Divine|Divine Shield prevents|have it',x): add('bonus',1); add('shield',1)
    elif re.search(r'(gain|[Gg]ive|Give).*(Reborn|Windfury|Bonus Keywords?|Taunt)',x) and not re.search(r'keep',x): add('bonus',2 if 'Bonus Keywords' in x else 1)
    if re.search(r'give.*Reborn|gains Reborn',x,re.I): add('death',1); add('reborn',1)
    if re.search(r'plays? (a|\d+|\w+)? ?(permanent )?Blood Gems?|Blood Gem Barrage',x): k=re.search(r'plays (\d+)',x); q=int(k[1]) if k else 1; add('gem',q*(4 if re.search(r'all your|other minions|different',x) else 1))
    if re.search(r'[Tt]rigger.*Deathrattle|Destroy (a|another) friendly|Destroy the minion to',x): add('redeath',1); add('death',1)
    if re.search(r'[Tt]rigger.*Battlecr',x): add('recry',2 if re.search('all|adjacent',x) else 1)
    if re.search(r'[Tt]rigger.*(end of turn)',x): add('reend',1)
    if re.search(r'[Cc]ast (Sanctify|Misplaced Tea Set|Echoing Roar|Unholy Ritual|Goldrinn|Repair Job|Staff|Dragonstorm|Azerite|Shiny|a copy)',x):
        nm=next((s for s in SPELL if s in x),None); add('cast',1)
        if nm: r.extend(e for e in effects(clean(C[SPELL[nm]]),False) if e[0]in('stat','bonus'))
        if 'Unholy' in x: add('summon',2,'fam=Mort-vivant')
    return r
# declencheurs : (motif, evenement attendu)
L=[(r'cast a spell on|spells? (are|is) cast on','caston'),(r'(cast (a|an|\d+) (Tavern )?spells?|cast \d+ (Tavern|Spellcraft) spells|cast one)','cast'),(r'hero takes damage','hurt'),(r'spend \d+ Gold','spend'),(r'costs \(2\) or less','cheap'),(r'you buy|cards? you buy|Buy \d+ cards','buy'),(r'you sell (a|\d)','sell'),
(r'Magnetize','magnet'),(r'discard a (card|minion)','discard'),(r'is added to your hand|Add \d+ cards to your hand','hand'),(r'Discover a card','discover'),(r'summon an excess','over'),(r'trigger a Battlecry|Battlecry you','cry'),(r'trigger a Deathrattle|Deathrattle minion dies','rattle'),(r'Rally minion attacks','rally'),
(r'loses? Divine Shield|Divine Shield prevents','shield'),(r'gains? (a )?Bonus Keywords?|gain Bonus','bonus'),(r'is Reborn','reborn'),(r'(friendly|every third).*(dies|die)\b','death'),(r'takes damage|is attacked','attacked'),(r'(is|you) Refresh(ed)?|you Refresh','refresh'),(r'is consumed','consume'),(r'Blood Gem (is played )?on this','gem'),(r'gains (Attack|stats)','bonus')]
EVT=r'(Whenever|After|When|Once|Mission:|While|whenever|after)'
def rules(c):
    x=clean(c); r=[]; amp=[]
    if re.search(r'Deathrattles.* trigger',x): amp.append('death=2')
    if re.search(r'Battlecries.* trigger twice',x): amp.append('cry=2')
    if re.search(r'end of turn effects trigger twice',x): amp.append('end=2')
    if re.search(r'Rallies trigger twice',x): amp.append('rally=2')
    if re.search(r'friendly minions cast twice|get an extra copy of it',x): amp.append('caston=2')
    if re.search(r'Bounties cast twice',x): amp.append('cast=1.6')
    if re.search(r'permanently keep|This permanently keeps|All your Dragons keep',x): amp.append('keep=1')
    if re.search(r'rewind it',x): amp.append('guard=1')
    if amp and not re.search('rewind|Rewind',x): return r,amp,x
    for s in re.split(r'(?<=[.!)]) (?=[A-Z(])',x):
        s0=s; own=[]
        if re.match(r'\((Improve|\d|Any|If)',s): continue
        m=re.match(r'^(?:[A-Z][\w-]*,? ?(?:and )?)*?((?:(?:Battlecry|Deathrattle|Rally|Avenge \(\d+\)|Start of Combat)(?:,? and |, |:)[ ]?)+)',s)
        if m: t=m[1]; own+=[e for e,k in(('cry1','Battlecry'),('death1','Deathrattle'),('rally1','Rally'),('avenge','Avenge'),('start','Start of Combat')) if k in t]; s=s[m.end():]
        if re.search(r'Choose One -',s): own.append('cry1')
        if re.search(r'end of (your )?turn',s) and not re.search(r'"At the end|effects',s): own.append('end1')
        if re.search(r'start of (your|each) turn',s): own.append('turn')
        if re.search(r'Activate|Spellcraft',s): own.append('turn')
        if re.search(r'When you sell this',s): own.append('sold')
        if re.search(r'space each combat',s): own.append('start')
        if (not own or re.search(EVT,s)) and 'space each combat' not in s:
            for q,e in L:
                if re.search(q,s) and re.search(EVT,s): own=[e]; break
            else:
                m=re.search(r'(play|summon)(?:s|ed)?(?: or Magnetize)? (?:a|an|\d+) (?:different )?(\w+)',s)
                if m and re.search(EVT,s): fam=next((f for f,w in W.items() if m[2].startswith(w)),None); own=[m[1]+('='+fam if fam else '')]
                elif re.search(r'this (reaches|deals|minion survives)|friendly minions die|Fill your',s): own=['mission']
        if not own:
            own=['static']
            if not re.search(r'Tavern (always )?offers|cost|Tavern spells give|Has \+|whenever it is|have an extra|give an extra',s): own=[]
        body=re.sub(r'^.*?(Whenever|After|Once|Mission:)[^,]*, ','',s) if re.search(EVT,s) else s
        body=body.replace(', it also',''); 
        if 'Mission' in s and own!=['mission']: body=re.split(r' to ',s,maxsplit=1)[-1]; own=[o if o!='turn' else 'mission' for o in own]
        cb=any(o in('start','rally1','avenge','attacked','death1') for o in own) or 'in combat' in s or 'this combat' in s
        d=re.search(r'(?:spend|play|sell|buy|Buy|cast|Magnetize|Refresh|Add|Once) (\d+)|Keywords (\d+) times|attacked (\d+) times',s0) if re.search(EVT,s0) else None; dv=max(1,int(next(g for g in d.groups() if g))) if d and own[0] not in('cry1','end1') else 3 if 'every third' in s0 else 1
        if own==['spend'] or dv<2: dv=max(1,dv)
        for o in own:
            for e,qq,sc,cc in effects(body,cb): r.append((o,e,round(qq/dv,3),sc,cc))
    # mots-cles propres
    if re.search(r'^(Taunt,? |Resilient,? )?(\w+, )*Divine Shield',x): r.append(('start','shield',1,'-',''))
    if re.search(r'(^|, |and |Taunt )Reborn( |$|,)',x) and not re.search('give .* Reborn|gains Reborn',x[:60]): r+= [('start','reborn',1,'-',''),('start','redeath',1,'-','')]
    if re.search(r'Magnetic( |$)',x[:12]): r.append(('turn','magnet',0.5,'-',''))
    if re.search(r'Deathrattle(:| and|,)',x) and not any(a[0]=='death1' for a in r): r.append(('death1','death',0.01,'-',''))
    if re.search(r'Has \+(\d+)/\+(\d+)',x): r=[a for a in r if a[0]!='static']; m=re.search(r'Has \+(\d+)/\+(\d+)',x); r.append(('discard' if 'discard' in x else 'hurt' if 'damage' in x else 'summon=Méca','stat',int(m[1])+int(m[2]),'one',''))
    return list(dict.fromkeys(r)),amp,x
FIX={ # regles que le texte seul ne donne pas bien
# l'automate ne grossit qu'avec d'autres automates, pas avec n'importe quel Méca
'Ancestral Automaton':'automate>stat:6:one','Auto Assembler':'death1>summon:1:fam=Méca;death1>automate:1:-;turn>magnet:0.5:-','Prototype Builder':'start>summon:1:fam=Méca;start>automate:1:-',
# Sanctify ne renforce que les Boucliers divins ; le Sanctificateur chronodistordu recommence une fois par bouclier (mesure : +25/+15 par tour avec 4 boucliers)
'Timewarped Sanctifier':'end1>cast:1:-;end1>stat:8:shields2','Surging Sanctifier':'caston>cast:1:-;caston>stat:6:shields;start>shield:1:-',
'Gatekeeper Amalgam':'caston>cast:1:-;caston>stat:6:type','Lurking Leviathan':'summon=Bête>stat:6:one','Razorfen Vineweaver':'rally1>gem:4:-','Squirky':'cast>stat:6:one','Polarizing Beatboxer':'magnet>magnet:1:-;magnet>stat:6:one',
'Timewarped Whirl-O-Tron':'start>redeath:2:-','Timewarped Electron':'cast>magnet:0.5:-;cast>stat:4:fam=Méca','Ruthless Pursuer':'sold>cast:2:-;sold>stat:8:one','Timewarped Shivarra':'consume>stat:14:one','Decoy Conjurer':'turn>hand:0.7:-;turn>play:0.7:-;turn>gold:1.2:-',
'Timewarped Stormcloud':'death1>play=Élémentaire:1:-;death1>hand:1:-;avenge>play=Élémentaire:1:-;avenge>hand:1:-','Timewarped Riplash':'death1>cast:1:-;death1>hand:1:-;death1>stat:4:one','Timewarped Voidpriest':'discard>hand:1:-','Timewarped Botani':'end1>hand:1:-;end1>play:1:-;end1>sell:0.6:-;end1>gold:0.8:-',
'Geomagus Roogug':'gem>gem:0.3:-;start>shield:1:-','Timewarped Twirler':'gem>gem:0.7:-','Air Revenant':'spend>cast:0.14:-;refresh>stat:6:tavern','Wintergrasp Ghoul':'death1>hand:1:-;death1>cast:1:-;death1>discover:1:-;death1>play=Mort-vivant:1:-;death1>death:1:-;death1>redeath:0.5:-','Shambling Shadowfiend':'turn>discard:3:-;turn>gold:3:-',
'Timewarped Snow Elemental':'refresh>play=Élémentaire:0.3:-','Timewarped Sailor':'refresh>play=Pirate:0.3:-;start>shield:1:-','Timewarped Seer':'turn>cast:1:-;turn>gold:3:-','Timewarped Concierge':'turn>gold:2:-','Timewarped Nether Construct':'turn>stat:20:tavern','Timewarped Outpourer':'play=Élémentaire>cast:1:-;play=Élémentaire>caston:1:-;play=Élémentaire>stat:4:one','Timewarped Picky Eater':'turn>consume:1:-;turn>stat:14:one','Timewarped Swirler':'play=Élémentaire>stat:3:fam=Élémentaire','Timewarped Theotar':'play>stat:2.4:type','Hostile Haggler':'turn>gold:2:-;turn>cheap:1:-','Crooked Banker':'turn>gold:3:-;turn>cheap:1:-','Cut-rate Crewman':'start>cheap:0:-','Timewarped Steamer':'end1>magnet:2:-;end1>hand:2:-;end1>stat:8:one'}
out=[]
for i,c in sorted(C.items()):
    chrono=bool(re.match(r'BG3[47]_(Giant|PreMade)',i)) or 'Timewarped' in c.get('name','')
    if c.get('type')!='Minion' or i.endswith('_G') or not(i in P and P[i][1]=='M' or chrono and c.get('techLevel') in(3,5)): continue
    if re.search(r'teammate',c.get('text') or ''): continue
    r,a,x=rules(c)
    if c['name'] in FIX: r=[(q.split('>')[0],*q.split('>')[1].split(':')[:1],float(q.split('>')[1].split(':')[1]),q.split(':')[2],'') for q in FIX[c['name']].split(';')]
    if 'Stoneshell' in c['name']: a=['rally=2']
    fam=P[i][4] if i in P else '/'.join('Tous types' if q=='ALL' else FR.get(q,q) for q in c.get('races') or [])
    out.append((i,'C' if i not in P else 'P',str(c['techLevel']),fam,str(c.get('attack',0)),str(c.get('health',0)),';'.join('%s>%s:%g:%s%s'%(t,e,q,s,':c' if k else '') for t,e,q,s,k in r),','.join(a)))
open('../assets/graph.tsv','w',encoding='utf8').write('\n'.join('\t'.join(o) for o in out)+'\n')
import sys
print(len(out),'noeuds,',sum(o[1]=='C' for o in out),'chrono, sans regle :',sum(not o[6] and not o[7] for o in out))
if len(sys.argv)>1:
    for o in out: print(o[1]+o[2],C[o[0]]['name'],'|',rules(C[o[0]])[2][:150],'\n      ',o[6],o[7])
