"""Самоигра под одну колоду: PPO поверх модели, выученной у учителя. Два процесса: один играет, другой учится.
Актёр видит поле с помехами телефона, соперники — точное поле. Критик на обучении подглядывает в руку соперника, в игру он не идёт.
  python3 ppo.py act|learn --name p1 --init k1.pt"""
import numpy as np,torch,time,sys,os,copy,argparse,pickle,glob,torch.nn.functional as F
from arena5 import *; from phone import Phone
a=argparse.ArgumentParser(); A=a.add_argument; A('role'); A('--name'); A('--init'); A('--par',type=int,default=64); A('--chunk',type=int,default=8192); A('--lr',type=float,default=1e-4); A('--bs',type=int,default=1024); A('--epochs',type=int,default=1); A('--golem',type=float,default=.3); A('--human',type=float,default=.3); A('--klb',type=float,default=.03); A('--klmin',type=float,default=.005); A('--ent',type=float,default=.002); A('--gam',type=float,default=.998); A('--lam',type=float,default=.95); A('--hours',type=float,default=6); A('--tower',type=float,default=.5); A('--warm',type=int,default=6); A('--every',type=int,default=12); A('--trade',type=float,default=.025); A('--heat',type=float,default=.5); A('--mb',type=int,default=4); a=a.parse_args()
torch.set_num_threads(int(os.environ.get('TH','1'))); W='/dev/shm/%s/'%a.name; os.makedirs(W,exist_ok=True); L25=float(np.log(25.)); HT=a.heat
HOG=[CARD[c] for c in 'hog musketeer ice_golem ice_spirit skeletons cannon fireball log'.split()]; HOGK=[CARD[c] for c in 'hog musketeer ice_golem ice_spirit skeletons knight fireball log'.split()]
EC=[1,2,3,4,5,6,7,8,17]
def prices():
    """Сколько эликсира стоит одно войско: цена карты, поделённая на число войск. По ней считаем размены."""
    P=np.zeros(UNK+2,np.float32); U={l.split()[1]:int(l.split()[2]) for l in open('/home/claude/w/own/names_own.txt') if l[0]=='U'}
    for f in ('duel/cards.txt','live/cards_extra.txt'):
        for l in open('/home/claude/w/MergeTacticsAI/app/src/main/assets/'+f,encoding='utf-8'):
            if l[:2]!='C ': continue
            z=l[2:].rstrip('\n').split('|'); sq=[q.split(',') for q in z[5].split(';') if q] if len(z)>5 else []; n=sum(int(q[1]) for q in sq if len(q)>1)
            for q in sq:
                if len(q)>1 and q[0] in U and n: c=float(z[3])/n; i=U[q[0]]; P[i]=c if P[i]==0 else min(P[i],c)
    P[P==0]=1.; return P
PR=prices()
def phi(o):
    """Свой эликсир и войска минус чужие, в каплях; и четыре слагаемых по половинам поля для критика."""
    n=o[48]; r=o[224:224+34*n].reshape(n,34); r=r[r[:,1]==1]; c=PR[np.clip(r[:,3],0,UNK+1)]*np.where((r[:,6]<0)|(r[:,7]<=0),1.,np.clip(r[:,6]/np.maximum(r[:,7],1),0,1)); own=r[:,2]==0; low=r[:,5]<16000
    m=np.array([c[own&low].sum(),c[own&~low].sum(),c[~own&low].sum(),c[~own&~low].sum()],np.float32); return m
class Crit(torch.nn.Module):
    """Оценка положения: общий вектор сети плюс то, чего игрок не видит, — рука и эликсир соперника."""
    def __init__(s): super().__init__(); s.f=torch.nn.Sequential(torch.nn.Linear(256+K+13,192),torch.nn.ReLU(),torch.nn.Linear(192,1)); s.pub=torch.nn.Linear(256,1)
    def forward(s,h,name,pc,pf): e=(name(pc).float().detach()*(pc!=NO).float()[...,None]).sum(1); return s.f(torch.cat([h.float(),e,pf],1))[:,0]
def fwd(n,b,bd=None):
    for k in('f','G','hf','age'): b[k]=b[k].bfloat16()
    g,G=data.features(n,b); h,f=(bd or n.board)(g.contiguous(memory_format=torch.channels_last),G.bfloat16()); cs,q=n.cards(h,b['hand'],b['hf']); return h,f,q,n.gate(h)[:,0].float()-L25,cs.float().masked_fill(~b['can'],-1e9)/HT
