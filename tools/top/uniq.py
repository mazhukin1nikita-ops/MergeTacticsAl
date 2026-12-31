import sys;sys.path.insert(0,'/home/claude/w/top')
from parse import *
P=set()
for k,b in B.items():
    for r in b:
        m=re.search(r't=(\d+)s',r['ссылка']); t=int(m[1]); a=r['чем_ответил_игрок']
        if a=='не ответил': continue
        ps=r['где_поставил'].split(' / ');ds=r['через_сколько_секунд'].split(' / ')
        for i,x in enumerate(a.split(' + ')):
            n=re.sub(r' \(.*| в другую.*','',x); d=int(ds[i]) if i<len(ds) and ds[i].isdigit() else 0; p=(ps[i] if i<len(ps) else '?').split(' (')[0]
            if not any(q[0]==k and q[2]==n and abs(q[1]-t-d)<=3 for q in P): P.add((k,t+d,n,p))
for r in H:
    k={'SoTired vs Sultan Majed':'1','YersonCz vs Digio':'2','YersonCz vs Ardentoas19':'3'}[r['бой']]; t=int(re.search(r't=(\d+)s',r['ссылка'])[1])
    if not any(q[0]==k and q[2]=='Всадник на кабане' and abs(q[1]-t)<=3 for q in P): P.add((k,t,'Всадник на кабане',r['где_поставил']))
L={'1':294/60,'2':273/60,'3':288/60}; T=sum(L.values()); c=C.Counter(q[2] for q in P)
for n,v in c.most_common(): print(n,v,'в минуту %.2f'%(v/T),{k:sum(q[2]==n and q[0]==k for q in P) for k in L})
q=[p for *_,n,p in P if n=='Пушка' and ',' in p]; xs=[int(a.split(',')[0]) for a in q]; ys=[33-int(a.split(',')[1]) for a in q]
print('Пушка: середина x 7..12:',sum(7<=x<=12 for x in xs),'из',len(q),'ряд от своего края',C.Counter(ys))
