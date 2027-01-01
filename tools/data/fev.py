import sys,numpy as np,onnxruntime as ort; from fdata import *
from collections import defaultdict
def peaks(P,t):
    q=np.pad(P,((0,0),(1,1),(1,1)),constant_values=-1); mx=np.max([q[:,1+a:33+a,1+b:19+b] for a in(-1,0,1) for b in(-1,0,1)],0); return [(s,x+.5,y+.5,P[s,y,x]) for s,y,x in zip(*np.nonzero((P>=mx)&(P>=t)&(P>=P[::-1])))]
def score(run,A,t):
    tp=fn=fp=0; bad=defaultdict(lambda:[0,0])
    for v,L in A:
        D=peaks(run(v),t); U=[l for l in L if UN[l[2]]]; used=set()
        for i,l in enumerate(U):
            if not l[3]: continue
            d=[(((q[1]-l[0])**2+(q[2]-l[1])**2)**.5,k) for k,q in enumerate(D)]; ok=bool(d) and min(d)[0]<=1.8; tp+=ok; fn+=not ok; b=bad[CL[l[2]]['base']]; b[0]+=ok; b[1]+=1
        for q in D: fp+=all(((q[1]-l[0])**2+(q[2]-l[1])**2)**.5>2.2 for l in L)
    return tp/(tp+fn),fp/len(A),bad
if __name__=='__main__':
    part,n=sys.argv[1],int(sys.argv[2]); A=frames(part); r=np.random.default_rng(1); A=[A[i] for i in r.choice(len(A),min(n,len(A)),False)]; A=[(view(read(z)),L) for z,L in A]; print(part,'кадров',len(A),'войск',sum(UN[l[2]] and l[3] for _,L in A for l in L))
    for f in sys.argv[3:]:
        o=ort.SessionOptions(); o.intra_op_num_threads=1; s=ort.InferenceSession(f,o); run=lambda v:s.run(None,{'images':v[None]})[0].reshape(2,32,18)
        for t in (.22,.3,.45): a,b,c=score(run,A,t); print(f.split('/')[-1],'порог',t,'найдено %.3f, лишних на кадр %.2f'%(a,b))
        a,b,c=score(run,A,.3); print('  хуже всего',sorted([(round(v[0]/v[1],2),k,v[1]) for k,v in c.items() if v[1]>=12])[:14])