def tiles(n,b,f,q,sl): j=torch.arange(len(sl)); return (torch.bmm(n.q(q[j,sl])[:,None],f.flatten(2))[:,0].float()+n.q0(b['hand'][j,sl]).float()).masked_fill(~b['tm'][j,sl],-1e9)/HT
def bf(m): n=copy.deepcopy(m).to(memory_format=torch.channels_last).bfloat16(); return n
def load(p,c=96,bl=8):
    d=torch.load(p,weights_only=False); m=Net(d.get('c',c),d.get('blocks',bl)); m.load_state_dict(d['net']); return m,d
def priv(o,mat,el0): # o — поле соперника без помех
    cid=lambda z:torch.from_numpy(np.where((z<0)|(z>=UNK),NO,z).astype(np.int64)); hp=o[:,36:48:2]/np.maximum(o[:,37:48:2],1); return cid(o[:,7:11]),torch.from_numpy(np.concatenate([o[:,2:3]/1e5,o[:,0:1]/6000.,hp,el0[:,None]/1e5,mat/10.],1).astype(np.float32))
def meta():
    L=open('/home/claude/w/MergeTacticsAI/app/src/main/assets/live/decks.txt').read().strip().split('\n'); Q=L[0].split(); D=[];P=[]
    for l in L[1:]:
        z=l.split(); c=[Q[int(x)] for x in z[1:]]
        if len(c)==8 and all(x in CARD for x in c): D.append([CARD[x] for x in c]); P.append(float(z[0])**.5)
    return D,np.array(P)/sum(P)
class Player:
    """Соперник — своя сеть: снимок самой себя или ученик людей."""
    def __init__(s,m,heat=1.): s.n=bf(m).eval(); s.heat=heat
    @torch.no_grad()
    def act(s,o,m,rng):
        b=obs2batch(o,m); h,f,q,g,cs=fwd(s.n,b); go=rng.random(len(o))<torch.sigmoid(g).numpy(); sl=torch.multinomial(torch.softmax(cs/s.heat,1),1)[:,0]; tl=tiles(s.n,b,f,q,sl); t=torch.multinomial(torch.softmax(tl/s.heat,1),1)[:,0]; return np.where(go,1+sl.numpy()*576+t.numpy(),0)
