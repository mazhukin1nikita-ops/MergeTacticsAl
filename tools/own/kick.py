import numpy as np,torch,time,sys,os,copy,argparse,torch.nn.functional as F
from arena import *; from phone import Phone; from onx import Graph
a=argparse.ArgumentParser(); A=a.add_argument; A('--name'); A('--init'); A('--hours',type=float,default=2); A('--par',type=int,default=48); A('--lr',type=float,default=5e-4); A('--new',type=int,default=8192); A('--steps',type=int,default=20); A('--buf',type=int,default=400000); A('--hog',type=float,default=.6); A('--resume',type=int,default=0); a=a.parse_args()
torch.set_num_threads(int(os.environ.get('TH','1'))); rng=np.random.default_rng(int(time.time()))
class Teach(Golem):
    def __init__(s): super().__init__(1); s.g=Graph('/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx',True)
    def out(s,o,m,buffs):
        A=[];B=[]
        z=s.conv(o,buffs)
        for i in range(0,len(o),64): x=s.g.run(dict(observations=torch.from_numpy(z[i:i+64]),masks=torch.from_numpy(m[i:i+64].astype(bool)))); A.append(x[0]); B.append(x[1])
        return torch.cat(A).float(),torch.cat(B).float()
def meta():
    L=open('/home/claude/w/MergeTacticsAI/app/src/main/assets/live/decks.txt').read().strip().split('\n'); K=L[0].split(); D=[];W=[]
    for l in L[1:1500]:
        z=l.split(); c=[K[int(x)] for x in z[1:]]
        if len(c)==8 and all(x in CARD for x in c): D.append([CARD[x] for x in c]); W.append(float(z[0])**.5)
    return D,np.array(W)/sum(W)
MD,MW=meta(); HOG=deck('Хог 2.6'); BASE=[deck(k) for k in DECKS]; print('колод',len(MD),flush=True)
def rand_deck(): return BASE[rng.integers(len(BASE))] if rng.random()<.4 else MD[rng.choice(len(MD),p=MW)]
TK=24
class Buf:
    def __init__(s,cap): s.cap=cap; s.n=0; s.k=0; s.h=np.zeros((cap,224),np.int32); s.r=[None]*cap; s.m=np.zeros((cap,289),np.uint8); s.p=np.zeros(cap,np.float32); s.c=np.zeros((cap,4),np.float32); s.ti=np.zeros((cap,4,TK),np.int16); s.tp=np.zeros((cap,4,TK),np.float16); s.w=np.zeros(cap,np.float32); s.res=np.zeros(cap,np.float32); s.ep=np.zeros(cap,np.int64)
    def add(s,o,m,p,c,ti,tp,ep):
        ix=(s.k+np.arange(len(o)))%s.cap; s.h[ix]=o[:,:224]; s.m[ix]=np.packbits(m.astype(bool),axis=1); s.p[ix]=p; s.c[ix]=c; s.ti[ix]=ti; s.tp[ix]=tp; s.ep[ix]=ep; s.res[ix]=np.nan; R=o[:,224:].reshape(len(o),200,34)
        for j,i in enumerate(ix): z=R[j,:o[j,48]]; s.r[i]=z[z[:,1]>0][:,[1,2,3,4,5,6,7,8,17]].astype(np.int32)
        s.k=(s.k+len(o))%s.cap; s.n=min(s.cap,s.n+len(o))
    def get(s,ix):
        o=np.zeros((len(ix),7024),np.int32); o[:,:224]=s.h[ix]
        for j,i in enumerate(ix):
            z=s.r[i]; q=np.zeros((len(z),34),np.int32); q[:,[1,2,3,4,5,6,7,8,17]]=z; o[j,224:224+34*len(z)]=q.ravel(); o[j,48]=len(z)
        return o,np.unpackbits(s.m[ix],axis=1)[:,:2307],s.p[ix],s.c[ix],s.ti[ix],s.tp[ix],s.res[ix]
def targets(l,t,m):
    N=len(l); tm=torch.from_numpy(m[:,1:2305].reshape(N,4,576).astype(bool)); can=tm.any(2); p=1-torch.exp(l[:,0]); c=torch.softmax(torch.where(can,l[:,1:5],torch.tensor(-1e9)).double()/.25,1).float(); q=torch.softmax(torch.where(tm,t.reshape(N,4,576),torch.tensor(-1e9)).double()/.25,2).float(); v,i=q.topk(TK,2); return p,c,i,v
