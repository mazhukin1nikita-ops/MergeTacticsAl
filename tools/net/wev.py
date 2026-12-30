# Поле в просчёте бота против разметки. args: файлы Rep9
import sys,json,collections,importlib
SIMN={}
import re
s=open('/home/claude/w/MergeTacticsAI/app/src/main/java/com/mergetacticsai/live/Names.kt').read(); z=re.search(r'val SIM = \("(.*?)"\)\.split',s,re.S)[1].replace('" +\n','').replace('"','').split(); SIMN=dict(zip(z[::2],z[1::2]))
G={'Goblin':'Goblin_Stab','BarrelGoblin':'Goblin_Stab'}
TR={}
for b in ('12','13','14'):
    m=importlib.import_module('truth'+b); D=collections.defaultdict(list)
    for f,s_,x,y,n,_ in m.truth():
        if n!='none': D[f].append((s_,x,y,SIMN.get(n,n)))
    TR['b'+b]=D
for fn in (sys.argv[1:] if __name__=="__main__" else []):
    R=collections.defaultdict(lambda:[0,0,0,0]); gh=collections.Counter(); ms=collections.Counter()
    for l in open(fn):
        d=json.loads(l); t=TR.get(d['b'],{}).get(d['f'])
        if t is None: continue
        U=d['units']
        for s in (0,1):
            used=set(); r=R[(d['b'],s)]; rr=R[('все',s)]
            for _,x,y,n in [q for q in t if q[0]==s]:
                c=sorted((((u[1]-x)**2+(u[2]-y)**2)**.5+(0 if G.get(u[3],u[3])==n else 1.),i) for i,u in enumerate(U) if u[0]==s and i not in used)
                if c and c[0][0]<3.2 and G.get(U[c[0][1]][3],U[c[0][1]][3])==n: used.add(c[0][1]); r[0]+=1; rr[0]+=1
                elif c and c[0][0]<3.2: used.add(c[0][1]); r[3]+=1; rr[3]+=1
                else: r[1]+=1; rr[1]+=1; ms[(s,n)]+=1
            for i,u in enumerate(U):
                if u[0]==s and i not in used and all(((q[1]-u[1])**2+(q[2]-u[2])**2)**.5>2.5 for q in t if q[0]==s): r[2]+=1; rr[2]+=1; gh[(s,u[3])]+=1
    print(fn)
    for k in sorted(R): r=R[k]; n=r[0]+r[1]+r[3]; print('  ',k[0],'свои ' if k[1]==0 else 'чужие','верно %.0f%%, чужое имя %.0f%%, пропущено %.0f%%, призраков на одно настоящее %.2f'%(100*r[0]/n,100*r[3]/n,100*r[1]/n,r[2]/n),'(%d)'%n)
    print('   призраки',gh.most_common(9)); print('   пропуски',ms.most_common(8))
