"""Fiche de chaque carte de la reserve pour le moteur de tour : prix, or rapporte, mecaniques utilisees et recompensees."""
import re,json
from hearthstone.cardxml import load
db,_=load(locale='enUS'); J={c['id']:c for c in json.load(open('../assets/cards.json'))}
FR={'BEAST':'Bête','DEMON':'Démon','DRAGON':'Dragon','ELEMENTAL':'Élémentaire','MECH':'Méca','MURLOC':'Murloc','NAGA':'Naga','PIRATE':'Pirate','QUILBOAR':'Huran','UNDEAD':'Mort-vivant','ABERRATION':'Aberration','ALL':'Tous types'}
LOBBY={1591:'Dragon',1592:'Murloc',1593:'Démon',1594:'Bête',1595:'Méca',1596:'Pirate',1688:'Élémentaire',1845:'Huran',2272:'Naga',2347:'Mort-vivant'}
WORD={'Bête':'Beast','Démon':'Demon','Dragon':'Dragon','Élémentaire':'Elemental','Méca':'Mech','Murloc':'Murloc','Naga':'Naga','Pirate':'Pirate','Huran':'Quilboar','Mort-vivant':'Undead','Aberration':'Aberration'}
ECO={ # or gagne en tout (estimation), et comment
'BG28_805':(3,"+1 or maximum pour le reste de la partie"),'BG28_800':(1,"coûte 1 or, en rend 2 au tour suivant"),'BG28_571':(1,"donne 1 or contre des PV"),'BG28_827':(1,"2 actualisations pour 1 or"),
'BG28_884':(1.2,"coûte 1 or, en rend 3 si tu gagnes le combat"),'BG28_810':(0.2,"1 or à garder pour un tour clé"),'BG33_815':(0.2,"rend ses 2 or : gratuit, à garder pour un tour clé"),'BG36_303':(0.4,"rend ses 2 or, ou +2 or maximum si tu la défausses"),
'BG26_147':(3,"+1 or à chaque début de tour"),'BG37_314':(2,"augmente ton or maximum une fois sa mission réussie"),'BG36_098':(1,"à la vente, donne une Tentacule à revendre 1 or"),'BGS_115':(1.5,"à la vente, donne un 3/3 à jouer ou à revendre"),
'BG22_202':(1.5,"à la vente, donne un Murloc au hasard"),'BG24_715':(2,"à la vente, découvre un serviteur, meilleur à chaque tour"),'BG37_238':(1,"coûte 2 or au lieu de 3"),'BG31_330':(1,"ton prochain sort coûte 1 or de moins"),
'BG37_009':(1.5,"baisse le prix de ton prochain Cri de guerre à chaque tour"),'BG37_031':(2,"baisse le prix de deux cartes à chaque tour"),'BG36_520':(1.2,"prépare un coffre qui s'ouvre plus tard"),'BG37_870':(1,"détruit un Mort-vivant contre de l'or"),
'BG24_018':(2.5,"se revend 5 or après une défaite"),'BG36_100':(1.5,"à la vente, donne un sort de taverne au choix"),'BG36_308':(1.5,"à la vente, donne une Aberration au choix"),'BG26_524':(2,"deux actualisations par tour payées en PV"),
'BG37_231':(1.5,"baisse le prix des cartes en taverne"),'BG37_052':(1,"donne 1 or par carte défaussée"),'BG37_232':(1,"à la vente, actualise et propose des primes à 1 or"),'BG30_103':(2.5,"donne une récompense de triple après un combat survécu"),'BG37_001':(2,"découvre un serviteur ★4 après quelques achats")}
MEC=[('Cris de guerre',r'Battlecry( and|, |:)',r'Battlecries|Battlecry minion'),("Râles d’agonie",r'Deathrattle( and|, |:)',r'Deathrattles|Deathrattle minion|a Deathrattle'),
('Fin de tour',r'[Aa]t the end of your turn',r'end of (your )?turn"? effects|End of Turn'),('Sorts de taverne',r'Get (a|an|\d) (?!random (Tier|Elem|Beast|Murl|Pir|Dem|Und|Mech|Drag|Aberr))[A-Z]|Tavern spell',r'cast a (Tavern )?spell|Tavern spells|spells? you|you cast'),
('Ralliement',r'Rally( and|, |:)',r'Rallies|Rally minion|a Rally'),('Vengeance',r'Avenge',r'minions? (have )?die|friendly minion dies'),('Bouclier divin',r'Divine Shield',r'loses? Divine Shield|with Divine Shield'),
('Gemmes de sang',r'Blood Gem',r'Blood Gems (give|have|also)|Blood Gem is played|Your Blood Gems'),('Réincarnation',r'Reborn',r'is Reborn|with Reborn'),('Ventes',r'When you sell this',r'(you|After) sell a|sell a minion'),
('Défausse',r'[Dd]iscard',r'[Ww]hen(ever)? you discard|[Aa]fter you discard|is discarded|discarded this'),('Taverne renforcée',r'(in|the) (the )?Tavern (\+|is|have|are)|minion in it',r'After the Tavern is|in the Tavern (have|are|\+)'),('Début de combat',r'Start of Combat',r'Start of Combat effects')]
def tags(i,m,x,gold):
    r=[]; a=lambda n,q:r.append(n) if re.search(q,x) and n not in r else None
    if gold: r.append('Éco')
    a('Moteur',r'trigger (twice|an extra)|cast twice|trigger the Battlecries|Trigger (your left|another)|also Magnetizes')
    if m:
        a('Repop',r'(?<!to )Reborn(?! until| to|, and|;)(?!.*from the target)(?<!Quilboar Reborn)|Deathrattle: Summon|have space each combat|summon a copy of it|summons? an? .*Skeleton|Summon an exact')
        a('Scam',r'Venomous|Destroy the minion that|minion.s Attack to (the|an)|Deal \{0\} damage|random enemy minion'); a('Cleave',r'enemies next to|adjacent (minion|enemy)\.')
    else: a('Scam',r'random enemy minion|nearest enemy')
    a('Scaling',r'this game|permanent|improve this|[Aa]t the end of your turn, (give|gain|this plays|consume|your)|(Whenever|After) (you|a friendly|your hero|a card|a Blood).*(give|gain|\+|plays)|"At the end of your turn')
    a('Pioche',r'(?<!After you )Discover|[Gg]et (a|an|\d|two|all|\{\d\}) (?!\d/\d|Blood)|Steal\b|get a Triple Reward')
    a('Jeton',r'Battlecry: Summon|get a \d/\d')
    a('Boost',r'[Gg]ive .*\+|have \+|Get .*Blood Gems?\b|gain \+|[Gg]ive .*(Divine Shield|Reborn)|consumes')
    if m: a('Tempo',r'Divine Shield|Windfury|Taunt|Resilient|Rally: Gain')
    return (r or ['Tempo' if m else 'Utilitaire'])[:3]
