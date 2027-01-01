# метки для вырезок: имя войска берём из судьи, который повторил тот же бой; место — из нашего же зрения
import re,sys,json,numpy as np; sys.path.insert(0,'/tmp')
from myplays import load,sec
from collections import Counter
S2N={'HogRider':'hog_rider','Musketeer':'musketeer','IceGolemite':'ice_golem','IceSpirits':'ice_spirit','Skeleton':'skeleton','Cannon':'cannon','Knight':'knight','MiniPekka':'minipekka','MegaKnight':'mega_knight','Wizard':'wizard','Valkyrie':'valkyrie','Firecracker':'firecracker','RoyalGiant':'royal_giant','RoyalHog':'royal_hog','Witch':'witch','Bat':'bat','GiantSkeleton':'giant_skeleton','BarbarianKing':'barbarian_king','Xbow':'x_bow','Tesla':'tesla','Archer':'archer','ElectroSpirit':'electro_spirit','InfernoTower':'inferno_tower','Princess':'princess','Goblin':'goblin','Goblin_Stab':'goblin','BarrelGoblin':'goblin','SpearGoblin':'spear_goblin'}
LIM={'b21':34,'b23':105,'b24':178,'b25':178,'b26':112,'b27':14,'b28':180,'b29':74}
def spots(b,lab='D'):
    o,P,H=load(b); F={}
    for l in open('/home/claude/w/%s/battle.txt'%b,encoding='utf8'):
        m=re.match(r'\[(.{12})\] f(\d+) \| ВИЖУ (.*)',l)
        if m:
            e=re.search(r'"eyes":(\d+)',m[3]); F[int(m[2])]=sec(m[1])-(int(e[1])/1000 if e else .2)-o
    cur=None
    for l in open('/tmp/r11_%s%s.txt'%(b,lab),encoding='utf8'):
        m=re.match(r'f(\d+) ',l)
        if m: cur=int(m[1]); continue
        if 'отметки:' in l and cur in F:
            yield cur,F[cur],[(1 if q[1] else 0,q[2],float(q[3]),float(q[4]),int(q[5])) for q in re.finditer(r'(В:)?([a-z_]+)\(([-\d.]+),([-\d.]+)\)(-?\d)',l)]
def truth(b):
    T={}
    for l in open('/tmp/tr_%s.txt'%b):
        z=l.split(); T[float(z[0])]=[(int(q.split(':')[0]),q.split(':')[1],float(q.split(':')[2]),float(q.split(':')[3])) for q in z[2:]]
    return T
def label(b,lab='D'):
    T=truth(b); K=np.array(sorted(T)); out=[]
    for f,t,L in spots(b,lab):
        if t>LIM[b] or t<5: continue
        near=[k for k in K if abs(k-t)<=.8]
        for s,n,x,y,mk in L:
            # кто из войск этой стороны был здесь в ближайшую секунду
            C={}
            for k in near:
                for q in T[k]:
                    if q[0]==s: d=np.hypot(q[2]-x,q[3]-y); C[q[1]]=min(C.get(q[1],99),d)
            z=sorted((d,k) for k,d in C.items()); far=min([np.hypot(q[2]-x,q[3]-y) for k in near for q in T[k]] or [99])
            if z and z[0][0]<1.3 and (len(z)<2 or z[1][0]>2.6): out.append((f,t,s,x,y,mk,n,S2N.get(z[0][1],'?')))
            elif far>4.5: out.append((f,t,s,x,y,mk,n,'none'))
    return out
if __name__=='__main__':
    A=Counter(); ok=Counter()
    for b in sys.argv[1:] or LIM:
        R=label(b); c=Counter((r[7]) for r in R); g=sum(r[6]==r[7] for r in R if r[7]!='none'); n=sum(r[7]!='none' for r in R); print(b,'вырезок',len(R),'с именем',n,'сеть права %.0f%%'%(100*g/max(1,n)),'пустых',c['none'])
        for r in R: A[r[7]]+=1; ok[r[7]]+=r[6]==r[7]
    for k,v in A.most_common(): print('  %-15s %4d верно %3.0f%%'%(k,v,100*ok[k]/v))
