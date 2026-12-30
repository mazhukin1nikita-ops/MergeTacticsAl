import json,re,collections,mont2
from truth12 import truth
RU={}
for f in ('duel/cards.txt','live/cards_extra.txt'):
    for l in open('/home/claude/w/MergeTacticsAI/app/src/main/assets/'+f,encoding='utf-8'):
        if l[:2]=='C ': z=l[2:].split('|'); RU[z[1]]=z[0]
N={'hog':'hog_rider','archers':'archer','skeletons':'skeleton','royal_hogs':'royal_hog','elite_barbarians':'elite_barbarian'}
T=collections.defaultdict(list); [T[f].append((s,x,y,n)) for f,s,x,y,n,_ in truth()]
def score(units,skip=()):
    ok=tot=miss=ghost=all_=0; c=collections.Counter(); gh=collections.Counter()
    for f,t in T.items():
        U=units.get(f)
        if U is None: continue
        used=set()
        for s,x,y,n in t:
            if n=='none': continue
            q=sorted((((u[1]-x)**2+(u[2]-y)**2)**.5,i) for i,u in enumerate(U) if u[0]==s and i not in used); near=[i for d,i in q if d<1.8]
            if not near: miss+=1; continue
            i=next((i for i in near if U[i][3]==n),near[0]); used.add(i); tot+=1; ok+=U[i][3]==n
            if U[i][3]!=n: c[(n,U[i][3])]+=1
        for i,u in enumerate(U):
            all_+=1
            if i not in used and all(((u[1]-x)**2+(u[2]-y)**2)**.5>2.2 for s,x,y,n in t if n!='none'): ghost+=1; gh[(u[0],u[3])]+=1
    print('видно %.0f%%, имя верно %.0f%% (из %d), лишних %.0f%% отметок'%(100*tot/(tot+miss),100*ok/tot,tot,100*ghost/max(1,all_)),c.most_common(7),gh.most_common(6))
P={}
for l in open('/home/claude/w/b12/battle.txt',encoding='utf-8'):
    i=l.find('ВИЖУ {')
    if i<0: continue
    j=json.loads(l[i+5:]); f=int(l.split('] ')[1].split(' |')[0][1:]); P[f]=[(s,x,y,N.get(RU.get(n,n),RU.get(n,n))) for s,x,y,n in j['units']]
if __name__=='__main__':
    print('телефон:'); score(P)
    for m in ('n432','n440'):
        try: Q={json.loads(l)['f']:[(t[1],t[2],t[3],t[5]) for t in json.loads(l)['tracks'] if t[4] and t[7]<.3] for l in open('/tmp/q_%s_b12.jsonl'%m)}
        except FileNotFoundError: continue
        print(m); score(Q)
