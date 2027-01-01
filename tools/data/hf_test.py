import sys,numpy as np,torch; from bench_m import *; from pdata import *
from collections import Counter
torch.set_num_threads(2); part=sys.argv[1]; A,O,Y,S,H=load(); te=np.nonzero(S==part)[0]; X=mid(A,O,te); form=np.array([c['form'] for c in CL])[H[te]]; nm=np.array([c['name'] for c in CL])[H[te]]; print(part,'вырезок',len(te),'войск',int((Y[te]!=NONE).sum())); R={}
for n in sys.argv[2:]:
    d=torch.load(n); K=d['o.weight'].shape[0]; m=Plain(K); m.load_state_dict(d); m.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(X),256): o.append(m(torch.from_numpy(X[i:i+256]).permute(0,3,1,2).float()/255).argmax(1).numpy())
    a=np.concatenate(o); r=a==Y[te]; R[n]=r; u=Y[te]!=NONE; print('%-10s войска %.3f | обычные %.3f эво %.3f герои %.3f | «не войско» %.3f | среднее по классам %.3f'%(n,r[u].mean(),r[u&(form=='base')].mean(),r[form=='evo'].mean(),r[form=='hero'].mean(),r[~u].mean(),np.mean([r[nm==c].mean() for c in set(nm[u])])))
if len(R)>1:
    a,b=[R[n] for n in (sys.argv[2],sys.argv[-1])]; u=Y[te]!=NONE; c=Counter(nm[u]); q=[(b[nm==k].mean()-a[nm==k].mean(),k,n) for k,n in c.items() if n>=12]; q.sort(); print('хуже',[(k,n,round(float(d),2)) for d,k,n in q[:8]]); print('лучше',[(k,n,round(float(d),2)) for d,k,n in q[-10:]]); bad=[(k,n,round(float(b[nm==k].mean()),2)) for k,n in c.items() if n>=12]; bad.sort(key=lambda z:z[2]); print('слабые',bad[:14])
