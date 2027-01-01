import sys,numpy as np,torch; from bench_m import *; from gen import IX; from collections import Counter
torch.set_num_threads(1); X=np.load('X27.npy');Y=np.load('Y27.npy');J=np.load('J27.npy');S=np.load('S27.npy'); k=J==0; inv={v:a for a,v in IX.items()}; X=X[k];Y=Y[k];S=S[k]
for n in sys.argv[1:]:
    d=torch.load(n); m=Plain(d['o.weight'].shape[0]); m.load_state_dict(d); m.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(X),256): o.append(m(torch.from_numpy(X[i:i+256].copy()).permute(0,3,1,2).float()/255).argmax(1).numpy())
    p=np.concatenate(o); r=p==Y; print(n,'всего %.3f соперник %.3f своё %.3f'%(r.mean(),r[S==1].mean(),r[S==0].mean()),{('с:' if s else 'м:')+inv[c]:round(float(r[(Y==c)&(S==s)].mean()),2) for s in(1,0) for c in sorted(set(Y[S==s]))})
    for c,s in (('knight',0),('wizard',1)): q=(Y==IX[c])&(S==s); print('   ',c,Counter(inv.get(int(a),int(a)) for a in p[q]).most_common(6))
