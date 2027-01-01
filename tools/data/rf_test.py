# сети имён на наборах Roboflow. rf_test.py часть сеть…
import sys,numpy as np,torch; from bench_m import *; from rf_data import *; from pdata import CL; from collections import Counter,defaultdict
torch.set_num_threads(3); part=sys.argv[1]
def run(n,X):
    d=torch.load(n); m=Plain(d['o.weight'].shape[0]); m.load_state_dict(d); m.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(X),256): o.append(m(torch.from_numpy(X[i:i+256]).permute(0,3,1,2).float()/255).argmax(1).numpy())
    return np.concatenate(o)
for src in ('rf_char','rf_enemy'):
    X,y,s,k,I=rf(src); j=np.nonzero(k&((s==part)|(part=='all')))[0]; Z=np.ascontiguousarray(X[j][:,13:85,13:85]); nm=np.array([I[i][3] for i in j]); form=np.array([CL[I[i][2]]['form'] for i in j]); P=[run(n,Z) for n in sys.argv[2:]]
    print(src,part,'вырезок',len(j),' | '.join('%s: все %.3f обычные %.3f эво %.3f по классам %.3f'%(n,(p==y[j]).mean(),(p==y[j])[form=='base'].mean(),(p==y[j])[form=='evo'].mean(),np.mean([(p==y[j])[nm==c].mean() for c in set(nm)])) for n,p in zip(sys.argv[2:],P)))
    if len(P)==1:
        from gen import IX; inv={v:a for a,v in IX.items()}; e=Counter((nm[i],inv.get(int(P[0][i]),str(P[0][i]))) for i in range(len(j)) if P[0][i]!=y[j[i]]); print(e.most_common(30)); print('слабые',sorted([(round(float((P[0]==y[j])[nm==c].mean()),2),c,int((nm==c).sum())) for c in set(nm) if (nm==c).sum()>=10])[:25])