P=a.par; env=VectorBattle(P,int(os.environ.get('TH','1')),tables=TAB,config=LadderConfig()); env._env.set_autoreset(False); one=None
T=Teach(); buf=Buf(a.buf); d=torch.load('%s.pt'%a.name if a.resume else a.init,weights_only=False); m=Net(d.get('c',96),d.get('blocks',8)); m.load_state_dict(d['net']); ema=copy.deepcopy(m); act=Own(dict(net=m.state_dict(),c=d.get('c',96),blocks=d.get('blocks',8)),heat=.7); n=act.n.train(); mp=dict(m.named_parameters()); np_=dict(n.named_parameters()); ep_=dict(ema.named_parameters())
for x in np_.values(): x.requires_grad_(True)
opt=torch.optim.AdamW([dict(params=[p for k,p in mp.items() if p.ndim>1 and 'name' not in k and 'q0' not in k and 'pos' not in k],weight_decay=.02),dict(params=[p for k,p in mp.items() if not(p.ndim>1 and 'name' not in k and 'q0' not in k and 'pos' not in k)],weight_decay=0)],lr=a.lr,betas=(.9,.98))
# Каждый бой — свой маленький вектор: так их можно начинать порознь.
E=[VectorBattle(1,1,tables=TAB,config=LadderConfig()) for _ in range(P)]
for e in E: e._env.set_autoreset(False)
ph=[Phone(P,1),Phone(P,2)]; side=np.zeros(P,int); hog=np.zeros(P,bool); teach=np.zeros(P,bool); prev=[[None]*P,[None]*P]; hold=np.zeros(P,int); eid=np.zeros(P,np.int64); cnt=0; stat=[]
def begin(i):
    global cnt
    cnt+=1; eid[i]=cnt; side[i]=rng.integers(2); hog[i]=rng.random()<a.hog; D=[None,None]; D[side[i]]=HOG if hog[i] else rand_deck(); D[1-side[i]]=rand_deck(); teach[i]=rng.random()<.2; E[i].reset([int(rng.integers(1<<30))],[D[0]],[D[1]]); ph[0].reset(i); ph[1].reset(i); prev[0][i]=prev[1][i]=None; hold[i]=0
for i in range(P): begin(i)
BD=torch.compile(n.board,dynamic=False); t0=time.time(); step=0; run=None; labels=0; rows=0
def collect(need):
    global labels
    got=0
    while got<need:
        O=np.stack([E[i].observations[0] for i in range(P)]); M=np.stack([E[i].masks[0] for i in range(P)]); acts=np.zeros((P,2),np.int32)
        for w in (0,1): # 0 — ученик, 1 — соперник-учитель
            s=side if w==0 else 1-side; o=O[np.arange(P),s]; mk=M[np.arange(P),s]; I=np.nonzero(mk[:,1:2305].any(1))[0]; noisy=ph[w].see(np.arange(P),o)
            if len(I):
                l,t=T.out(o[I],mk[I],env.buff_names); p,c,ti,tv=targets(l,t,mk[I]); go=rng.random(len(I))<p.numpy(); sl=torch.multinomial(c,1)[:,0]; tt=torch.multinomial(tv[torch.arange(len(I)),sl]+1e-9,1)[:,0]; ta=np.where(go,1+sl.numpy()*576+ti[torch.arange(len(I)),sl,tt].numpy(),0)
                # Ученик видит кадр на один шаг старше, но рука и эликсир — уже по маске нынешнего.
                ok=list(range(len(I)))
                if ok:
                    J=I[ok]; so=noisy[J]; buf.add(so,mk[J],p.numpy()[ok],c.numpy()[ok],ti.numpy()[ok],tv.numpy()[ok],eid[J]*2+w); got+=len(ok); labels+=len(ok)
                    if w==1: acts[I,s[I]]=ta
                    else:
                        st=[k for k,i in enumerate(J) if not teach[i] and hold[i]<=0]
                        if st: z=act.act(so[st],mk[J[st]],rng); acts[J[st],s[J[st]]]=z; hold[J[st]]=np.where(z>0,2,0)
                        tc=[j for j in ok if teach[I[j]]]; acts[I[tc],s[I[tc]]]=ta[tc]
            for i in range(P): prev[w][i]=noisy[i]
        hold[:]-=1
        for i in range(P):
            E[i].step(acts[i:i+1])
            if E[i].dones[0]:
                r=E[i].rewards[0,side[i]]; o=E[i].observations[0,side[i]]; hp=lambda q:sum(o[q+2*k]/max(1,o[q+2*k+1]) for k in range(3))/3; stat.append((bool(hog[i]),bool(teach[i]),(r+1)/2,o[4]-o[5]+hp(36)-hp(42))); x=buf.ep==eid[i]*2; buf.res[x]=(r+1)/2; x=buf.ep==eid[i]*2+1; buf.res[x]=(1-r)/2; begin(i)
