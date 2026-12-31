import sys,os,time,numpy as np,torch,torch.nn as nn,torch.nn.functional as F,cv2
from data import load
torch.set_num_threads(int(__import__('os').environ.get('TH','2'))); torch.manual_seed(1); r=np.random.default_rng(1)
sys.path.insert(0,'/home/claude/w/net'); from bench_m import Plain
class Net(nn.Module):
    """Начало — от сети имён (она уже знает 104 войска), дальше своя голова: где что стоит вокруг часиков, важно."""
    def __init__(s,n):
        super().__init__(); s.f=Plain(104).f; s.c=nn.Sequential(nn.Conv2d(160,48,1,bias=False),nn.BatchNorm2d(48),nn.ReLU()); s.h=nn.Linear(320+48*49,224); s.o=nn.Linear(224,n)
    def forward(s,x): h=s.f(x); z=torch.cat([h.mean((2,3)),h.amax((2,3)),s.c(h).flatten(1)],1); return s.o(F.dropout(F.relu(s.h(F.dropout(z,.2,s.training))),.3,s.training))
def fresh(n):
    m=Net(n); d=torch.load('/home/claude/w/net/n19f.pt'); m.f.load_state_dict({k[2:]:v for k,v in d.items() if k.startswith('f.')}); return m
CUT=slice(8,120)
def prep(x): return torch.from_numpy(np.ascontiguousarray(x[:,CUT,CUT][...,::-1])).permute(0,3,1,2).float()/255
def warp(b):
    o=np.empty_like(b); a=np.random.rand(len(b),6)
    for i,z in enumerate(b):
        s=1+(a[i,0]-.5)*.16; M=np.float32([[s,0,64-64*s+(a[i,1]-.5)*8],[0,s,64-64*s+(a[i,2]-.5)*8]])
        if a[i,3]<.5: M[0]=[-s,0,64+64*s+(a[i,1]-.5)*8]
        z=cv2.warpAffine(z,M,(128,128),borderMode=cv2.BORDER_REPLICATE)
        if a[i,4]<.35: k=.45+.4*a[i,5]; z=cv2.resize(cv2.resize(z,None,fx=k,fy=k,interpolation=cv2.INTER_AREA),(128,128),interpolation=cv2.INTER_LINEAR)
        o[i]=z
    return o
def aug(x):
    b=x.shape[0]; x=x*(1+(torch.rand(b,1,1,1)-.5)*.5)*(1+(torch.rand(b,3,1,1)-.5)*.22)+(torch.rand(b,1,1,1)-.5)*.16; g=x.mean(1,keepdim=True); x=g+(x-g)*(1+(torch.rand(b,1,1,1)-.5)*.8); h=(torch.rand(b,1,1,1)<.15).float()*.5; x=x*(1-h)+x.flip(1)*h
    for i in range(b):
        if torch.rand(1)<.4: w,hh=torch.randint(12,40,(2,)); a,c=torch.randint(0,100,(2,)); x[i,:,a:a+hh,c:c+w]=torch.rand(3,1,1)
    return (x+torch.randn_like(x)*.015).clamp(0,1)
def fit(X,y,w,n,steps,lr=1.5e-3,bs=64,init=None,log=None,ev=None):
    m=(fresh(n) if init is None else init).to(memory_format=torch.channels_last); opt=torch.optim.AdamW([dict(params=m.f.parameters(),z=.25),dict(params=[p for k,p in m.named_parameters() if not k.startswith('f.')],z=1.)],lr=lr,weight_decay=.03); ema={k:v.clone().float() for k,v in m.state_dict().items()}; t0=time.time()
    for k in range(1,steps+1):
        j=np.sort(r.choice(len(y),bs,p=w)); x=aug(prep(warp(X[j]))); t=torch.from_numpy(y[j])
        for g in opt.param_groups: g['lr']=lr*g['z']*min(1,k/100)*(.5*(1+np.cos(np.pi*k/steps))*.98+.02)
        l=F.cross_entropy(m(x),t,label_smoothing=.08); opt.zero_grad(set_to_none=True); l.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),2.); opt.step(); q=min(.995,k/(k+20))
        for a,v in m.state_dict().items(): ema[a]=ema[a]*q+v.float()*(1-q) if v.is_floating_point() else v.clone()
        if k%150==0 or k==steps:
            e=Net(n); e.load_state_dict({a:v.to(m.state_dict()[a].dtype) for a,v in ema.items()}); e.eval(); print(k,'%.0f с, ошибка %.3f'%(time.time()-t0,l.item()),ev(e) if ev else '',flush=True)
    return e
def logp(e,X):
    o=[]
    with torch.no_grad():
        for i in range(0,len(X),128): o.append(F.log_softmax(e(prep(X[i:i+128])),1))
    return torch.cat(o).numpy()
def plays(L,P,T,sel,lo=.55):
    o={}
    for p in np.unique(P[sel]):
        i=sel[(P[sel]==p)&(T[sel]>=lo)]
        if len(i): o[p]=L[np.searchsorted(sel,i)].mean(0)
    return o
