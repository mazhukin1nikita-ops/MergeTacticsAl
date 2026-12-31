# те же мерки, что у таблиц топов, по журналу стенда: v k сторона мс карта x y эл мойЛ мойП егоЛ егоП мойК егоК
import sys,collections as C,statistics as S
f=sys.argv[1]; D=C.defaultdict(list)
for l in open(f):
    z=l.split(); D[(z[0],z[1])].append((z[2]=='я',int(z[3])/1000,z[4],int(z[5]),int(z[6]),int(z[7]),[int(q) for q in z[8:14]]))
el=[];pl=C.Counter();un=C.Counter();tot=C.Counter();dl=C.defaultdict(list);ans=C.defaultdict(C.Counter);pos=C.defaultdict(C.Counter);hd=[];used=C.Counter();T=0
for k,m in D.items():
    T+=m[-1][1]
    for i,(me,t,c,x,y,e,h) in enumerate(m):
        if me:
            pos[c][(x,y)]+=1; used[c]+=1
            if c=='hog':
                el.append(e);pl[(x,y)]+=1
                a=[q for q in m if q[1]<=t]; b=next((q for q in m if q[1]>=t+13),None)
                if b: hd.append((max(0,h[2]-b[6][2])+max(0,h[3]-b[6][3])+max(0,h[5]-b[6][5]),x))
        else:
            tot[c]+=1; r=[q for q in m if q[0] and t+.3<q[1]<=t+5]
            if not r: un[c]+=1
            else: dl[c].append(r[0][1]-t); [ans[c].update([q[2]]) for q in r]
n=len(D); print('боёв',n,'минут',round(T/60)); print('Хогов',len(el),'в минуту %.2f'%(len(el)/T*60),'эликсир медиана',S.median(el),sorted(C.Counter(el).items()),'места',pl.most_common(12)); print('урон за 13 с после Хога (все карты)',round(S.mean(a for a,_ in hd)),'край',round(S.mean([a for a,x in hd if x in(1,2,17,18)] or [0])))
for c,q in tot.most_common(26): print(f'{c}: {q}, 5 с без карт {un[c]/q:.2f}, задержка {S.median(dl[c]) if dl[c] else 0:.1f}, {ans[c].most_common(5)}')
for c,p in pos.items(): print(c,used[c],'в минуту %.2f'%(used[c]/T*60),p.most_common(10))
