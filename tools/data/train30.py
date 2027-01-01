# Доучивание сети имён на двух новых боях; класс 101 — barbarian_king. args: выход  последний_кадр_для_обучения  шагов  [исходная сеть]
from gen import NONE
import sys,os,time,numpy as np,torch,torch.nn.functional as F; from bench_m import *
torch.set_num_threads(int(os.environ.get('TH','1'))); out=sys.argv[1]; lim=int(sys.argv[2]); steps=int(sys.argv[3]); src=sys.argv[4] if len(sys.argv)>4 else 'names_final.pt'; r=np.random.default_rng(3); torch.manual_seed(3)
S=[(np.load('X.npy',mmap_mode='r'),np.load('Y.npy').astype(np.int64)),(np.load('X2.npy',mmap_mode='r'),np.load('Y2.npy').astype(np.int64)),(np.load('X4.npy',mmap_mode='r'),np.load('Y4.npy').astype(np.int64))]; S[0]=(S[0][0],S[0][1][:int((S[0][1]>=0).sum())])
S.append((np.load('X9.npy',mmap_mode='r'),np.load('Y9.npy').astype(np.int64))); S.append((np.load('X8.npy',mmap_mode='r'),np.load('Y8.npy').astype(np.int64)))
S.append((np.load('X12.npy',mmap_mode='r'),np.load('Y12.npy').astype(np.int64)))
S.append((np.load('X13.npy',mmap_mode='r'),np.load('Y13.npy').astype(np.int64)))
S.append((np.load('X14.npy',mmap_mode='r'),np.load('Y14.npy').astype(np.int64)))
S.append((np.load('X15.npy',mmap_mode='r'),np.load('Y15.npy').astype(np.int64))); S.append((np.load('X16.npy',mmap_mode='r'),np.load('Y16.npy').astype(np.int64)))
S.append((np.load('X17.npy',mmap_mode='r'),np.load('Y17.npy').astype(np.int64)))
S.append((np.load('X18.npy',mmap_mode='r'),np.load('Y18.npy').astype(np.int64)))
S.append((np.load('X19.npy',mmap_mode='r'),np.load('Y19.npy').astype(np.int64)))
XP=np.load('X20p.npy',mmap_mode='r'); YP=np.load('Y20p.npy').astype(np.int64); HP=np.load('H20p.npy'); XS=np.load('X20s.npy',mmap_mode='r'); YS=np.load('Y20s.npy').astype(np.int64); n1=1309; X8=np.load('X20.npy',mmap_mode='r'); Y8=np.load('Y20.npy').astype(np.int64); H8=np.load('H20.npy')
clean=np.load('C20s.npy') if os.path.exists('C20s.npy') else np.ones(len(YS),bool)
if lim: hold=~np.isin(HP,['b23','b24','2960590833_2000']); S.append((XP[hold],YP[hold])); q=np.arange(n1)[clean[:n1]]; S.append((XS[q],YS[q])); tr=np.array([],int)
else: S.append((XP,YP)); q=np.nonzero(clean)[0]; S.append((XS[q],YS[q])); tr=np.arange(len(Y8))
te=np.nonzero(H8>=1000)[0][::12]; te3=np.nonzero(H8<1000)[0][::3]; ts=np.arange(n1,len(YS)); tp=np.nonzero(np.isin(HP,['2960590833_2000']))[0][::2]
X21=np.load('X21.npy'); Y21=np.load('Y21.npy').astype(np.int64); H21=np.load('H21.npy'); Z21=np.load('Z21.npy'); HO=int(os.environ.get('HO','0')); F21=np.load('F21.npy'); tr21=np.nonzero(F21<=72)[0] if HO==9 else np.nonzero(H21!=HO)[0]; te21=np.nonzero((Z21[:,1]==0)&(Z21[:,0]==1)&((F21>72)&(F21<900) if HO==9 else H21==(HO or 3)))[0]; S.append((X21[tr21],Y21[tr21]))
if os.environ.get('B25'): S.append((np.load('X22.npy'),np.load('Y22.npy').astype(np.int64)))
if os.environ.get('B26'):
    X23=np.load('X23.npy');Y23=np.load('Y23.npy').astype(np.int64);F23=np.load('F23.npy');J23=np.load('J23.npy'); q=F23<=100 if os.environ['B26']=='half' else F23<900; S.append((X23[q],Y23[q])); te26=np.nonzero((F23>=123)&(J23==0)&(Y23!=NONE))[0]
