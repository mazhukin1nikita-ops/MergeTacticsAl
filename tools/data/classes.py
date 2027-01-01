"""Единая таблица классов: исходный номер и имя набора → основа, вид (обычный, эволюция, герой), войско приложения, карта.
classes.py README_набора → classes.csv и app/src/main/assets/live/classes.txt. Исходные номера не меняются."""
import re,sys,os,csv
HERE=os.path.dirname(os.path.abspath(__file__)); APP=os.path.join(HERE,'../../app/src/main')
SPELL='arrows clone earthquake fireball freeze giant-snowball goblin-barrel goblin-curse graveyard lightning mirror poison rage rocket royal-delivery the-log tornado vines void zap barbarian-barrel axe'.split()
TOWER='king-tower queen-tower cannoneer-tower dagger-duchess-tower royal-chef'.split(); UI='clock elixir bomb dirt terry warmth hog-rider-shadow rocket-silo'.split()
BUILD='barbarian-hut bomb-tower cannon elixir-collector goblin-cage goblin-drill goblin-hut inferno-tower mortar tesla tombstone x-bow'.split()
UNIT={'mini-pekka':'minipekka','goblin-brawler':'brawler','elixir-golem-big':'elixir_golem_large','elixir-golem-mid':'elixir_golem_medium','elixir-golem-small':'elixir_golem_small','phoenix-big':'phoenix_large','phoenix-egg':'phoenix_egg','phoenix-small':'phoenix_small','x-bow':'x_bow'}
# войско → карта, которая его ставит, когда имя карты другое
CARD={'skeleton':'skeletons','goblin':'goblins','spear-goblin':'spear_goblins','minion':'minions','bat':'bats','archer':'archers','barbarian':'barbarians','guard':'guards','zappy':'zappies','royal-hog':'royal_hogs','royal-recruit':'royal_recruits','wall-breaker':'wall_breakers','elite-barbarian':'elite_barbarians','skeleton-dragon':'skeleton_dragons','rascal-boy':'rascals','rascal-girl':'rascals','x-bow':'xbow','elixir-collector':'collector','barbarian-barrel':'barb_barrel','giant-snowball':'snowball','the-log':'log','hog-rider':'hog','phoenix-big':'phoenix','elixir-golem-big':'elixir_golem','skeleton-army':'skeleton_army'}
def names(readme):
    out=[]
    for a,b in re.findall(r"^\s+'?(\d+)'?: (\S+)\s*$",open(readme,encoding='utf8').read(),re.M):
        if int(a)!=len(out): break
        out.append(b.strip("'"))
    return out
def units(): s=open(os.path.join(APP,'java/com/mergetacticsai/live/Names.kt'),encoding='utf8').read(); return re.search(r'val UNITS = "(.*?)"\.split',s,re.S)[1].split(' ')
def cards(): return {l[2:].split('|')[0] for f in ('duel/cards.txt','live/cards_extra.txt') for l in open(os.path.join(APP,'assets',f),encoding='utf8') if l[:2]=='C '}
def row(i,n,U,K):
    m=re.match(r'(.*?)-(evolution|hero)$',n); base,form=(m[1],'evo' if m[2]=='evolution' else 'hero') if m else (n,'base')
    kind='none' if n=='drop' else 'spell' if base in SPELL else 'tower' if base in TOWER else 'ui' if base in UI else 'building' if base in BUILD else 'unit'
    u=UNIT.get(base,base.replace('-','_')); u=u if u in U and kind in('unit','building','spell') else ''; c=CARD.get(base,base.replace('-','_')); c=c if c in K else ''
    if kind in('none','tower','ui'): form='-'; c=''
    return dict(id=i,name=n,base=base,form=form,kind=kind,unit=u,card=c)
def table(readme): U,K=set(units()),cards(); return [row(i,n,U,K) for i,n in enumerate(names(readme))]
if __name__=='__main__':
    T=table(sys.argv[1]); w=csv.DictWriter(open(os.path.join(HERE,'classes.csv'),'w',newline='',encoding='utf8'),T[0].keys()); w.writeheader(); w.writerows(T)
    open(os.path.join(APP,'assets/live/classes.txt'),'w',encoding='utf8').write('# номер|имя в наборе|основа|вид|что это|войско|карта — собрано tools/data/classes.py\n'+''.join('|'.join(str(v) for v in t.values())+'\n' for t in T))
    from collections import Counter
    print(len(T),Counter(t['kind'] for t in T),Counter(t['form'] for t in T)); print('войска без имени в приложении:',[t['name'] for t in T if t['kind'] in('unit','building') and not t['unit']]); print('войска без карты:',[t['name'] for t in T if t['kind'] in('unit','building') and not t['card'] and t['form']=='base'])
