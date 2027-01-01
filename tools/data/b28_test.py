import sys,numpy as np,torch; from bench_m import *; from gen import IX; from collections import Counter
IX=dict(IX,barbarian_king=101); torch.set_num_threads(2); D=np.load('D28.npz'); k=D['J']==0; X=D['X'][k];Y=D['Y'][k];S=D['S'][k];V=D['V'][k]; inv={v:a for a,v in IX.items()}
for n in sys.argv[1:]:
    d=torch.load(n); m=Plain(d['o.weight'].shape[0]); m.load_state_dict(d); m.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(X),256): o.append(m(torch.from_numpy(X[i:i+256].copy()).permute(0,3,1,2).float()/255).argmax(1).numpy())
    p=np.concatenate(o); r=p==Y; print(n,'всего %.3f соперник %.3f своё %.3f эво-кабаны %.3f'%(r[V==0].mean(),r[(S==1)&(V==0)].mean(),r[S==0].mean(),r[V==1].mean()),Counter(inv.get(int(a),int(a)) for a in p[V==1]).most_common(6)); print({('с:' if s else 'м:')+inv[c]:round(float(r[(Y==c)&(S==s)&(V==0)].mean()),2) for s in(1,0) for c in sorted(set(Y[(S==s)&(V==0)]))})