def learn(k):
    global run,step
    for _ in range(k):
        ix=rng.integers(0,buf.n,1024) if buf.n<20000 else np.where(rng.random(1024)<.4,(buf.k-1-rng.integers(0,min(buf.n,a.new*2),1024))%buf.cap,rng.integers(0,buf.n,1024)); o,mk,p,c,ti,tp,res=buf.get(ix)
        if rng.random()<.5: # зеркало
            R=o[:,224:].reshape(1024,200,34); R[:,:,4]=np.where(R[:,:,1]>0,18000-R[:,:,4],0); o[:,[66,70,74,78]]=18000-o[:,[66,70,74,78]]; o[:,[38,39,40,41]]=o[:,[40,41,38,39]]; o[:,[44,45,46,47]]=o[:,[46,47,44,45]]; mk=mk.copy(); q=mk[:,1:2305].reshape(1024,4,32,18)[:,:,:,::-1].reshape(1024,2304).copy(); mk[:,1:2305]=q; ti=(ti//18)*18+17-ti%18
        b=obs2batch(o,mk)
        for z in('f','G','hf','age'): b[z]=b[z].bfloat16()
        g,G=data.features(n,b); h,f=BD(g.contiguous(memory_format=torch.channels_last),G.bfloat16()); cs,q=n.cards(h,b['hand'],b['hf']); gate=n.gate(h)[:,0].float()-act.shift; val=n.value(h)[:,0].float()
        p=torch.from_numpy(p); c=torch.from_numpy(c); w=(p+.03).clamp(max=1); lg=F.binary_cross_entropy_with_logits(gate,p); lc=(-(c*F.log_softmax(cs.float().masked_fill(~b['can'],-1e9),1).clamp(min=-30)).sum(1)*w).sum()/w.sum()
        sl=torch.multinomial(c+1e-9,1)[:,0]; j=torch.multinomial(w,512); tl=(torch.bmm(n.q(q[j,sl[j]])[:,None],f[j].flatten(2))[:,0].float()+n.q0(b['hand'][j,sl[j]]).float()).masked_fill(~b['tm'][j,sl[j]],-1e9); lp=F.log_softmax(tl,1); tt=torch.from_numpy(ti.astype(np.int64))[j,sl[j]]; tv=torch.from_numpy(tp.astype(np.float32))[j,sl[j]]; lt=-(lp.gather(1,tt).clamp(min=-30)*tv).sum(1).mean()
        rs=torch.from_numpy(res); ok=~torch.isnan(rs); lv=F.binary_cross_entropy_with_logits(val[ok],rs[ok]) if ok.any() else torch.zeros(())
        l=2*lg+.7*lc+.5*lt+.3*lv; l.backward()
        for z in opt.param_groups: z['lr']=a.lr*min(1,(step+1)/60)*max(.1,1-(time.time()-t0)/3600/a.hours)
        for kk,x in np_.items(): mp[kk].grad=None if x.grad is None else x.grad.float(); x.grad=None
        torch.nn.utils.clip_grad_norm_(m.parameters(),1.); opt.step(); step+=1; de=min(.995,(1+step)/(10+step))
        with torch.no_grad():
            for kk,x in mp.items(): np_[kk].copy_(x); ep_[kk].lerp_(x,1-de)
        v=np.array([lg.item(),lc.item(),lt.item(),lv.item()]); run=v if run is None else .97*run+.03*v
cyc=0
while time.time()-t0<a.hours*3600:
    collect(a.new); learn(a.steps); cyc+=1
    H=[x for x in stat[-300:] if x[0] and not x[1]]; Q=[x for x in stat if x[1] and x[0]]
    print(time.strftime('%H:%M'),'меток %dk шагов %d'%(labels/1000,step),np.round(run,3),'| Хог 2.6: %d боёв побед %.0f%% башни %+.2f | учитель за Хога: %d боёв %.0f%% %+.2f'%(len(H),100*np.mean([x[2] for x in H] or [0]),np.mean([x[3] for x in H] or [0]),len(Q),100*np.mean([x[2] for x in Q] or [0]),np.mean([x[3] for x in Q] or [0])),flush=True)
    torch.save(dict(net=ema.state_dict(),c=d.get('c',96),blocks=d.get('blocks',8),step=step),'%s.pt'%a.name)
