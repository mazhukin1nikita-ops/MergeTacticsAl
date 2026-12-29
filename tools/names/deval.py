# Насколько хорошо сеть находит войска: чужие бои набора и размеченный бой 28.12 22:53
from base import *; import torch; from truth7 import truth; from collections import defaultdict
from gen import files
_v=None
def peaks(P,t):
    q=np.pad(P,((0,0),(1,1),(1,1)),constant_values=-1); mx=np.max([q[:,1+a:33+a,1+b:19+b] for a in(-1,0,1) for b in(-1,0,1)],0); return [(s,x+.5,y+.5,P[s,y,x]) for s,y,x in zip(*np.nonzero((P>=mx)&(P>=t)))]
def data(n):
    global _v
    if _v is None or len(_v[0])!=n:
        fl=files()[1]; fl=fl[::max(1,len(fl)//n)][:n]; A=[(warp(load(f)),[(q[1],tile(q)[0],tile(q)[1]-.65) for q in labels(f)]) for f in fl]
        T=defaultdict(list)
        for f,s,x,y,nm,_ in truth(): px=7.4628+x*29.1708; py=141+y*23.4134; T[f].append((s,(px-PH[0])/PH[2],(py-PH[1])/PH[3],nm))
        _v=(A,[(warp(phone('b7',f)),v) for f,v in sorted(T.items())])
    return _v
def run(m,v):
    if not isinstance(m,torch.nn.Module): return m(v)
    with torch.no_grad(): return torch.sigmoid(m(torch.from_numpy(v).permute(2,0,1)[None].float()/255))[0].numpy()
def score(m,n=240,ts=(.25,.35,.45)):
    A,Z=data(n); o=[]; R=[(run(m,v),L) for v,L in A]; R7=[(run(m,v),L) for v,L in Z]
    for t in ts:
        tp=fp=fn=0
        for P,L in R:
            L=[l for l in L if 0<=l[1]<=18 and 0<=l[2]<=32]; D_=peaks(P,t); c=sorted((((d[1]-l[1])**2+(d[2]-l[2])**2)**.5,i,k) for i,d in enumerate(D_) for k,l in enumerate(L) if d[0]==l[0]); ui=set();uk=set()
            for q,i,k in c:
                if q<=1.8 and i not in ui and k not in uk: ui.add(i);uk.add(k)
            tp+=len(uk);fp+=len(D_)-len(ui);fn+=len(L)-len(uk)
        a=b=g=h=0
        for P,L in R7:
            D_=peaks(P,t)
            for s,x,y,nm in L:
                near=any(((d[1]-x)**2+(d[2]-y)**2)**.5<1.6 and (nm=='none' or d[0]==s) for d in D_)
                if nm=='none': g+=near;h+=1
                else: a+=near;b+=1
        o.append('%.2f: находит %.2f верных %.2f | бой: находит %.2f, мусор %.2f'%(t,tp/max(1,tp+fn),tp/max(1,tp+fp),a/b,g/h))
    return '; '.join(o)
if __name__=='__main__':
    import sys; so=ort.SessionOptions(); so.intra_op_num_threads=1; T=ort.InferenceSession('/home/claude/w/eye/units.onnx',so); print('старая сеть',score(lambda v:T.run(['pres'],{'images':v[None]})[0][0]))
