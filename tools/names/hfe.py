import numpy as np,torch,sys; from bench_m import *; from gen import NONE
from collections import Counter
torch.set_num_threads(2); M=np.load('M25.npz'); X=np.load('X25.npy',mmap_mode='r'); N=M['names']; mode=sys.argv[1]; te=np.nonzero((M['J']==0)&((M['V']%5==0)|(mode=='all')))[0]; R={}
for n in sys.argv[2:]:
    m=Plain(104); m.load_state_dict(torch.load(n)); m.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(te),256): o.append(m(torch.from_numpy(X[te[i:i+256]].copy()).permute(0,3,1,2).float()/255).argmax(1).numpy())
    R[n]=np.concatenate(o)==M['Y'][te]
L=N[M['L'][te]]; tr=np.array(['hero' if l.endswith('-hero') else 'evo' if l.endswith('-evolution') else 'none' if y==NONE else 'base' for l,y in zip(L,M['Y'][te])])
for n,r in R.items(): print(n,len(te),'всего %.3f'%r.mean(),{k:(round(float(r[tr==k].mean()),3),int((tr==k).sum())) for k in('base','hero','evo','none')},'среднее по классам %.3f'%np.mean([r[L==l].mean() for l in set(L.tolist())]))
r0=list(R.values()); c=Counter(L.tolist())
for g in ('hero',): print(g,[(l,n)+tuple(round(float(r[L==l].mean()),2) for r in r0) for l,n in c.most_common() if l.endswith('-'+g)])
for l in ('x-bow','mortar','golem','miner','monk','lava-hound','elixir-collector','mega-minion','barbarian-hut','ice-wizard','electro-wizard','berserker','valkyrie','princess','tesla','cannon','sparky','lumberjack','magic-archer','hunter','executioner'):
    if c[l]: print(l,c[l],[round(float(r[L==l].mean()),2) for r in r0],end='; ')
