from t2 import *
Ws,Bs,mu,sd,W,bi,mu2,sd2=pickle.load(open('head_f.pkl','rb')); lam=.3; SP={U.index(x) for x in ('giant_snowball','bomb','phoenix_egg')}
S=[]
for e in F1:
    ix=[i for i in idx[(ep==e)&(idx%A==0)][::3]]
    for i in ix:
        f=ctx(Fe[i]); h=np.maximum((f-mu)/sd@Ws[0]+Bs[0],0)@Ws[1]+Bs[1]; P=sig(h).T.reshape(2,32,18); dl=((f-mu2)/sd2@W+bi).T.reshape(110,32,18)*lam; p=np.asarray(Lo[i],np.float32).clip(1e-6,1-1e-6); l=np.log(p/(1-p)).reshape(220,32,18); big=np.maximum(l[0::2],l[1::2])
        d=peaks(P,.35)
        for a,b in match(d,T[i]):
            s,x,y,q=d[a]; x=int(x);y=int(y); z=(big[:,y,x]+big[:,max(0,y-1):y+2,max(0,x-1):x+2].max((1,2)))/2+dl[:,y,x]; S.append((e,s,z,T[i][b][0],q))
def run(k,cap,tau,dec=1.):
    E={};ok=[]
    for e,s,z,c,q in S:
        v=E.setdefault((e,s),np.zeros(110)); b=np.minimum(cap,k*np.log1p(v)); r=(z+b).argmax(); ok.append(r==c); p=np.exp((z-z.max())/tau); p/=p.sum(); v*=dec; v+=p*q
    return np.mean(ok)
print(len(S),'без памяти',run(0,0,1))
for k in(.3,.6,1.):
    for cap in(1.5,2.5,4):
        for tau in(.5,1): print(k,cap,tau,'%.3f'%run(k,cap,tau),end=' | ')
    print()