from pdata import load as pl,mid,SP; PA,PO,PY,PS,PH=pl(); FULL=os.environ.get('FULL')=='1'; trp=np.arange(len(PY)) if FULL else np.nonzero(PS=='train')[0]; vap=np.nonzero(PS=='val')[0]; VXP=mid(PA,PO,vap); VYP=PY[vap]; NP=int(os.environ.get('NP','330')); jr=np.random.default_rng(9)
M26=np.load('M26.npz'); X26=np.load('X26.npy',mmap_mode='r'); Y26=M26['Y'].astype(np.int64); vv=np.array(sorted(set(np.load('/home/claude/w/hfd/meta.npz')['V'].tolist()))); s26=np.array([SP[v] for v in vv])[M26['V']]; t26=np.arange(len(Y26)) if FULL else np.nonzero(s26=='train')[0]; N26=int(os.environ.get('N26','70')); OS=float(os.environ.get('OS','.5'))
from rf_data import rf
NEG=float(os.environ.get('NEG','3')); ND=int(os.environ.get('ND','60'))
NR=int(os.environ.get('NR','90')); RX=[];RY=[];RVX=[];RVY=[]
for _s in ('rf_char','rf_enemy'):
    _X,_y,_p,_k,_=rf(_s); _t=_k if FULL else _k&(_p=='train'); RX.append(np.asarray(_X[_t])); RY.append(_y[_t]); _v=np.nonzero(_k&(_p=='val'))[0]; RVX.append(np.asarray(_X[_v][:,13:85,13:85])); RVY.append(_y[_v])
RX=np.concatenate(RX);RY=np.concatenate(RY);RVX=np.concatenate(RVX);RVY=np.concatenate(RVY)
_D=np.load('D30.npz'); _M=_D['M']; _te=(_M[:,0]==25)|(_M[:,0]==29)|((_M[:,0]==28)&(_M[:,1]>=100)); _k=np.ones(len(_M),bool) if os.environ.get('ALL')=='1' else ~_te; X28=_D['X'][_k]; Y28=_D['Y'].astype(np.int64)[_k]; V28=(_M[_k,3]>0).astype(int)
if os.environ.get('ALL')=='1': _E=np.load('D28.npz'); _v=_E['V']==1; X28=np.concatenate([X28,_E['X'][_v]]); Y28=np.concatenate([Y28,_E['Y'].astype(np.int64)[_v]]); V28=np.concatenate([V28,np.zeros(_v.sum(),int)])
pass; K27=np.load('K27.npz')['k'] if FULL else None; X27=np.load('X27.npy')[K27] if FULL else None; Y27=np.load('Y27.npy').astype(np.int64)[K27] if FULL else None
def rmid(j):
    o=np.empty((len(j),72,72,3),np.uint8)
    for q,i in enumerate(j): dx,dy=[int(np.clip(13+v,0,26)) for v in jr.normal(0,4.2,2)]; o[q]=RX[i][dy:dy+72,dx:dx+72]
    return o
def pw(y): c=np.bincount(y,minlength=107); p=(1/np.maximum(c,1))[y]**.6; return p/p.sum()
print([len(y) for _,y in S])
for i,(x,y) in enumerate(S):
    if len(y)>26000 and i!=13: j=np.sort(r.choice(len(y),26000,False,p=pw(y))); S[i]=(np.asarray(x[j]),y[j]); FL=globals().setdefault('FL',set()); FL.add(i)
    else: S[i]=(np.asarray(x),y)
PS=[np.full(len(y),1/len(y)) if i in globals().get('FL',set()) else pw(y) for i,(_,y) in enumerate(S)]; P8=pw(Y8[tr]) if len(tr) else None
m=Plain(107); d=torch.load(src); 
while d['o.weight'].shape[0]<107: w=torch.cat([d['o.weight'],d['o.weight'].mean(0,keepdim=True)]); b=torch.cat([d['o.bias'],d['o.bias'].mean()[None]-1]); d=dict(d); d['o.weight']=w; d['o.bias']=b
m.load_state_dict(d); m=m.to(memory_format=torch.channels_last); opt=torch.optim.AdamW(m.parameters(),lr=float(os.environ.get('LR','8e-4')),weight_decay=.03); ema={k:v.clone().float() for k,v in m.state_dict().items()}
def prep(x): return (torch.from_numpy(np.ascontiguousarray(x)).permute(0,3,1,2).float()/255).to(memory_format=torch.channels_last)
def aug(x):
    b=x.shape[0]; x=x*(1+(torch.rand(b,1,1,1)-.5)*.5)*(1+(torch.rand(b,3,1,1)-.5)*.2)+(torch.rand(b,1,1,1)-.5)*.16; g=x.mean(1,keepdim=True); s=1+(torch.rand(b,1,1,1)-.5)*.8; x=g+(x-g)*s; f=torch.rand(b)<.5; x[f]=x[f].flip(3)
    h=(torch.rand(b,1,1,1)<.15).float(); x=x*(1-h)+x[:,[1,2,0]]*h*.35+x*h*.65
    if torch.rand(1)<.5: x=x+torch.randn_like(x)*.02
    return x.clamp(0,1)
