import sys; A=sys.argv[1:]; sys.argv=['x']; sys.path.insert(0,'/tmp')
import fld,numpy as np
R={a:[] for a in A}; names=None
for b in ['b23','b24','b25','b26','b28','b29']:
    T=fld.truth(b); K=np.array(sorted(T)); D=[]; last={}
    for t in K:
        for q in T[t]:
            if q[0]!=1 or q[1] not in fld.BIG: continue
            pv=[p for p in last.get(q[1],[]) if t-p[0]<1.6 and np.hypot(p[1]-q[2],p[2]-q[3])<4]
            if not pv and t<fld.LIM.get(b,999)-3: D.append((t,q[1],q[2],q[3]))
            last.setdefault(q[1],[]).append((t,q[2],q[3]))
    for a in A:
        F=[(t,U) for t,U,l in fld.frames(b,'/tmp/r11_%s'+a+'.txt')]
        for (t0,n,x,y) in D:
            d=next((t-t0 for t,U in F if t>t0-1.5 and any(u[0]==1 and u[1]==n and np.hypot(u[2]-x,u[3]-y)<2+2*max(0,t-t0) for u in U)),None)
            R[a].append(99 if d is None or d>6 else d)
for a in A: v=np.array(R[a]); ok=v<99; print(a,'выходов',len(v),'заметил за 6 с',ok.sum(),'через сколько: медиана %.2f среднее %.2f'%(np.median(v[ok]),v[ok].mean()),'за 1 с %d, за 2 с %d'%((v<1).sum(),(v<2).sum()))
