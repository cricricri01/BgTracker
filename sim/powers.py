"""Correspondance pouvoir heroique -> heros, tiree des definitions officielles des cartes."""
from hearthstone.cardxml import load
import re
db,_=load(locale='enUS'); by={c.dbf_id:c for c in db.values()}; out={}
heroes=[c for c in db.values() if int(c.type)==3 and (c.id.startswith('BG') or c.id.startswith('TB_Bacon')) and '_SKIN' not in c.id]
for h in heroes:
    p=[v for t,v in h.tags.items() if int(t)==380]
    if p and p[0] in by: out.setdefault(by[p[0]].id,h.id)
norm=lambda s:re.sub(r'[^a-z]','',s.lower()); miss=[]
for c in db.values():
    if 'HeroPowerSpell' not in c.id: continue
    m=re.match(r'Power of (.+)',c.name or ''); h=[x for x in heroes if m and norm(m[1]) in norm(x.name)]; ids={norm(x.name) for x in h}
    if len(ids)==1: out[c.id]=h[0].id
    elif m: miss.append((c.id,c.name,sorted(ids)))
print(len(out),'manquants',miss,out.get('BG34_HeroPowerSpell_005'),by and db[out['BG34_HeroPowerSpell_005']].name)
open('assets/powers.tsv','w').write(''.join(f'{k}\t{v}\n' for k,v in sorted(out.items())))
