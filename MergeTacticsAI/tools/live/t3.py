from t2 import *
def nrows(ix,seed=0):
    X=[];B=[];Y=[];M=[]
    for i in ix:
        if not T[i]: continue
        f=None; b=None
        for c,s,tx,ty,w,h in T[i]:
            d=DK[ep[i]][s]
            if len(d)<2: continue
            if f is None: f=ctx(Fe[i]); b=base(i)
            y=int(np.clip(ty,0,31.9)); x=int(np.clip(tx,0,17.9)); m=np.zeros(110,bool); m[list(d)]=1; X.append(f[y*18+x].copy()); B.append(b[:,y,x].copy()); Y.append(c); M.append(m)
    return np.array(X,np.float32),np.array(B,np.float32),np.array(Y),np.array(M)
def fitname(ix,wd,E=12,lr=1e-3,bs=1024,al=.8):
    X,B,Y,M=nrows(ix); mu=X.mean(0);sd=X.std(0)+1e-4;X=(X-mu)/sd; W=np.zeros((384,110),np.float32); bi=np.zeros(110,np.float32); a=np.float32(al); m=[np.zeros_like(W),np.zeros_like(bi)];v=[np.zeros_like(W),np.zeros_like(bi)];r=np.random.default_rng(0);t=0;tot=E*(len(X)//bs)
    fq=np.bincount(Y,minlength=110)+20; iw=(fq.mean()/fq)**.5
    for e in range(E):
        o=r.permutation(len(X))
        for k in range(len(X)//bs):
            j=o[k*bs:k*bs+bs]; z=a*B[j]+X[j]@W+bi; z=np.where(M[j],z,-1e9); z-=z.max(1,keepdims=True); p=np.exp(z);p/=p.sum(1,keepdims=True); p[np.arange(len(j)),Y[j]]-=1; p*=iw[Y[j]][:,None]/bs
            for q,g,mm,vv in zip((W,bi),(X[j].T@p,p.sum(0)),m,v):
                mm*=.9;mm+=.1*g;vv*=.999;vv+=.001*g*g; t1=t+1; q-=lr*.5*(1+np.cos(np.pi*t/tot))*(mm/(1-.9**t1)/(np.sqrt(vv/(1-.999**t1))+1e-7)+wd*q)
            t+=1
    return W,bi,mu,sd,a
def acc(p,ix):
    X,B,Y,M=nrows(ix); W,bi,mu,sd,a=p; z0=np.where(M,B,-1e9).argmax(1)==Y; z=np.where(M,a*B+(X-mu)/sd@W+bi,-1e9).argmax(1)==Y; return z0,z,Y
if __name__=='__main__':
    o={l:[] for l in (0,.25,.5,.75,1.)}
    for te in (F1,F2):
        W,bi,mu,sd,a=fitname(idx[~np.isin(ep,te)],1.,E=8)
        for e in te:
            X,B,Y,M=nrows(idx[(ep==e)&(idx%A==0)])
            for l in o: o[l].append((np.where(M,a*B+l*((X-mu)/sd@W+bi),-1e9).argmax(1)==Y).mean())
    for l in o: print(l,'%.3f'%np.mean(o[l]),' '.join('%.2f'%x for x in o[l]),flush=True)
