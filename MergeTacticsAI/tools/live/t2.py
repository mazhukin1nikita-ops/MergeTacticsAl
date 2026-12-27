from tr import *
import tr
eps=sorted(set(ep)); idx=np.arange(NF)
F1=['OYASSU_20210528_episodes/3','WTY_20240306/1','WTY_20240227_miners/1','OYASSU_20230203_episodes/2']; F2=['OYASSU_20230305_episodes/4','WTY_20240305/1','WTY_20240308/1','WTY_20240218_episodes/1']
def ctx(f): # признак клетки + среднее по 3х3 соседям + ряд снизу (тень) 
    g=np.pad(np.asarray(f,np.float32).reshape(32,18,192),((1,1),(1,1),(0,0)),mode='edge'); m=sum(g[1+a:33+a,1+b:19+b] for a in(-1,0,1) for b in(-1,0,1))/9
    return np.concatenate([g[1:33,1:19],m],-1).reshape(576,384)
def rows2(ix,neg,seed,c):
    r=np.random.default_rng(seed); X=[];Y=[];W=[]
    for i in ix:
        H=heat(T[i]); hot=H.max(0)>.03; k=hot|(r.random(576)<neg); f=ctx(Fe[i]) if c else np.asarray(Fe[i],np.float32); X.append(f[k].astype(np.float16)); Y.append(H[:,k].T); W.append(np.where(hot[k],1.,1/neg*.35).astype(np.float32))
    return np.concatenate(X),np.concatenate(Y),np.concatenate(W)
def fit(ix,hid,E,c,neg=.05,seed=0,bs=4096,lr=2e-3,drop=0.):
    X,Y,W=rows2(ix,neg,seed,c); s=X[::7].astype(np.float32); mu=s.mean(0);sd=s.std(0)+1e-4; n=MLP([X.shape[1],*hid,2],seed); r=np.random.default_rng(seed); N=len(X); tot=E*(N//bs);t=0
    for e in range(E):
        o=r.permutation(N)
        for b in range(N//bs):
            j=np.sort(o[b*bs:b*bs+bs]); x=(X[j]-mu)/sd
            if drop: x=x*(r.random(x.shape,dtype=np.float32)>drop)/(1-drop)
            a=n.f(x.astype(np.float32),True); p=sig(a[-1]); g=((p-Y[j])*W[j][:,None]/bs).astype(np.float32); n.step(a,g,lr*.5*(1+np.cos(np.pi*t/tot)),3e-4); t+=1
    return n,mu,sd
def ev(n,mu,sd,te,c,ths=(.3,.4)):
    R=[]
    for e in te:
        ix=idx[(ep==e)&(idx%A==0)][::4]; P=[sig(n.f((( ctx(Fe[i]) if c else np.asarray(Fe[i],np.float32))-mu)/sd)).T.reshape(2,32,18) for i in ix]; best=(0,)
        for th in (.2,.25,.3,.35,.4,.45,.5):
            tp=fp=fn=0
            for i,p in zip(ix,P): d=peaks(p,th); m=match(d,T[i]); tp+=len(m);fp+=len(d)-len(m);fn+=len(T[i])-len(m)
            f=2*tp/(2*tp+fp+fn); 
            if f>best[0]: best=(f,th,tp/(tp+fn),tp/max(1,tp+fp))
        R.append(best)
    return R
if __name__=='__main__':
    for nm,hid,E,c,dr in [('база',(128,),6,0,0.),('соседи',(128,),6,1,0.),('соседи+дропаут',(192,),8,1,.2)]:
        t=time.time(); A_=[]
        for te in (F1,F2):
            n,mu,sd=fit(idx[~np.isin(ep,te)],hid,E,c,drop=dr); A_+=ev(n,mu,sd,te,c)
        print('%-16s F1 %.3f'%(nm,np.mean([a[0] for a in A_])),' '.join('%.2f/%.2f@%.2f'%(a[2],a[3],a[1]) for a in A_),'%.0f с'%(time.time()-t),flush=True)
