import numpy as np,pickle,os,sys,time
from ev import U
os.environ.setdefault('OMP_NUM_THREADS','2')
Fe=np.load('feat.npy',mmap_mode='r'); Lo=np.load('prob.npy',mmap_mode='r'); meta=pickle.load(open('meta.pkl','rb')); NF=len(meta); A=2
ep=np.array([os.path.dirname(m[0]).split('part2/')[1] for m in meta])
UI={u:i for i,u in enumerate(U)}
def tl(m): # цели в клетках с учётом сдвига кадра
    f,dx,dy,sx,sy,l=m; return [(UI[n],s,(tx-9)*sx+9+dx/16.64,(ty-16)*sy+16+dy/13.36-.65,w,h) for n,s,tx,ty,w,h in l]
T=[tl(m) for m in meta]
yy,xx=np.mgrid[0:32,0:18]+.5
def heat(l,sg=.62):
    H=np.zeros((2,32,18),np.float32)
    for c,s,tx,ty,w,h in l: 
        if 0<=tx<=18 and 0<=ty<=32: 
            tx=min(max(tx,.5),17.5); ty=min(max(ty,.5),31.5); H[s]=np.maximum(H[s],np.exp(-((xx-tx)**2+(yy-ty)**2)/(2*sg*sg)))
    return H.reshape(2,576)
def deck(epi): 
    d=[set(),set()]
    for m in np.nonzero(ep==epi)[0]:
        for t in T[m]: d[t[1]].add(t[0])
    return d
DK={e:deck(e) for e in set(ep)}
def sig(x): return 1/(1+np.exp(-np.clip(x,-30,30)))
class MLP:
    def __init__(s,sz,seed=0):
        r=np.random.default_rng(seed); s.W=[(r.standard_normal((a,b))*np.sqrt(2/a)).astype(np.float32) for a,b in zip(sz,sz[1:])]; s.B=[np.zeros(b,np.float32) for b in sz[1:]]; s.W[-1]*=.1
        s.m=[np.zeros_like(p) for p in s.W+s.B]; s.v=[np.zeros_like(p) for p in s.W+s.B]; s.t=0
    def f(s,x,keep=False):
        a=[x]
        for i,(w,b) in enumerate(zip(s.W,s.B)):
            x=x@w+b
            if i<len(s.W)-1: x=np.maximum(x,0)
            a.append(x)
        return a if keep else x
    def step(s,a,g,lr,wd=1e-4):
        gw=[];gb=[]
        for i in range(len(s.W)-1,-1,-1):
            gw.insert(0,a[i].T@g); gb.insert(0,g.sum(0)); 
            if i: g=(g@s.W[i].T)*(a[i]>0)
        s.t+=1; P=s.W+s.B
        for p,q,m,v in zip(P,gw+gb,s.m,s.v):
            m*=.9; m+=.1*q; v*=.999; v+=.001*q*q; p-=lr*(m/(1-.9**s.t)/(np.sqrt(v/(1-.999**s.t))+1e-8)+(wd*p if p.ndim>1 else 0))
def rows(ix,neg=.08,seed=0):
    r=np.random.default_rng(seed); X=[];Y=[];W=[]
    for i in ix:
        H=heat(T[i]); hot=H.max(0)>.03; k=hot|(r.random(576)<neg); X.append(np.asarray(Fe[i][k],np.float32)); Y.append(H[:,k].T); W.append(np.where(hot[k],1.,1/neg*.35).astype(np.float32))
    return np.concatenate(X),np.concatenate(Y),np.concatenate(W)
def train_pres(ix,hid=(128,),ep_=6,bs=4096,lr=2e-3,seed=0,neg=.08):
    X,Y,W=rows(ix,neg,seed); mu=X.mean(0);sd=X.std(0)+1e-4; X=(X-mu)/sd; n=MLP([192,*hid,2],seed); r=np.random.default_rng(seed); N=len(X); tot=ep_*(N//bs);t=0
    for e in range(ep_):
        o=r.permutation(N); L=0
        for b in range(N//bs):
            j=o[b*bs:b*bs+bs]; a=n.f(X[j],True); p=sig(a[-1]); g=(p-Y[j])*W[j][:,None]/bs; n.step(a,g,lr*.5*(1+np.cos(np.pi*t/tot))); t+=1
    return n,mu,sd
def pres(n,mu,sd,i): return sig(n.f((np.asarray(Fe[i],np.float32)-mu)/sd)).T.reshape(2,32,18)
def base(i): # логиты имён исходной сети: сильнейший из двух каналов
    p=np.asarray(Lo[i],np.float32).clip(1e-6,1-1e-6); l=np.log(p/(1-p)); return np.maximum(l[0::2],l[1::2]).reshape(-1,32,18)
def peaks(P,th,hi=9):
    q=np.pad(P,((0,0),(1,1),(1,1)),constant_values=-1); mx=np.max([q[:,1+a:33+a,1+b:19+b] for a in(-1,0,1) for b in(-1,0,1)],0)
    return [(s,x+.5,y+.5,float(P[s,y,x])) for s,y,x in zip(*np.nonzero((P>=mx)&(P>=th)))]
def match(det,lab,R=1.6,name=False):
    c=[]
    for i,d in enumerate(det):
        for k,l in enumerate(lab):
            if d[0]!=l[1] or (name and d[4]!=l[0]): continue
            dd=((d[1]-l[2])**2+(d[2]-l[3])**2)**.5
            if dd<=R:c.append((dd,i,k))
    c.sort();a=set();b=set();e=[]
    for dd,i,k in c:
        if i in a or k in b: continue
        a.add(i);b.add(k);e.append((i,k))
    return e
