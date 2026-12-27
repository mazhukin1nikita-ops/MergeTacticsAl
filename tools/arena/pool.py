import re,collections,math,sys
import os
D=os.environ.get('RECS','.')+'/'  # папка с записями m7…m11
sim=open('app/src/main/java/com/mergetacticsai/map/Simulator.kt').read()
C={};
for m in re.finditer(r'Troop\("(\w+)", (\d), T\.\w+, T\.\w+([^\n]*)',sim):
    if 'quest = true' not in m[3]: C[m[1]]=int(m[2])
P=list(C); S=[]
for M in ('m7','m8','m9','m10','m11'):
    prev=None
    for l in open(D+M+'/timeline.txt'):
        m=re.search(r'\| ВИЖУ р(\d).*?магазин: (.*?) \| руки: (.*?) \| смел',l)
        if not m: continue
        shop=[re.sub(r'[\d+\-↑]+$','',c) for c in m[2].split(', ')]
        if shop==prev or any(c not in C for c in shop): continue
        prev=shop; own=collections.Counter()
        for u in m[3].split(', '):
            r=re.search(r'=(\w+?)(\*+)(!?)$',u.strip())
            if r and r[1] in C: own[r[1]]+=2**(len(r[2])-1)
        S.append((int(m[1]),shop,own))
print(len(S),'магазинов, войск',len(P))
def ll(N,al,by=None):
    t=0
    for rd,shop,own in S:
        T=sum(own.values()); a=al*T/24
        w={p:max(.05,(N[C[p]] if isinstance(N,dict) else N)-own.get(p,0)-a) for p in P}
        s=sum(w.values()); used=[]
        # порядок трёх карточек: выборка без возвращения
        q=s
        for c in shop: t+=math.log(w[c]/q); q-=w[c]
    return t
base=ll(1e6,0); print('равновероятно %.1f'%base)
for al in(0,1,2,3):
    b=max((ll(N,al),N) for N in [x/2 for x in range(12,120)]); print('чужих копий на войско x%d: лучший запас %.1f, прирост логправдоподобия %.1f'%(al,b[1],b[0]-base))
# запас зависит от цены
import itertools
cost=collections.Counter(); 
for _,s,_ in S:
    for c in s: cost[C[c]]+=1
print({k:(v, round(v/(3*len(S))*24/sum(1 for p in P if C[p]==k),2)) for k,v in sorted(cost.items())})
N={2:14,3:14,4:14,5:14}
for it in range(4):
    for k in N: N[k]=max((ll({**N,k:v},2),v) for v in range(6,40))[1]
print('по цене',N,'прирост %.1f'%(ll(N,2)-base))
print('профиль: ',{(N,al):round(ll(N,al)-base,1) for al in(0,.5,1,1.5) for N in(8,9,10,11,12,14,16)})
mx=collections.Counter()
for rd,shop,own in S:
    for k,v in own.items(): mx[k]=max(mx[k],v)
print('максимум копий на руках',mx.most_common(8)); 
seen=[(own[c],c) for rd,shop,own in S for c in shop if own.get(c,0)>=6]; print('карточка выпала, когда на руках уже 6+ копий:',collections.Counter(seen))
