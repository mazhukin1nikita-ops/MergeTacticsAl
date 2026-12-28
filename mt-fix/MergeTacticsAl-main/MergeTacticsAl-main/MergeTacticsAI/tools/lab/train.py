import numpy as np,sys,time
# python3 train.py выход вход1 [вход2 ...]
out=sys.argv[1]; N=90; H=[int(x) for x in __import__('os').environ.get('H','64,32').split(',')]
D=[]; off=0
for f in sys.argv[2:]: # файлы из tools/lab/Evo.kt Gen: 90 признаков, исход, номер пары
    a=np.fromfile(f,dtype='<f4').reshape(-1,N+2); g=a[:,91].astype(np.int64)+off; off=g.max()+1; D.append((g,a[:,90].copy(),a[:,:90].copy()))
g=np.concatenate([d[0] for d in D]); y=np.concatenate([d[1] for d in D]); X=np.concatenate([d[2] for d in D]); del D; print(X.shape, y.mean())
va=(g%12)==0; m=X[~va].mean(0); s=1/(X[~va].std(0)+.05); 
# чистые нули остаются нулями: у разреженных признаков среднее не вычитаем
m[17:]=0
def flip(X): # лево-право
    Z=X.copy()
    for k in (0,5): Z[:,[k,k+1,k+2,k+3]]=X[:,[k+1,k,k+3,k+2]]
    for k in (0,1):
        b=17+k*24; Z[:,b:b+12]=X[:,b+12:b+24]; Z[:,b+12:b+24]=X[:,b:b+12]
        Z[:,[68+k*2,69+k*2]]=X[:,[69+k*2,68+k*2]]; Z[:,[74+k*2,75+k*2]]=X[:,[75+k*2,74+k*2]]; Z[:,[78+k*2,79+k*2]]=X[:,[79+k*2,78+k*2]]
    return Z
def swap(X): # глазами соперника; левая сторона при развороте доски становится левой у него — признаки уже считаются от своего лица
    Z=X.copy(); Z[:,0:5]=X[:,5:10]; Z[:,5:10]=X[:,0:5]
    for a in (0,5): Z[:,[a,a+1,a+2,a+3]]=Z[:,[a+1,a,a+3,a+2]]
    Z[:,10]=X[:,11]; Z[:,11]=X[:,10]; Z[:,15]=-X[:,15]
    U=X[:,17:65].reshape(-1,2,2,4,3); Z[:,17:65]=U[:,::-1,::-1,::-1,:].reshape(-1,48)
    for a in (66,72,82,84,86,88): Z[:,a]=X[:,a+1]; Z[:,a+1]=X[:,a]
    for a in (68,74,78): Z[:,a:a+4]=X[:,[a+3,a+2,a+1,a]]
    return Z
rng=np.random.default_rng(1); sz=[N]+H+[1]
W=[rng.normal(0,np.sqrt(2/sz[i]),(sz[i],sz[i+1])).astype(np.float32) for i in range(3)]; W[2]*=.1; B=[np.zeros(sz[i+1],np.float32) for i in range(3)]
P=W+B; M=[np.zeros_like(p) for p in P]; V=[np.zeros_like(p) for p in P]; T=0
def fw(X):
    h=[(X-m)*s]
    for i in range(3):
        z=h[-1]@W[i]+B[i]; h.append(np.maximum(z,0) if i<2 else z)
    return h
def ll(X,y): z=np.concatenate([fw(X[i:i+65536])[-1][:,0] for i in range(0,len(X),65536)]); return float(np.mean(np.logaddexp(0,z)-y*z)), z
Xt=X[~va]; yt=y[~va]; Xv=X[va]; yv=y[va]; n=len(Xt); bs=2048; EP=int(__import__('os').environ.get('EP','14')); t0=time.time(); best=9; keep=None
for ep in range(EP):
    p=rng.permutation(n); lr=2e-3*(0.5*(1+np.cos(np.pi*ep/EP)))+3e-5
    for i in range(0,n-bs,bs):
        q=p[i:i+bs]; a=Xt[q]; b=yt[q]
        r=rng.integers(4)
        if r&1: a=flip(a)
        if r&2: a=swap(a); b=1-b
        h=fw(a); d=(1/(1+np.exp(-h[-1][:,0]))-b)[:,None]/bs; G=[None]*6
        for k in (2,1,0):
            G[k]=h[k].T@d; G[3+k]=d.sum(0)
            if k: d=(d@W[k].T)*(h[k]>0)
        T+=1
        for j in range(6):
            if j<3: G[j]+=1e-5*P[j]
            M[j]=.9*M[j]+.1*G[j]; V[j]=.999*V[j]+.001*G[j]**2; P[j]-=lr*(M[j]/(1-.9**T))/(np.sqrt(V[j]/(1-.999**T))+1e-8)
    v,z=ll(Xv,yv)
    if v<best: best=v; keep=[q.copy() for q in P]
    print(ep,'проверка %.4f угадано %.1f%% %.0f с'%(v,100*np.mean((z>0)==(yv>.5)),time.time()-t0),flush=True)
for j in range(6): P[j][...]=keep[j]
# цена капли: на сколько меняется логит, если у нас на каплю больше
k=(Xv[:,15]==0)&(Xv[:,10]<.85)&(Xv[:,10]>.15); a=Xv[k][:200000]; c=a.copy(); c[:,10]+=.1; dr=float(np.median(fw(c)[-1][:,0]-fw(a)[-1][:,0])); base=float(np.mean(np.logaddexp(0,0)))
print('логит за каплю %.3f; без сети 0.693; лучший %.4f'%(dr,best)); 
# насколько важны башни
c=a.copy(); c[:,0]-=.33*(c[:,0]>.4); print('минус 1000 здоровья башни = %.2f капли'%(float(np.median(fw(a)[-1][:,0]-fw(c)[-1][:,0]))/dr))
f=lambda a:' '.join('%.4g'%v for v in a.ravel())
open(out,'w').write('4 90 64 32 1\n%.4f\n'%dr+f(m)+'\n'+f(s)+'\n'+'\n'.join(f(W[i])+'\n'+f(B[i]) for i in range(3))+'\n')
