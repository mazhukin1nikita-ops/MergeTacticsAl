import re,collections,math,itertools
sim=open('app/src/main/java/com/mergetacticsai/map/Simulator.kt').read()
C={}
for m in re.finditer(r'Troop\("(\w+)", (\d), T\.\w+, T\.\w+([^\n]*)',sim):
    if 'quest = true' not in m[3]: C[m[1]]=int(m[2])
print({k:[p for p in C if C[p]==k] for k in (2,3,4,5)})
S=[]; mx=collections.defaultdict(list); offer=[]
for M in ['m7','m8','m9','m10','m11','m13','m14','m15','m16','m17','m18']:
    prev=None
    for l in open(M+'/timeline.txt',encoding='utf8'):
        m=re.search(r'\| ВИЖУ р(\d).*?магазин: (.*?) \| руки: (.*?) \| смел',l)
        if m:
            shop=[re.sub(r'[\d+\-↑]+$','',c) for c in m[2].split(', ')]
            own=collections.Counter()
            for u in m[3].split(', '):
                r=re.search(r'=(\w+?)(\*+)(!?)$',u.strip())
                if r and r[1] in C: own[r[1]]+=2**(len(r[2])-1)
            if shop==prev or any(c not in C for c in shop): continue
            prev=shop
            S.append((M,int(m[1]),shop,own))
        b=re.search(r'ИТОГ БОЯ р(\d).*?свои: (.*?) \| соперник: (.*)',l)
        if b:
            t=collections.Counter(); 
            for u in re.findall(r'(\w+?)(\d)\.\d\d',b[2]+','+b[3]):
                if u[0] in C: t[u[0]]+=2**(int(u[1])-1)
            for k,v in t.items(): mx[C[k]].append((v,k,M,b[1]))
print(len(S),'магазинов')
for c in (2,3,4,5): print('цена',c,'поля двоих, максимум копий:',sorted(mx[c],reverse=True)[:7])
# карточка в магазине + на руках
for c in (2,3,4,5):
    x=collections.Counter()
    for M,r,sh,own in S:
        for t in sh:
            if C[t]==c: x[own.get(t,0)+1]+=1
    print('цена',c,'на руках+в магазине:',sorted(x.items()))
def ll(N,al):
    t=0
    for M,rd,shop,own in S:
        T=sum(own.values()); a=al*T/24
        w={p:max(.03,N[C[p]]-own.get(p,0)-a) for p in C}
        q=sum(w.values())
        for c in shop: t+=math.log(w[c]/q); q-=w[c]
    return t
base=ll({k:1e6 for k in (2,3,4,5)},0)
for N in [(8,6,4,4),(8,8,8,8),(10,10,10,10),(12,12,12,12),(16,12,8,8),(12,9,7,7),(16,16,16,16)]:
    print(N,[round(ll(dict(zip((2,3,4,5),N)),al)-base,1) for al in (0,.5,1,2)])
best=max(((ll(dict(zip((2,3,4,5),n)),al)-base,n,al) for n in itertools.product((6,8,10,12,16,20),(5,6,8,10,12,16),(4,5,6,8,10,14),(4,5,6,8,10,14)) for al in (0,1)),key=lambda z:z[0]); print('лучший',best)
cnt=collections.Counter(C[c] for _,_,s,_ in S for c in s); n=sum(cnt.values()); print({c:(round(cnt[c]/n,3),'войск',sum(1 for p in C if C[p]==c),'на войско x',round(cnt[c]/n*len(C)/sum(1 for p in C if C[p]==c),2)) for c in (2,3,4,5)})
print('--- доля от равномерного шанса: цена, копий на руках, раунды')
for lo,hi in ((1,3),(4,8),(1,8)):
  for c in (2,3,4,5):
    e=collections.Counter(); o=collections.Counter()
    for M,r,sh,own in S:
        if not lo<=r<=hi: continue
        for p in C:
            if C[p]==c: e[own.get(p,0)]+=.125; o[own.get(p,0)]+=p in sh
    print('р%d-%d цена %d'%(lo,hi,c),{k:'%d/%.0f=%.2f'%(o[k],e[k],o[k]/e[k]) for k in sorted(e) if e[k]>3})
def lm(N,al,mode):
    """mode 0: шанс ~ остатку; 1: равномерно среди тех, что остались; остаток других игроков — пуассон."""
    t=0
    for M,rd,shop,own in S:
        T=sum(own.values()); a=al*T/24*1.0
        w={}
        for p in C:
            left=N[C[p]]-own.get(p,0)
            if mode==0: w[p]=max(.02,left-a)
            else:
                # P(чужие копии < left), чужие ~ Пуассон(a)
                s=0; q=math.exp(-a); 
                for j in range(max(0,int(left))): s+=q; q*=a/(j+1)
                w[p]=max(.02,s)
        z=sum(w.values())
        for c in shop: t+=math.log(w[c]/z); z-=w[c]
    return t
b0=lm({k:99 for k in (2,3,4,5)},0,1)
for N in [(8,6,4,4),(8,6,5,4),(8,6,6,6),(8,8,8,8),(10,8,6,6),(12,12,12,12)]:
    d=dict(zip((2,3,4,5),N)); print(N,'равномерно среди оставшихся',[round(lm(d,al,1)-b0,1) for al in (0,.5,1,2,3)])