TRIG=[('end',r'[Aa]t the end of your turn, (?!get|if|improve)'),('aim',r'cast a spell on'),('spell',r'cast (a|\d) (Tavern )?spell'),('hurt',r'your hero takes damage'),('gold',r'spend 5 Gold'),('cheap',r'costs \(2\) or less'),('discard',r'you discard a card'),('hand',r'card is added to your hand'),('summon',r'(Whenever|After) you (would )?summon'),
('find',r'After you Discover'),('cry',r'trigger a Battlecry'),('key',r'gains? a Bonus Keyword|loses Divine Shield'),('play',r'[Aa]fter you play'),('fight',r'(Rally|Deathrattle|Avenge).*(this game|permanent|Deity|on itself)|keeps? Bonus Keywords|\+\{0\}/\+\{1\} this game'),('once',r'Battlecry.*this game|Choose One.*this game')]
def grow(c,x,m):
    """declencheur, cible, gain par declenchement (T = stats d'un serviteur de la taverne), s'ameliore"""
    if not m: return ''
    if re.search(r'consume|gain the stats of|gain its stats',x): return ('spell' if 'Tavern spell' in x else 'end' if 'end of your turn' in x else 'play')+';one;T;0'
    if 'Start of Combat' in x and 'permanent' not in x or 'in combat, give' in x: return ''
    tr=next((n for n,q in TRIG if re.search(q,x)),None)
    if not tr: return ''
    if tr=='fight' and re.match('Battlecry',x): tr='once'
    v=[c.tags.get(k) or 0 for k in (2,3,4,5)]; n=[v[int(i)] for i in re.findall(r'\{(\d)\}(?! (Gold|friendly|spells|left))',re.sub(r'\(\{.*?\}.*?\)','',x.split('@')[0])) for i in [i[0]]][:2]; pump=sum(n) or sum(int(i) for i in re.findall(r'\+(\d)',x)[:2]) or (8 if 'keep' in x else 2)
    if c.id=='BG26_810': pump=4
    fam=next((f for f,w in WORD.items() if re.search(r'(your|Your|other|all) (other )?%ss?\b'%w,x)),None)
    to='tavern' if re.search(r'in the Tavern|Tavern is Refreshed|minion in it',x) else 'spells' if 'Tavern spells give' in x else 'gems' if re.search('Blood Gems (give|have)',x) else 'type' if 'each type' in x else 'fam:'+fam if fam else 'two' if 'adjacent' in x.lower() else 'all' if re.search(r'(your|other) (other )?minions',x) else 'one'
    return '%s;%s;%d;%d'%(tr,to,pump,1 if 'improve' in x.lower() else 0)
out=[]
for c in db.values():
    ty=int(c.type); t=c.tags
    if 'DUO' in c.id: continue
    m=ty==4 and J.get(c.id,{}).get('isBaconPool'); s=ty==42 and t.get(3081)
    if not(m or s) or re.search(r'teammate|[Pp]ass ',c.description or ''): continue
    x=re.sub(r'<[^>]*>|\[x\]|_','',c.description or '').replace('\n',' ')
    fam=[FR[r] for r in J.get(c.id,{}).get('races',[]) if r in FR] if m else [n for k,n in LOBBY.items() if t.get(k)]
    if s and not fam: fam=[f for f,w in WORD.items() if re.search(r'friendly %s|random %s|Discover an? %s|an? %s '%(w,w,w,w),x) and not re.search("If it's",x)][:1]
    has=[n for n,a,b in MEC if re.search(a,x)] if m else ['Sorts de taverne']; want=[n for n,a,b in MEC if re.search(b,x)]
    want+=[f for f,w in WORD.items() if re.search(r'\b%ss?\b'%w,re.sub(r'Get (a|an|\d) random \w+|Discover an? \w+','',x))]
    find=1 if re.search(r'Discover|[Gg]et (a|an|\d) random|Triple Reward',x) else 0
    e=ECO.get(c.id)
    out.append('\t'.join(map(str,[c.id,'M' if m else 'S',t.get(1440,1),int(t.get(48,3)) if s else 2 if c.id=='BG37_238' else 3,'/'.join(fam),c.atk,c.health,find,','.join(has),','.join(want),e[0] if e else 0,e[1] if e else '',','.join(tags(c.id,m,x,e and e[0]>=0.5)),grow(c,x,m)])))
miss=[k for k in ECO if not any(o.startswith(k+'\t') for o in out)]
open('../assets/pool.tsv','w',encoding='utf8').write('\n'.join(sorted(out))+'\n'); print(len(out),'cartes, eco absentes',miss)
