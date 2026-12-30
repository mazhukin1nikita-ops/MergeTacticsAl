# Доучивание сети имён на двух новых боях; класс 101 — barbarian_king. args: выход  последний_кадр_для_обучения  шагов  [исходная сеть]
import sys,os,time,numpy as np,torch,torch.nn.functional as F; from bench_m import *
torch.set_num_threads(int(os.environ.get('TH','1'))); out=sys.argv[1]; lim=int(sys.argv[2]); steps=int(sys.argv[3]); src=sys.argv[4] if len(sys.argv)>4 else 'names_final.pt'; r=np.random.default_rng(3); torch.manual_seed(3)
S=[(np.load('X.npy',mmap_mode='r'),np.load('Y.npy').astype(np.int64)),(np.load('X2.npy',mmap_mode='r'),np.load('Y2.npy').astype(np.int64)),(np.load('X4.npy',mmap_mode='r'),np.load('Y4.npy').astype(np.int64))]; S[0]=(S[0][0],S[0][1][:int((S[0][1]>=0).sum())])
S.append((np.load('X9.npy',mmap_mode='r'),np.load('Y9.npy').astype(np.int64))); S.append((np.load('X8.npy',mmap_mode='r'),np.load('Y8.npy').astype(np.int64)))
S.append((np.load('X12.npy',mmap_mode='r'),np.load('Y12.npy').astype(np.int64)))
S.append((np.load('X13.npy',mmap_mode='r'),np.load('Y13.npy').astype(np.int64)))
S.append((np.load('X14.npy',mmap_mode='r'),np.load('Y14.npy').astype(np.int64)))
X8=np.load('X15.npy',mmap_mode='r'); Y8=np.load('Y15.npy').astype(np.int64); H8=np.load('H15.npy'); tr=np.nonzero(H8<=lim)[0]; te=np.nonzero(H8>lim)[0][::1]; te=te[te%10==0]
def pw(y): c=np.bincount(y,minlength=102); p=(1/np.maximum(c,1))[y]**.6; return p/p.sum()
PS=[pw(y) for _,y in S]; P8=pw(Y8[tr])
m=Plain(102); d=torch.load(src); 
while d['o.weight'].shape[0]<102: w=torch.cat([d['o.weight'],d['o.weight'].mean(0,keepdim=True)]); b=torch.cat([d['o.bias'],d['o.bias'].mean()[None]-1]); d=dict(d); d['o.weight']=w; d['o.bias']=b
m.load_state_dict(d); m=m.to(memory_format=torch.channels_last); opt=torch.optim.AdamW(m.parameters(),lr=8e-4,weight_decay=.03); ema={k:v.clone().float() for k,v in m.state_dict().items()}
def prep(x): return (torch.from_numpy(np.ascontiguousarray(x)).permute(0,3,1,2).float()/255).to(memory_format=torch.channels_last)
def aug(x):
    b=x.shape[0]; x=x*(1+(torch.rand(b,1,1,1)-.5)*.5)*(1+(torch.rand(b,3,1,1)-.5)*.2)+(torch.rand(b,1,1,1)-.5)*.16; g=x.mean(1,keepdim=True); s=1+(torch.rand(b,1,1,1)-.5)*.8; x=g+(x-g)*s; f=torch.rand(b)<.5; x[f]=x[f].flip(3)
    h=(torch.rand(b,1,1,1)<.15).float(); x=x*(1-h)+x[:,[1,2,0]]*h*.35+x*h*.65
    if torch.rand(1)<.5: x=x+torch.randn_like(x)*.02
    return x.clamp(0,1)
def test(ix,X,Y):
    e=Plain(102); e.load_state_dict({k:v.to(m.state_dict()[k].dtype) for k,v in ema.items()}); e.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(ix),256): o.append(e(prep(X[ix[i:i+256]])))
    p=torch.cat(o).argmax(1).numpy(); return (p==Y[ix]).mean(),p
t0=time.time(); N=(62,34,18,24,24,26,30,36,52); VX=np.load('VX.npy',mmap_mode='r'); VY=np.load('VY.npy').astype(np.int64); vi=np.sort(r.choice(len(VY),1200,False))
print('до: новый бой %.3f, чужие бои набора %.3f'%(test(te,X8,Y8)[0] if len(te) else 0,test(vi,VX,VY)[0]),flush=True)
for k in range(1,steps+1):
    xs=[];ys=[]
    for (X,Y),p,n in zip(S,PS,N): j=np.sort(r.choice(len(Y),n,p=p)); xs.append(X[j]); ys.append(Y[j])
    if len(tr): j=np.sort(tr[r.choice(len(tr),N[8],p=P8)]); xs.append(X8[j]); ys.append(Y8[j])
    x=aug(prep(np.concatenate(xs))); y=torch.from_numpy(np.concatenate(ys))
    for g in opt.param_groups: g['lr']=8e-4*min(1,k/40)*(.5*(1+np.cos(np.pi*k/steps))*.97+.03)
    with torch.autocast('cpu',torch.bfloat16): z=m(x)
    l=F.cross_entropy(z.float(),y,label_smoothing=.05); opt.zero_grad(set_to_none=True); l.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),2.); opt.step(); q=min(.99,k/(k+20))
    for a,v in m.state_dict().items(): ema[a]=ema[a]*q+v.float()*(1-q) if v.is_floating_point() else v.clone()
    if k%200==0 or k==steps: print(k,'%.0f с ошибка %.3f | новый бой (кадры после %d) %.3f | набор %.3f'%(time.time()-t0,l.item(),lim,test(te,X8,Y8)[0] if len(te) else 0,test(vi,VX,VY)[0]),flush=True)
torch.save({k:v.to(m.state_dict()[k].dtype) for k,v in ema.items()},out)
