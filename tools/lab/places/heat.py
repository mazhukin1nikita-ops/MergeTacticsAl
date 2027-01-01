import numpy as np
from collections import defaultdict
COST=dict(knight=3,cannon=3,musketeer=4,ice_golem=2,ice_spirit=1,skeletons=1,hog=4,log=2)
def load():
    H={}; B={}
    for l in open('/tmp/heat.txt'):
        z=l.split(); k=(z[0],z[1],int(z[2])); v=tuple(map(float,z[5:9]))
        if z[3]=='-': B[k]=v
        else: H.setdefault(k,{})[(int(z[3]),int(z[4]))]=v
    return H,B
def val(v,b): return 10*((b[0]-v[0])+(v[1]-b[1]))+.5*v[2]-.5*(v[3]-b[3])
if __name__=='__main__':
    H,B=load(); C=defaultdict(dict)
    for l in open('/tmp/cand.txt'):
        z=l.split(); C[(z[0],z[1],int(z[2]))][(int(z[3]),int(z[4]))]=float(z[5])
    print('угроз',len({k[0] for k in B}),'положений',len(B))
    for c in COST:
        R=[];Q=[];D=[];n=0;m=0
        for k in B:
            if k[1]!=c or k not in H or k not in C: continue
            V={p:val(v,B[k]) for p,v in H[k].items()}; best=max(V.values()); cd={p:V[p] for p in C[k] if p in V}
            if not cd: n+=1; continue
            pick=max((p for p in C[k] if p in V),key=lambda p:C[k][p]); R.append(best-V[pick]); Q.append(best-max(cd.values())); D.append(best); m+=len(cd)/len(C[k])
        print('%-10s положений %2d | лучшая клетка даёт %.1f капли | среди пробуемых теряем %.2f | выбор просчёта теряет %.2f'%(c,len(R),np.mean(D),np.mean(Q),np.mean(R)))