def test(ix,X,Y):
    e=Plain(107); e.load_state_dict({k:v.to(m.state_dict()[k].dtype) for k,v in ema.items()}); e.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(ix),256): o.append(e(prep(X[ix[i:i+256]])))
    p=torch.cat(o).argmax(1).numpy(); return (p==Y[ix]).mean(),p
PP=pw(PY[trp]); P26=pw(Y26[t26]); PR=pw(RY); P27=pw(Y27) if FULL else None; P28=pw(Y28); P28=np.where(V28==1,P28*2.5,P28); P28=np.where(Y28==NONE,P28*NEG,P28); P28/=P28.sum(); t0=time.time(); N=(60,20,10,12,12,14,14,16,18,20,22,24,8,130,36,34); VX=np.load('VX.npy',mmap_mode='r'); VY=np.load('VY.npy').astype(np.int64); vi=np.sort(r.choice(len(VY),1200,False))
NN=N[:15]+(56,24,40); P8=P8
assert len(S) in(16,17,18),len(S)
NN=tuple(max(2,int(v*OS)) for v in NN)
def rep(): return 'роб-val %.3f '%test(np.arange(len(RVY)),RVX,RVY)[0]+'ролики-val %.3f войска %.3f '%(test(np.arange(len(VYP)),VXP,VYP)[0],test(np.nonzero(VYP!=NONE)[0],VXP,VYP)[0])+('b26 %.3f '%test(te26,X23,Y23)[0] if os.environ.get('B26') else '')+'ютуб %.3f '%test(te21,X21,Y21)[0]+'b24 %.3f b23 %.3f | стрим следы %.3f стрим часики %.3f | набор %.3f'%(test(te,X8,Y8)[0],test(te3,X8,Y8)[0],test(ts,XS,YS)[0],test(tp,XP,YP)[0],test(vi,VX,VY)[0])
print('до:',rep(),flush=True)
for k in range(1,steps+1):
    xs=[];ys=[]
    for (X,Y),p,n in zip(S,PS,NN): j=np.sort(r.choice(len(Y),n,p=p)); xs.append(X[j]); ys.append(Y[j])
    if len(tr): j=np.sort(tr[r.choice(len(tr),N[15],p=P8)]); xs.append(X8[j]); ys.append(Y8[j])
    j=trp[r.choice(len(trp),NP,p=PP)]; xs.append(mid(PA,PO,j,jr)); ys.append(PY[j]); j=np.sort(t26[r.choice(len(t26),N26,p=P26)]); xs.append(X26[j]); ys.append(Y26[j]); j=r.choice(len(RY),NR,p=PR); xs.append(rmid(j)); ys.append(RY[j])
    if FULL: j=r.choice(len(Y27),26,p=P27); xs.append(X27[j]); ys.append(Y27[j]); j=r.choice(len(Y28),ND,p=P28); xs.append(X28[j]); ys.append(Y28[j])
    x=aug(prep(np.concatenate(xs))); y=torch.from_numpy(np.concatenate(ys))
    for g in opt.param_groups: g['lr']=float(os.environ.get('LR','8e-4'))*min(1,k/40)*(.5*(1+np.cos(np.pi*k/steps))*.97+.03)
    z=m(x)
    l=F.cross_entropy(z.float(),y,label_smoothing=.05); opt.zero_grad(set_to_none=True); l.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),2.); opt.step(); q=min(.99,k/(k+20))
    for a,v in m.state_dict().items(): ema[a]=ema[a]*q+v.float()*(1-q) if v.is_floating_point() else v.clone()
    if k%150==0 or k==steps: print(k,'%.0f с ошибка %.3f |'%(time.time()-t0,l.item()),rep(),flush=True)
torch.save({k:v.to(m.state_dict()[k].dtype) for k,v in ema.items()},out)
