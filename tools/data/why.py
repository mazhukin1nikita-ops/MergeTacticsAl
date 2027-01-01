import sys; lab=sys.argv[1]; sys.argv=['x']; sys.path.insert(0,'/tmp')
import fld; from lab30 import spots
import numpy as np; from collections import Counter,defaultdict
MAP=dict(Wizard='wizard',Firecracke='firecracker',Princess='princess',Knight='knight',Valkyrie='valkyrie',RoyalGiant='royal_giant',MegaKnight='mega_knight',Witch='witch',HogRider='hog_rider',Musketeer='musketeer',IceGolemit='ice_golem')
R=defaultdict(Counter); ex=defaultdict(list)
for b in ['b23','b24','b25','b26','b28','b29']:
    T=fld.truth(b); K=np.array(sorted(T)); S={f:L for f,t,L in spots(b,lab)}
    for t,U,l in fld.frames(b,'/tmp/r11_%s'+lab+'.txt'):
        if t>min(K[-1]-2,fld.LIM.get(b,999)): break
        f=int(l.split()[0][1:])
        for q in T[K[np.argmin(abs(K-t))]]:
            if q[1] not in MAP: continue
            k=(q[0],q[1]); near=[u for u in U if u[0]==q[0] and abs(u[2]-q[2])<3 and abs(u[3]-q[3])<3.2]; L=S.get(f,[]); net=[x for x in L if abs(x[2]-q[2])<3 and abs(x[3]-q[3])<3.2]
            if any(u[1]==q[1] for u in near): R[k]['верно']+=1; continue
            right=[x for x in net if x[0]==q[0] and x[1]==MAP[q[1]]]; rs=[x for x in net if x[0]!=q[0] and x[1]==MAP[q[1]]]
            z='сеть видит, память нет' if right else 'сторона не та' if rs else 'сеть: другое имя' if any(x[0]==q[0] for x in net) else 'никого рядом'
            R[k][z]+=1; ex[(k,z)].append((b,f,round(t),round(q[2],1),round(q[3],1),[(x[0],x[1],x[2],x[3]) for x in net][:3],[(u[1],round(u[2],1),round(u[3],1)) for u in near][:2]))
for k in sorted(R,key=lambda k:-sum(R[k].values())): print(k,sum(R[k].values()),dict(R[k]))
for k,z in [((1,'Firecracke'),'никого рядом'),((1,'Wizard'),'никого рядом'),((1,'Wizard'),'сеть видит, память нет'),((1,'Firecracke'),'сеть видит, память нет'),((1,'Princess'),'никого рядом'),((1,'RoyalGiant'),'никого рядом'),((0,'HogRider'),'сеть видит, память нет')]:
    print('---',k,z); [print('  ',e) for e in ex[(k,z)][:9]]
print('=== другое имя')
C=Counter()
for (k,z),L in ex.items():
    if z=='сеть: другое имя':
        for e in L:
            for x in e[5]:
                if x[0]==k[0]: C[(k,x[1],e[0])]+=1
for a,n in C.most_common(28): print(n,a)
for e in ex[((1,'Wizard'),'сеть: другое имя')]: print('  ',e)
import pickle; pickle.dump({k:[(e[0],e[1],e[3],e[4]) for e in L] for k,L in ex.items()},open('/tmp/why.pkl','wb'))