def actor():
    torch.manual_seed(int(time.time())); rng=np.random.default_rng(int(time.time())); MD,MW=meta(); P=a.par; print('колод',len(MD),flush=True)
    E=[VectorBattle(1,1,tables=TAB,config=LadderConfig()) for _ in range(P)]; [e._env.set_autoreset(False) for e in E]; buffs=E[0].buff_names
    m,_=load(a.init); n=bf(m).eval(); cr=Crit(); ver=-1; G=GolemT(); hum=Player(load('h1.pt')[0],1.); pool=[]; cur=None; ph=Phone(P,1); side=np.zeros(P,int); kind=np.zeros(P,int); full=np.zeros(P,int); T=[[] for _ in range(P)]; last=np.zeros(P); acc=np.zeros(P); el=np.zeros(P,int); out=[]; nout=0; stat=[]; k=0; t0=time.time(); clean=np.zeros(P,bool); cnt=np.zeros(P,int); mat=np.zeros((P,4),np.float32); pot=np.zeros(P)
    def diff(i): o=E[i].observations[0,side[i]]; f=lambda q:sum(max(0,o[q+2*z])/max(1,o[q+2*z+1]) for z in range(3)); return f(36)-f(42)
    def poten(i): o=E[i].observations[0,side[i]]; q=E[i].observations[0,1-side[i]]; mat[i]=phi(o); return a.trade*(o[2]/1e4-q[2]/1e4+mat[i,0]+mat[i,1]-mat[i,2]-mat[i,3])
    def begin(i):
        side[i]=rng.integers(2); u=rng.random(); kind[i]=1 if u<a.golem else 2 if u<a.golem+a.human else 3; D=[None,None]; D[side[i]]=HOGK if rng.random()<.5 else HOG
        D[1-side[i]]=MD[rng.choice(len(MD),p=MW)] if kind[i]!=3 or rng.random()<.0 else (HOGK if rng.random()<.5 else HOG); clean[i]=rng.random()<.15; E[i].reset([int(rng.integers(1<<30))],[D[0]],[D[1]]); ph.reset(i); T[i]=[]; cnt[i]=0; last[i]=diff(i); pot[i]=poten(i); acc[i]=0; el[i]=0
    def close(i,boot):
        nonlocal nout
        S=T[i]
        if not S: return
        adv=0.; nv=boot
        for x in reversed(S):
            g=a.gam**x['k']; d=x['r']+g*nv-x['v']; adv=d+g*a.lam*adv; x['adv']=adv; x['ret']=adv+x['v']; nv=x['v']
        out.extend(S); nout+=len(S); T[i]=[]
    for i in range(P): begin(i)
    while time.time()-t0<a.hours*3600:
        w=sorted(glob.glob(W+'w_*.pt'))
        if w and w[-1]!=ver:
            try: d=torch.load(w[-1],weights_only=False); m.load_state_dict(d['net']); cr.load_state_dict(d['crit']); n=bf(m).eval(); ver=w[-1]; v=d['ver']
            except Exception as e: print('жду веса',e)
            else:
                if v%a.every==0 or not pool: pool.append(Player(m)); pool=pool[-14:] if len(pool)<=14 else [pool[z] for z in sorted(set(np.linspace(0,len(pool)-1,14).astype(int)))]; cur=pool[-1]
        if len(glob.glob(W+'c_*.pkl'))>2: time.sleep(.5); continue
        O=np.stack([e.observations[0] for e in E]); M=np.stack([e.masks[0] for e in E]); acts=np.zeros((P,2),np.int32); I=np.arange(P); o=O[I,side]; mk=M[I,side]; fo=O[I,1-side]; fm=M[I,1-side]
        noisy=ph.see(I,o); noisy[clean]=o[clean]; J=np.nonzero(mk[:,1:2305].any(1))[0]
        if len(J):
            with torch.no_grad():
                b=obs2batch(noisy[J],mk[J]); h,f,q,g,cs=fwd(n,b); pc,pf=priv(fo[J],mat[J],o[J,2]); v=cr(h,n.name,pc,pf).numpy(); lc=F.log_softmax(cs,1); sl=torch.multinomial(lc.exp(),1)[:,0]; tl=F.log_softmax(tiles(n,b,f,q,sl),1); tt=torch.multinomial(tl.exp(),1)[:,0]; go=torch.rand(len(J))<torch.sigmoid(g); r=torch.arange(len(J)); lp=torch.where(go,F.logsigmoid(g)+lc[r,sl]+tl[r,tt],F.logsigmoid(-g)).numpy(); go=go.numpy(); sl=sl.numpy(); tt=tt.numpy()
            for z,i in enumerate(J):
                if T[i]: x=T[i][-1]; x['r']=acc[i]; x['k']=el[i]
                acc[i]=0; el[i]=0; nn=noisy[i,48]; R=noisy[i,224:224+34*nn].reshape(nn,34); R=R[R[:,1]>0][:,EC]
                T[i].append(dict(h=noisy[i,:224].copy(),e=R.copy(),m=np.packbits(mk[i].astype(bool)),a=(int(go[z]),int(sl[z]),int(tt[z])),lp=float(lp[z]),v=float(v[z]),pc=pc[z].numpy().astype(np.int16),pf=pf[z].numpy(),r=0.,k=1,kd=int(kind[i])))
                if go[z]: acts[i,side[i]]=1+sl[z]*576+tt[z]; cnt[i]+=1
            if nout+sum(map(len,T))>=a.chunk+P:
                # Кусок готов: недоигранные бои продолжаются, их хвост оцениваем критиком.
                for z,i in enumerate(J):
                    if len(T[i])>1: x=T[i].pop(); keep=x; close(i,float(v[z])); T[i]=[keep]
                X=out; out=[]; nout=0; k+=1; tmp=W+'t.tmp'; pickle.dump(X,open(tmp,'wb')); os.rename(tmp,W+'c_%06d.pkl'%k)
                S=stat[-400:]; f1=lambda kd:[x for x in S if x[0]==kd]; print(time.strftime('%H:%M'),'кусок %d (%.0f реш/с) веса %s'%(k,k*a.chunk/(time.time()-t0),os.path.basename(str(ver))[2:-3]),' | '.join('%s %d: %.0f%% %+.2f'%(nm,len(f1(kd)),100*np.mean([x[1] for x in f1(kd)] or [0]),np.mean([x[2] for x in f1(kd)] or [0])) for kd,nm in((1,'GolemSmash'),(2,'люди'),(3,'себя'))),'| карт за бой %.0f'%np.mean([x[3] for x in S] or [0]),'боёв',len(stat),flush=True)
        for kd,ag in ((1,G),(2,hum),(3,None)):
            Q=np.nonzero((kind==kd)&fm[:,1:2305].any(1))[0]
            if len(Q)==0: continue
            if kd==1: z=ag.act(fo[Q],fm[Q],rng,buffs)
            else:
                pl=ag or (pool[(k//2+int(rng.integers(2)))%len(pool)] if pool and rng.random()<.0 else None)
                if kd==2: z=ag.act(fo[Q],fm[Q],rng)
                else:
                    # Половина боёв с собой — против нынешней версии, половина — против одной из прошлых; прошлая меняется раз в несколько кусков.
                    z=np.zeros(len(Q),np.int64); new=Q%2==0; old=pool[(k//3)%len(pool)] if pool else None
                    for s_,pp in ((new,cur),(~new,old)):
                        if s_.any() and pp is not None: z[s_]=pp.act(fo[Q[s_]],fm[Q[s_]],rng)
            acts[Q,1-side[Q]]=z
        for i in range(P):
            E[i].step(acts[i:i+1]); el[i]+=1; d=diff(i); fin=bool(E[i].dones[0]); np_=0. if fin else poten(i); acc[i]+=a.gam**(el[i]-1)*(a.tower*(d-last[i])+a.gam*np_-pot[i]); last[i]=d; pot[i]=np_
            if E[i].dones[0]:
                r=float(E[i].rewards[0,side[i]]); acc[i]+=a.gam**(el[i]-1)*r
                if T[i]: T[i][-1]['r']=acc[i]; T[i][-1]['k']=el[i]
                nc=int(cnt[i])
                close(i,0.); stat.append((int(kind[i]),(r+1)/2,d,nc)); begin(i)
def pack(X):
    B=len(X); o=np.zeros((B,7024),np.int32)
    for i,x in enumerate(X): o[i,:224]=x['h']; e=x['e']; q=np.zeros((len(e),34),np.int32); q[:,EC]=e; o[i,224:224+34*len(e)]=q.ravel(); o[i,48]=len(e)
    return o,np.unpackbits(np.stack([x['m'] for x in X]),axis=1)[:,:2307]
def learner():
    m,d=load(a.init); cr=Crit(); base=bf(m).eval(); n=bf(m); mp=dict(m.named_parameters()); np_=dict(n.named_parameters()); [x.requires_grad_(True) for x in np_.values()]; ema=copy.deepcopy(m); ep=dict(ema.named_parameters())
    opt=torch.optim.AdamW([dict(params=list(m.parameters()),lr=a.lr,weight_decay=0),dict(params=list(cr.parameters()),lr=1e-3,weight_decay=0)],betas=(.9,.99),eps=1e-6); ver=0; step=0; t0=time.time(); seen=0; fl=[ (k,p) for k,p in mp.items() if k.startswith('value')]
    if os.path.exists(a.name+'.pt') and os.environ.get('RESUME'): z=torch.load(a.name+'.pt',weights_only=False); m.load_state_dict(z['m']); ema.load_state_dict(z['net']); cr.load_state_dict(z['crit']); opt.load_state_dict(z['opt']); ver=z['ver']; [np_[k].data.copy_(p) for k,p in mp.items()]
    def save():
        torch.save(dict(net=m.state_dict(),crit=cr.state_dict(),ver=ver),W+'x.tmp'); os.rename(W+'x.tmp',W+'w_%06d.pt'%ver)
        for q in sorted(glob.glob(W+'w_*.pt'))[:-2]: os.remove(q)
    save(); BN=torch.compile(n.board,dynamic=False); BB=torch.compile(base.board,dynamic=False)
    while time.time()-t0<a.hours*3600+600:
        C=sorted(glob.glob(W+'c_*.pkl'))
        if not C: time.sleep(.3); continue
        X=pickle.load(open(C[0],'rb')); os.remove(C[0]); adv=np.array([x['adv'] for x in X],np.float32); ret=np.array([x['ret'] for x in X],np.float32); val=np.array([x['v'] for x in X],np.float32); ev=1-np.var(ret-val)/max(1e-6,np.var(ret)); ad=(adv-adv.mean())/(adv.std()+1e-6); ad=np.clip(ad,-5,5); ver+=1; warm=ver<=a.warm; S=[]; nmb=0; beta=max(a.klmin,a.klb*(1-(time.time()-t0)/3600/a.hours)); seen+=len(X)
        lr=a.lr*min(1,ver/20)*max(.1,1-(time.time()-t0)/3600/a.hours)
        for ep_ in range(a.epochs):
            pm=np.random.permutation(len(X)); stop=False
            for s in range(0,len(X)-a.bs+1,a.bs):
                ix=pm[s:s+a.bs]; Y=[X[i] for i in ix]; o,mk=pack(Y); b=obs2batch(o,mk); b0={k:v for k,v in b.items()}; h,f,q,g,cs=fwd(n,b,BN); act=np.array([x['a'] for x in Y]); go=torch.from_numpy(act[:,0]>0); sl=torch.from_numpy(act[:,1]); tt=torch.from_numpy(act[:,2]); r=torch.arange(len(Y)); lc=F.log_softmax(cs,1); tl=F.log_softmax(tiles(n,b,f,q,sl),1); lp=torch.where(go,F.logsigmoid(g)+lc[r,sl]+tl[r,tt],F.logsigmoid(-g)); old=torch.tensor([x['lp'] for x in Y]); A_=torch.from_numpy(ad[ix]); R_=torch.from_numpy(ret[ix]); pc=torch.from_numpy(np.stack([x['pc'] for x in Y]).astype(np.int64)); pf=torch.from_numpy(np.stack([x['pf'] for x in Y])); v=cr(h,n.name,pc,pf)
                with torch.no_grad(): h0,f0,q0,g0,cs0=fwd(base,b0,BB); lc0=F.log_softmax(cs0,1); tl0=F.log_softmax(tiles(base,b0,f0,q0,sl),1); p0=torch.sigmoid(g0)
                p=torch.sigmoid(g); kg=p0*(F.logsigmoid(g0)-F.logsigmoid(g))+(1-p0)*(F.logsigmoid(-g0)-F.logsigmoid(-g)); kc=(lc0.exp()*(lc0-lc).clamp(-30,30)).sum(1); kt=(tl0.exp()*(tl0-tl).clamp(-30,30)).sum(1); wt=torch.maximum(p0,p).detach().clamp(min=.02); kl=(kg+wt*(kc+kt)).mean()
                ra=(lp-old).clamp(-10,10).exp(); pg=-torch.minimum(ra*A_,ra.clamp(.8,1.2)*A_).mean(); vl=F.smooth_l1_loss(v,R_); vp=F.smooth_l1_loss(cr.pub(h.detach().float())[:,0],R_); en=(-(p*F.logsigmoid(g)+(1-p)*F.logsigmoid(-g))+p*(-(lc.exp()*lc.clamp(min=-30)).sum(1)-(tl.exp()*tl.clamp(min=-30)).sum(1))).mean()
                l=(0. if warm else 1.)*(pg+beta*kl-a.ent*en)+.5*vl+.5*vp; (l/a.mb).backward(); ak=(old-lp).mean().item(); S.append([pg.item(),vl.item(),en.item(),kl.item(),ak,((ra-1).abs()>.2).float().mean().item(),0.,vp.item(),(p-p0).mean().item()]); nmb+=1
                if nmb%a.mb: continue
                for k,x in np_.items(): mp[k].grad=None if x.grad is None else x.grad.float(); x.grad=None
                if warm:
                    for x in mp.values(): x.grad=None
                gn=torch.nn.utils.clip_grad_norm_(m.parameters(),.5) if not warm else torch.zeros(()); torch.nn.utils.clip_grad_norm_(cr.parameters(),1.); opt.param_groups[0]['lr']=lr; opt.step(); opt.zero_grad(); step+=1
                with torch.no_grad():
                    for k,x in mp.items(): np_[k].copy_(x); ep[k].lerp_(x,.01)
                S[-1][6]=float(gn)*len(S)
                if np.mean([x[4] for x in S[-a.mb:]])>.02 and not warm: stop=True; break
            if stop: break
        save(); q=np.mean(S,0)
        if ver%4==0 or ver<8: print(time.strftime('%H:%M'),'обучено %dk, вес %d: pg %+.4f оценка %.4f (объяснено %.2f) энтропия %.3f до учителя %.3f сдвиг %.4f обрезано %.2f град %.2f оценка без подсказки %.4f чаще учителя %+.3f частей %d'%(seen/1000,ver,*q[:2],ev,*q[2:],len(S)),'ход %.3f'%np.mean([x['a'][0] for x in X]),flush=True)
        if ver%10==0: torch.save(dict(net=ema.state_dict(),m=m.state_dict(),crit=cr.state_dict(),opt=opt.state_dict(),ver=ver,c=m.c,blocks=len(m.conv)),a.name+'.pt')
        if ver%60==0: torch.save(dict(net=ema.state_dict(),c=m.c,blocks=len(m.conv)),'%s_%d.pt'%(a.name,ver))
if __name__=='__main__':
    if a.role=='act': actor()
    else: learner()
