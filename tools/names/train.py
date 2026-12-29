import sys,os,time,numpy as np,torch; from bench_m import *; from gen import CL,NONE; import ev7
torch.set_num_threads(2); ep=int(sys.argv[1]); out=sys.argv[2]; init=sys.argv[3] if len(sys.argv)>3 else None; lr0=float(sys.argv[4]) if len(sys.argv)>4 else 3e-3
X=np.load('X.npy',mmap_mode='r'); Y=np.load('Y.npy').astype(np.int64); n=int((Y>=0).sum()); Y=Y[:n]; VX=np.load('VX.npy'); VY=np.load('VY.npy').astype(np.int64)
cnt=np.bincount(Y,minlength=100); EX=os.environ.get('EX','2').split(','); X2=np.concatenate([np.load('X%s.npy'%e) for e in EX]); Y2=np.concatenate([np.load('Y%s.npy'%e) for e in EX]).astype(np.int64); c2=np.bincount(Y2,minlength=100); p2=(1/np.maximum(c2,1))[Y2]**.6; p2/=p2.sum(); K=40; w=(1/np.maximum(cnt,1))**.35; pw=w[Y]; pw/=pw.sum(); m=Plain().to(memory_format=torch.channels_last)
if init: m.load_state_dict(torch.load(init))
dec=[p for p in m.parameters() if p.ndim>1]; nod=[p for p in m.parameters() if p.ndim<=1]; opt=torch.optim.AdamW([{'params':dec,'weight_decay':.03},{'params':nod,'weight_decay':0}],lr=lr0); B=256; steps=ep*(n//B); sch=torch.optim.lr_scheduler.OneCycleLR(opt,lr0,total_steps=steps,pct_start=.06); r=np.random.default_rng(1); ema={k:v.clone() for k,v in m.state_dict().items()}
def prep(x): return (torch.from_numpy(np.ascontiguousarray(x)).permute(0,3,1,2).float()/255).to(memory_format=torch.channels_last)
def aug(x):
    b=x.shape[0]; x=x*(1+(torch.rand(b,1,1,1)-.5)*.5)*(1+(torch.rand(b,3,1,1)-.5)*.2)+(torch.rand(b,1,1,1)-.5)*.16; g=x.mean(1,keepdim=True); s=1+(torch.rand(b,1,1,1)-.5)*.8; x=g+(x-g)*s; f=torch.rand(b)<.5; x[f]=x[f].flip(3)
    h=(torch.rand(b,1,1,1)<.15).float(); x=x*(1-h)+x[:,[1,2,0]]*h*.35+x*h*.65
    if torch.rand(1)<.5: x=x+torch.randn_like(x)*.02
    return x.clamp(0,1)
def test(m,X):
    m.eval(); o=[]
    with torch.no_grad(),torch.autocast('cpu',torch.bfloat16):
        for i in range(0,len(X),256): o.append(m(prep(X[i:i+256])).float())
    m.train(); return torch.cat(o).softmax(1).numpy()
X7,L7=ev7.crops(); t0=time.time(); k=0
for e in range(ep):
    o=r.choice(n,n,p=pw); tot=0
    for i in range(0,n-B+1,B):
        j=np.sort(o[i:i+B-K]); u=r.choice(len(X2),K,p=p2); x=aug(prep(np.concatenate([X[j],X2[u]]))); y=torch.from_numpy(np.concatenate([Y[j],Y2[u]]))
        with torch.autocast('cpu',torch.bfloat16): z=m(x)
        l=F.cross_entropy(z.float(),y,label_smoothing=.05); opt.zero_grad(set_to_none=True); l.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),2.); opt.step(); sch.step(); tot+=l.item(); k+=1
        if k%8==0:
            d=min(.995,k/(k+400))**8 if k>400 else .5
            for q,v in m.state_dict().items(): ema[q]=ema[q]*d+v*(1-d) if v.is_floating_point() else v.clone()
    em=Plain().to(memory_format=torch.channels_last); em.load_state_dict(ema); p=test(em,VX); a=(p.argmax(1)==VY).mean(); p7=test(em,X7); q=p7.argmax(1); nm=[(CL+['none'])[i] for i in q]; u=[a_==b[0] for a_,b in zip(nm,L7) if b[0]!='none']; g=[a_=='none' for a_,b in zip(nm,L7) if b[0]=='none']
    hh=[(a_==b[0],b[0]) for a_,b in zip(nm,L7) if b[2]>75]; print('вторая половина боя: имя %.3f, мусор %.3f'%(np.mean([x for x,y in hh if y!='none']),np.mean([x for x,y in hh if y=='none']))); print('эпоха %d ошибка %.3f | чужие бои набора: имя %.3f, без «не войско» %.3f | бой 28.12: имя %.3f, мусор отсеян %.3f | %.0f с'%(e+1,tot/(n//B),a,(p[:,:NONE].argmax(1)==VY).mean(),np.mean(u),np.mean(g),time.time()-t0),flush=True); torch.save(ema,out)
