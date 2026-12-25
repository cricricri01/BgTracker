"""Base de cartes embarquee, au format attendu par le simulateur, tiree des definitions officielles (paquet hearthstone_data)."""
import json,re,collections
from hearthstone.cardxml import load
from hearthstone.enums import Race
G=json.load(open('gametag.json'))
M='DEATHRATTLE AVENGE BACON_RALLY START_OF_COMBAT AURA OVERKILL FRENZY DIVINE_SHIELD_LOST_TRIGGER CLEAVE TAUNT DIVINE_SHIELD POISONOUS VENOMOUS REBORN WINDFURY MEGA_WINDFURY STEALTH KEYWORD_RESILIENT'.split()
print('absents',[m for m in M if m not in G])
db,_=load(locale='enUS'); T={4:'Minion',6:'Enchantment',10:'Hero_power',3:'Hero',5:'Spell',42:'Battleground_spell',44:'Battleground_trinket'}
RN={'PET':'BEAST','MECHANICAL':'MECH'}
src=open('src/native/engine.js').read()+open('src/gamestate.js').read()
used=set(re.findall(r"'([A-Za-z0-9_]{5,})'",src))|set(re.findall(r"\b([A-Z][A-Za-z0-9]*_[A-Za-z0-9_]+)\s*:",src))
out=[]
for c in db.values():
    t=c.tags; g=lambda n:int(t.get(G[n],0) or 0) if n in G else 0
    tier=g('TECH_LEVEL')
    if not(c.id.startswith(('BG','TB_Bacon','BACON','Bacon')) or tier or c.id in used): continue
    o={'id':c.id,'dbfId':c.dbf_id,'name':c.name}
    if c.description: o['text']=c.description
    o['type']=T.get(int(c.type),c.type.name.capitalize())
    if c.atk:o['attack']=c.atk
    if c.health:o['health']=c.health
    if tier:o['techLevel']=tier
    r=[RN.get(x.name,x.name) for x in (c.races or []) if x!=Race.INVALID]
    if r:o['races']=r
    m=[k for k in M if g(k)>0]
    if m:o['mechanics']=m
    if g('IS_BACON_POOL_MINION'):o['isBaconPool']=True
    if g('PREMIUM'):o['premium']=True
    p=g('BACON_TRIPLE_UPGRADE_MINION_ID')
    if p:o['battlegroundsPremiumDbfId']=p
    sd={f'TAG_SCRIPT_DATA_NUM_{i}':g(f'TAG_SCRIPT_DATA_NUM_{i}') for i in range(1,7) if g(f'TAG_SCRIPT_DATA_NUM_{i}')}
    if sd:o['tags']=sd
    out.append(o)
json.dump(out,open('cards.json','w'),ensure_ascii=False,separators=(',',':'))
print(len(out),len(open('cards.json').read()),collections.Counter(o['type'] for o in out).most_common(8)); 
b={o['id']:o for o in out}
for i in ('BG36_110','BGS_119','BG36_318','EX1_554t','BG28_603t','BG34_170t'): print(b.get(i))
print('dual',[o['id'] for o in out if len(o.get('races',[]))>1][:5])
