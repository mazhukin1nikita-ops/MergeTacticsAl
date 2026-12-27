import numpy as np,time,sys,pickle
from gr import *
A='/home/claude/w/MergeTacticsAI/app/src/main/assets/live/units.onnx'
b,g,rest=model(A); I=inits(g); T={1:np.float32,10:np.float16,7:np.int64}
def w(n):
    k=n if n in I else n+'__fp16'; d,t,r=I[k]; return np.frombuffer(r,T[t]).reshape(d).astype(np.float32)
W1,b1,W2,b2=w('onnx::Conv_708'),w('onnx::Conv_709'),w('model.fuse.3.weight'),w('model.fuse.3.bias'); print(W1.shape,W2.shape)
X=np.load('act_x.npy',mmap_mode='r');Y=np.load('act_y.npy',mmap_mode='r'); n=len(X); rng=np.random.default_rng(0)
def pat(a,ix): # a: 192x64x48 → k x 1728 (порядок in,ky,kx)
    p=np.pad(a.astype(np.float32),((0,0),(1,1),(1,1))); yy,xx=ix//48,ix%48; return np.stack([p[:,yy+q,xx+r] for q in range(3) for r in range(3)],-1).transpose(1,0,2).reshape(len(ix),-1)
PR=np.load('act_p.npy')
# клетка поля 18x32 → точка карты признаков 48x64
def wmap(p):
    q=np.zeros((64,48),np.float32)+.15
    for y,x in zip(*np.nonzero(p>.12)):
        cx=(33.5+(x+.5)*16.644)/8; cy=(46.4+(y+.5)*13.359)/8; yy,xx=np.mgrid[0:64,0:48]; q=np.maximum(q,np.exp(-((xx+.5-cx)**2+(yy+.5-cy)**2)/(2*2.2**2))*(.4+p[y,x]))
    return q.ravel()
WM=[wmap(p) for p in PR]
K=500; IX=[rng.choice(3072,K,replace=False,p=WM[i]/WM[i].sum()) for i in range(n)]
def cov(get,tar=None,lam=1e-4):
    C=np.zeros((1729,1729),np.float64); Q=np.zeros((1729,192),np.float64)
    for s in range(0,n,8):
        p=np.concatenate([get(i) for i in range(s,min(n,s+8))]); p=np.concatenate([p,np.ones((len(p),1),np.float32)],1); C+=p.T@p
        if tar is not None: Q+=p.T@np.concatenate([tar(i) for i in range(s,min(n,s+8))])
    C[np.arange(1728),np.arange(1728)]+=lam*np.trace(C[:1728,:1728])/1728; return C,Q
def rrr(C,Wf,r): # Wf: 1729 x 192 → B(1728xr), A(r x192), b
    m=C[:1728,1728]/C[1728,1728]; S=C[:1728,:1728]/C[1728,1728]-np.outer(m,m); W=Wf[:1728]; V=W.T@S@W; e,u=np.linalg.eigh(V); u=u[:,::-1][:,:r]; B=W@u; mu=m@W+Wf[1728]; return B,u.T,mu-(m@B)@u.T,1-e[::-1][:r].sum()/e.sum()
t=time.time(); C1,_=cov(lambda i:pat(X[i],IX[i])); F1=np.concatenate([W1.reshape(192,-1).T,b1[None]],0).astype(np.float64); print('ков1 %.0f с'%(time.time()-t),flush=True)
def conv(a,B,Au,bi): # полный слой через матрицы
    p=pat(a,np.arange(3072)); return ((p@B)@Au+bi).T.reshape(192,64,48)
out={}
for r1,r2 in ((64,64),(64,96),(48,64),(80,96)):
    B1,A1,c1,l1=rrr(C1,F1,r1); B1=B1.astype(np.float32);A1=A1.astype(np.float32);c1=c1.astype(np.float32)
    H=np.lib.format.open_memmap('act_h.npy','w+','float16',(n,192,64,48))
    for i in range(n): H[i]=np.maximum(conv(X[i],B1,A1,c1),0)
    C2,Q2=cov(lambda i:pat(H[i],IX[i]),lambda i:Y[i].astype(np.float32).reshape(192,-1).T[IX[i]]); W=np.linalg.solve(C2,Q2); B2,A2,c2,l2=rrr(C2,W,r2)
    out[(r1,r2)]=[a.astype(np.float32) for a in (B1,A1,c1,B2,A2,c2)]; e=0;v=0
    for i in range(0,n,9): y=Y[i].astype(np.float32); d=conv(H[i],*out[(r1,r2)][3:])-y; e+=(d**2).sum(); v+=((y-y.mean((1,2),keepdims=True))**2).sum()
    print(r1,r2,'потеря1 %.4f потеря2 %.4f итоговая ошибка %.4f'%(l1,l2,e/v),'%.0f с'%(time.time()-t),flush=True); pickle.dump(out,open('/tmp/slimw.pkl','wb'))