def main():
    """train.py шагов выход [проверочный стрим|-] — настоящие розыгрыши и нарисованные вместе"""
    X,Y,S,P,T,B,C=load(); SX=np.load('/home/claude/w/tw/SX.npy',mmap_mode='r'); SY=np.load('/home/claude/w/tw/SY.npy'); GX=np.load('/home/claude/w/tw/GX.npy',mmap_mode='r'); GY=np.load('/home/claude/w/tw/GY.npy'); GN=np.load('/home/claude/w/tw/GN.npy'); GS=np.load('/home/claude/w/tw/GS.npy'); cls=sorted(set(Y)|set(SY)|set(GY)); ix={c:i for i,c in enumerate(cls)}; y=np.array([ix[c] for c in Y]); sy=np.array([ix[c] for c in SY])
    hold=np.array([nm in sys.argv[3].split(',') for nm,on in B]); te=np.nonzero(hold&(S==1)&(T>.3))[0]; tr=np.nonzero(~hold)[0]; print('учёба',len(set(P[tr])),'нарисовано',len(SY),'карт',len(cls),'проверка',len(set(P[te])),flush=True)
    c=np.bincount(y[tr],minlength=len(cls)); w=np.maximum(c,1)[y[tr]]**-.6*np.where(S[tr]==1,1.8,1.)*np.array([float(os.environ.get('PH','3')) if B[i][0][0]=='b' else 1. for i in tr]); w/=w.sum(); yp={p:y[np.nonzero(P==p)[0][0]] for p in set(P[te])}
    sw=(c[sy]+60.)**-.5; sw/=sw.sum(); gi=np.nonzero(~np.isin(GN,sys.argv[3].split(',')))[0]; gy=np.array([ix[k] for k in GY]); gc=np.bincount(gy[gi],minlength=len(cls)); gw=np.maximum(gc,1)[gy[gi]]**-.6*np.where(GS[gi]==1,1.6,1.); gw/=gw.sum(); n3=int(os.environ.get('NG','22')); print('пересажено',len(gi),flush=True)
    def ev(e):
        if not len(te): return ''
        L=logp(e,X[te]); q=plays(L,P,T,te,.3); return 'кадр %.3f, розыгрыш %.3f (%d), в тройке %.3f'%((L.argmax(1)==y[te]).mean(),np.mean([v.argmax()==yp[p] for p,v in q.items()]),len(q),np.mean([yp[p] in np.argsort(-v)[:3] for p,v in q.items()]))
    steps=int(sys.argv[1]); n1,n2=int(os.environ.get('NR','28')),int(os.environ.get('NS','14')); lr=float(os.environ.get('LR','1.5e-3'))
    if len(sys.argv)>4: d=torch.load(sys.argv[4],weights_only=False); m=fresh(len(cls)); q=m.state_dict(); o=d['m']; ci=[d['cls'].index(k) if k in d['cls'] else -1 for k in cls]
    if len(sys.argv)>4:
        for k in q:
            if not k.startswith('o.'): q[k]=o[k]
            else:
                for i,j in enumerate(ci):
                    if j>=0: q[k][i]=o[k][j]
        m.load_state_dict(q)
    else: m=fresh(len(cls))
    m=m.to(memory_format=torch.channels_last); opt=torch.optim.AdamW([dict(params=m.f.parameters(),z=.3),dict(params=[p for k,p in m.named_parameters() if not k.startswith('f.')],z=1.)],lr=lr,weight_decay=.03); ema={k:v.clone().float() for k,v in m.state_dict().items()}; t0=time.time()
    for k in range(1,steps+1):
        j=np.sort(r.choice(len(tr),n1,p=w)); i=np.sort(r.choice(len(sy),n2,p=sw)); h=np.sort(r.choice(len(gi),n3,p=gw)); x=aug(prep(warp(np.concatenate([X[tr[j]],SX[i],GX[gi[h]]])))); t=torch.from_numpy(np.concatenate([y[tr[j]],sy[i],gy[gi[h]]]))
        for g in opt.param_groups: g['lr']=lr*g['z']*min(1,k/100)*(.5*(1+np.cos(np.pi*k/steps))*.98+.02)
        l=F.cross_entropy(m(x.to(memory_format=torch.channels_last)),t,label_smoothing=.06); opt.zero_grad(set_to_none=True); l.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),2.); opt.step(); q=min(.995,k/(k+20))
        for a,v in m.state_dict().items(): ema[a]=ema[a]*q+v.float()*(1-q) if v.is_floating_point() else v.clone()
        if k%300==0 or k==steps:
            e=Net(len(cls)); e.load_state_dict({a:v.to(m.state_dict()[a].dtype) for a,v in ema.items()}); e.eval(); torch.save(dict(m=e.state_dict(),cls=cls),sys.argv[2]); print(k,'%.0f с, ошибка %.3f'%(time.time()-t0,l.item()),ev(e),flush=True)
if __name__=='__main__': main()
