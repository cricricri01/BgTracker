"""Apres un patch du jeu : liste les cartes changees entre deux versions de hearthstone_data. ENGINE = geree par le simulateur, dont les valeurs ecrites en dur dans bgsim.cpp sont a relire.
   pip install --target ancien hearthstone_data==VERSION ; python3 patch.py ancien"""
import glob,os,re,sys
import xml.etree.ElementTree as ET
import hearthstone_data
K='CARDTEXT ATK HEALTH TECH_LEVEL TAG_SCRIPT_DATA_NUM_1 TAG_SCRIPT_DATA_NUM_2 TAG_SCRIPT_DATA_NUM_3 TAG_SCRIPT_DATA_NUM_4 DEATHRATTLE REBORN DIVINE_SHIELD TAUNT WINDFURY'.split()
def load(p):
    d={}
    for e in ET.parse(p).getroot().iter('Entity'):
        i=e.get('CardID') or ''
        if not re.match('BG|TB_Bac|EBG',i): continue
        t=d[i]={}
        for g in e.findall('Tag'): x=g.find('enUS'); t[g.get('name') or g.get('enumID')]=(x.text or '').replace('\n',' ') if x is not None else g.get('value')
    return d
new=load(os.path.join(hearthstone_data.__path__[0],'CardDefs.xml')); old=load(glob.glob(sys.argv[1]+'/**/CardDefs.xml',recursive=True)[0])
eng=open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'src/native/engine.js')).read()
for i in sorted(new):
    x=[(k,old.get(i,{}).get(k),new[i].get(k)) for k in K if old.get(i,{}).get(k)!=new[i].get(k)]
    if x: print('ENGINE' if re.search(r'\b'+re.escape(re.sub('_G$','',i))+r'\b',eng) else '      ',i,new[i].get('CARDNAME'),x)
