# точность на вырезках из боёв с тренером. args: модель… ; делим на старые промахи и остальное
import sys,numpy as np,torch; from bench_m import *; from gen import IX,NONE; from collections import Counter,defaultdict
IX=dict(IX,barbarian_king=101); inv={v:k for k,v in IX.items()}; inv[NONE]='none'; torch.set_num_threads(2); D=np.load('D30.npz'); k=D['M'][:,2]==0; X=D['X'][k];Y=D['Y'][k];M=D['M'][k]
TE=((M[:,0]==25)|(M[:,0]==29)|((M[:,0]==28)&(M[:,1]>=100)))
for n in sys.argv[1:]:
    d=torch.load(n); m=Plain(d['o.weight'].shape[0]); m.load_state_dict(d); m.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(X),256): o.append(m(torch.from_numpy(X[i:i+256].copy()).permute(0,3,1,2).float()/255).argmax(1).numpy())
    p=np.concatenate(o); r=p==Y
    for nm,q in(('b29',M[:,0]==29),('b25',M[:,0]==25),('b28 конец',(M[:,0]==28)&(M[:,1]>=100)),('остальное',~TE)):
        pr=q&(Y!=NONE); ng=q&(Y==NONE); print(n,nm,'войска %.3f (%d) | спорные %.3f (%d) | пустые отброшены %.3f (%d) | войско принято за пустоту %.3f'%(r[pr].mean(),pr.sum(),r[pr&(M[:,3]>0)].mean(),(pr&(M[:,3]>0)).sum(),r[ng].mean(),ng.sum(),(p[pr]==NONE).mean()))
    c=defaultdict(lambda:[0,0])
    for a,b in zip(Y[TE],r[TE]): c[a][0]+=1; c[a][1]+=b
    print('   ',' '.join('%s %d/%d'%(inv[a],v[1],v[0]) for a,v in sorted(c.items(),key=lambda z:z[1][1]/z[1][0])[:16]))
