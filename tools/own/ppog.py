"""Самоигра под Хога поверх GolemSmash (MIT): глаза модели заморожены, доучиваются решающие слои.
Два процесса: act играет, learn учит. Своя сторона видит поле с помехами телефона, соперники — точное."""
import sys,os; AR=sys.argv
sys.argv=['ppo.py',AR[1] if len(AR)>1 else 'act','--name',(AR[AR.index('--name')+1] if '--name' in AR else 'tst'),'--init','x','--heat','.5']
from ppo import *
import gsnet,gc
sys.argv=AR; p_=argparse.ArgumentParser(); A=p_.add_argument; A('role'); A('--name'); A('--par',type=int,default=64); A('--chunk',type=int,default=6144); A('--lr',type=float,default=2e-5); A('--bs',type=int,default=512); A('--mb',type=int,default=2); A('--epochs',type=int,default=2); A('--golem',type=float,default=.45); A('--human',type=float,default=.4); A('--klb',type=float,default=.1); A('--klmin',type=float,default=.03); A('--gam',type=float,default=.998); A('--lam',type=float,default=.95); A('--hours',type=float,default=6); A('--tower',type=float,default=.5); A('--trade',type=float,default=.025); A('--warm',type=int,default=8); A('--every',type=int,default=15); A('--tr',default=''); a=p_.parse_args() if __name__=='__main__' else p_.parse_args(['act','--name','tst'])
import ppo; ppo.a=a; HG=.25; W='/dev/shm/%s/'%a.name; os.makedirs(W,exist_ok=True)
CV=Golem.__new__(Golem); CV.up=False
def _init():
    f=gsnet.M; b=open(f,'rb').read(); k=b'crforge.metadata'; at=b.index(k)+len(k)+1; n=0;sh=0
    while True:
        x=b[at]; at+=1; n|=(x&127)<<sh; sh+=7
        if x<128: break
    v=json.loads(b[at:at+n])['vocabulary']; old={x:i for i,x in enumerate(v['names'])}; CV.ob={x:i for i,x in enumerate(v['buff_names'])}; CV.to=np.array([old.get(x,-1) for x in VN]+[-1],np.int32); CV.bt=None
_init()
class CritG(torch.nn.Module):
    """Кому сейчас лучше: последний слой модели, башни, эликсир, войска и рука соперника (её видно только на обучении)."""
    def __init__(s): super().__init__(); s.name=torch.nn.Embedding(V,24); s.f=torch.nn.Sequential(torch.nn.Linear(576+24+13,256),torch.nn.ReLU(),torch.nn.Linear(256,1)); s.pub=torch.nn.Sequential(torch.nn.Linear(576+13-3,256),torch.nn.ReLU(),torch.nn.Linear(256,1))
    def forward(s,h,pc,pf):
        z=torch.cat([h.mean(1),h[:,0]],1)/4; e=(s.name(pc)*(pc!=NO).float()[...,None]).sum(1); return s.f(torch.cat([z,e,pf],1))[:,0],s.pub(torch.cat([z,pf[:,3:]],1))[:,0]
def policy(f,can): # f — первый выход: ждать, четыре карты
    lw=f[:,0].clamp(max=-1e-6); go=torch.log1p(-torch.exp(lw)+1e-9); lc=F.log_softmax((f[:,1:5]/HG).masked_fill(~can,-1e9),1); return lw,go,lc
def tiles_(t,sl,tm): j=torch.arange(len(sl)); return F.log_softmax((t[j,sl]/HG).masked_fill(~tm[j,sl],-1e9),1)
def cans(m): tm=torch.from_numpy(m[:,1:2305].reshape(len(m),4,576).astype(bool)); return tm,tm.any(2)
class GP:
    """Игрок на GolemSmash; w — доученные слои или None."""
    def __init__(s,g,w=None): s.g=g; s.w=w
    @torch.no_grad()
    def step(s,o,m):
        g=s.g; old=None
        if s.w is not None: old={k:g.w[k] for k in s.w}; g.w.update(s.w)
        f,_,h=g.head(g.eyes(o,m,False),False); tm,can=cans(m); lw,lg,lc=policy(f,can); go=torch.rand(len(o))<lg.exp(); sl=torch.multinomial(lc.exp(),1)[:,0]; tt=torch.zeros(len(o),dtype=torch.int64); lt=torch.zeros(len(o)); J=torch.nonzero(go)[:,0]
        if len(J):
            q=J.numpy(); _,t,_=g.head(g.eyes(o[q],m[q])); l=tiles_(t,sl[J],tm[J]); x=torch.multinomial(l.exp(),1)[:,0]; tt[J]=x; lt[J]=l[torch.arange(len(J)),x]
        if old is not None: g.w.update(old)
        r=torch.arange(len(o)); return go.numpy(),sl.numpy(),tt.numpy(),torch.where(go,lg+lc[r,sl]+lt,lw).numpy(),h
    def act(s,o,m,rng=None): go,sl,tt,_,_=s.step(o,m); return np.where(go,1+sl*576+tt,0)
def actor():
    torch.manual_seed(int(time.time())); rng=np.random.default_rng(int(time.time())); MD,MW=meta(); P=a.par; print('колод',len(MD),flush=True); g=gsnet.GS()
    E=[VectorBattle(1,1,tables=TAB,config=LadderConfig()) for _ in range(P)]; [e._env.set_autoreset(False) for e in E]; buffs=E[0].buff_names; cv=lambda o: CV.conv(o,buffs)
    me=GP(g); base=GP(g); cr=CritG(); ver=-1; hum=Player(load('h1.pt')[0],1.); pool=[]; ph=Phone(P,1,.8); side=np.zeros(P,int); kind=np.zeros(P,int); T=[[] for _ in range(P)]; last=np.zeros(P); acc=np.zeros(P); el=np.zeros(P,int); out=[]; nout=0; stat=[]; k=0; t0=time.time(); clean=np.zeros(P,bool); cnt=np.zeros(P,int); mat=np.zeros((P,4),np.float32); pot=np.zeros(P)
    def diff(i): o=E[i].observations[0,side[i]]; f=lambda q:sum(max(0,o[q+2*z])/max(1,o[q+2*z+1]) for z in range(3)); return f(36)-f(42)
    def poten(i): o=E[i].observations[0,side[i]]; q=E[i].observations[0,1-side[i]]; mat[i]=phi(o); return a.trade*(o[2]/1e4-q[2]/1e4+mat[i,0]+mat[i,1]-mat[i,2]-mat[i,3])
    def begin(i):
        side[i]=rng.integers(2); u=rng.random(); kind[i]=1 if u<a.golem else 2 if u<a.golem+a.human else 3; D=[None,None]; D[side[i]]=HOGK if rng.random()<.6 else HOG
        D[1-side[i]]=MD[rng.choice(len(MD),p=MW)] if kind[i]!=3 else (HOGK if rng.random()<.5 else HOG); clean[i]=rng.random()<.2; E[i].reset([int(rng.integers(1<<30))],[D[0]],[D[1]]); ph.reset(i); T[i]=[]; cnt[i]=0; last[i]=diff(i); pot[i]=poten(i); acc[i]=0; el[i]=0
    def close(i,boot):
        nonlocal nout
        S=T[i]
        if not S: return
        adv=0.; nv=boot
        for x in reversed(S): q=a.gam**x['k']; d=x['r']+q*nv-x['v']; adv=d+q*a.lam*adv; x['adv']=adv; x['ret']=adv+x['v']; nv=x['v']
        out.extend(S); nout+=len(S); T[i]=[]
    for i in range(P): begin(i)
    while time.time()-t0<a.hours*3600:
        w=sorted(glob.glob(W+'w_*.pt'))
        if w and w[-1]!=ver:
            try: d=torch.load(w[-1],weights_only=False)
            except Exception as e: print('жду веса',e)
            else:
                me=GP(g,{q:x for q,x in d['net'].items()}); cr.load_state_dict(d['crit']); ver=w[-1]
                if d['ver']%a.every==0 or not pool: pool=(pool+[me])[-12:]
        if len(glob.glob(W+'c_*.pkl'))>1: time.sleep(.5); continue
        O=np.stack([e.observations[0] for e in E]); M=np.stack([e.masks[0] for e in E]); acts=np.zeros((P,2),np.int32); I=np.arange(P); o=O[I,side]; mk=M[I,side]; fo=O[I,1-side]; fm=M[I,1-side]
        noisy=ph.see(I,o); noisy[clean]=o[clean]; J=np.nonzero(mk[:,1:2305].any(1))[0]
        if len(J):
            go,sl,tt,lp,h=me.step(cv(noisy[J]),mk[J]); pc,pf=priv(fo[J],mat[J],o[J,2])
            with torch.no_grad(): v=cr(h,pc,pf)[0].numpy()
            for z,i in enumerate(J):
                if T[i]: x=T[i][-1]; x['r']=acc[i]; x['k']=el[i]
                acc[i]=0; el[i]=0; nn=noisy[i,48]; T[i].append(dict(o=noisy[i,:224+34*nn].copy(),m=np.packbits(mk[i].astype(bool)),a=(int(go[z]),int(sl[z]),int(tt[z])),lp=float(lp[z]),v=float(v[z]),pc=pc[z].numpy().astype(np.int16),pf=pf[z].numpy(),r=0.,k=1))
                if go[z]: acts[i,side[i]]=1+sl[z]*576+tt[z]; cnt[i]+=1
            if nout+sum(map(len,T))>=a.chunk+P:
                for z,i in enumerate(J):
                    if len(T[i])>1: keep=T[i].pop(); close(i,float(v[z])); T[i]=[keep]
                X=out; out=[]; nout=0; k+=1; pickle.dump(X,open(W+'t.tmp','wb')); os.rename(W+'t.tmp',W+'c_%06d.pkl'%k); S=stat[-500:]; f1=lambda kd:[x for x in S if x[0]==kd]; print(time.strftime('%H:%M'),'кусок %d (%.0f реш/с) веса %s'%(k,k*a.chunk/(time.time()-t0),os.path.basename(str(ver))[2:-3]),' | '.join('%s %d: %.0f%% %+.2f'%(nm,len(f1(kd)),100*np.mean([x[1] for x in f1(kd)] or [0]),np.mean([x[2] for x in f1(kd)] or [0])) for kd,nm in((1,'GolemSmash'),(2,'люди'),(3,'себя'))),'| карт за бой %.0f'%np.mean([x[3] for x in S] or [0]),'боёв',len(stat),flush=True)
        for kd in (1,2,3):
            Q=np.nonzero((kind==kd)&fm[:,1:2305].any(1))[0]
            if len(Q)==0: continue
            if kd==1: z=base.act(cv(fo[Q]),fm[Q])
            elif kd==2: z=hum.act(fo[Q],fm[Q],rng)
            else: pp=pool[(k//4)%len(pool)] if pool else base; z=pp.act(cv(fo[Q]),fm[Q])
            acts[Q,1-side[Q]]=z
        for i in range(P):
            E[i].step(acts[i:i+1]); el[i]+=1; d=diff(i); fin=bool(E[i].dones[0]); np_=0. if fin else poten(i); acc[i]+=a.gam**(el[i]-1)*(a.tower*(d-last[i])+a.gam*np_-pot[i]); last[i]=d; pot[i]=np_
            if fin:
                r=float(E[i].rewards[0,side[i]]); acc[i]+=a.gam**(el[i]-1)*r
                if T[i]: T[i][-1]['r']=acc[i]; T[i][-1]['k']=el[i]
                close(i,0.); stat.append((int(kind[i]),(r+1)/2,d,int(cnt[i]))); begin(i)
def learner():
    g=gsnet.GS(); P0={k:g.w[k].clone() for k in g.TR}; Pm={k:g.w[k].clone().requires_grad_(True) for k in g.TR}; cr=CritG(); opt=torch.optim.AdamW([dict(params=list(Pm.values()),lr=a.lr,weight_decay=0),dict(params=list(cr.parameters()),lr=7e-4,weight_decay=1e-3)],betas=(.9,.99),eps=1e-6); ema={k:v.detach().clone() for k,v in Pm.items()}; ver=0; t0=time.time(); seen=0
    ev=VectorBattle(1,1,tables=TAB,config=LadderConfig()); buffs=ev.buff_names
    if os.environ.get('RESUME'): z=torch.load(a.name+'.pt',weights_only=False); [Pm[k].data.copy_(v) for k,v in z['m'].items()]; ema=z['net']; cr.load_state_dict(z['crit']); opt.load_state_dict(z['opt']); ver=z['ver']
    def save():
        torch.save(dict(net={k:v.detach().clone() for k,v in Pm.items()},crit=cr.state_dict(),ver=ver),W+'x.tmp'); os.rename(W+'x.tmp',W+'w_%06d.pt'%ver)
        for q in sorted(glob.glob(W+'w_*.pt'))[:-2]: os.remove(q)
    save()
    def unpack(Y):
        o=np.zeros((len(Y),7024),np.int32)
        for i,x in enumerate(Y): o[i,:len(x['o'])]=x['o']
        return CV.conv(o,buffs),np.unpackbits(np.stack([x['m'] for x in Y]),axis=1)[:,:2307]
    def run(o,m,sl,tile,w): g.w.update(w); f,t,h=g.head(g.eyes(o,m,tile),tile); tm,can=cans(m); return policy(f,can)+((tiles_(t,sl,tm) if tile else None),h)
    while time.time()-t0<a.hours*3600+600:
        C=sorted(glob.glob(W+'c_*.pkl'))
        if not C: time.sleep(.3); continue
        X=pickle.load(open(C[0],'rb')); os.remove(C[0]); gc.collect(); adv=np.array([x['adv'] for x in X],np.float32); ret=np.array([x['ret'] for x in X],np.float32); val=np.array([x['v'] for x in X],np.float32); exv=1-np.var(ret-val)/max(1e-6,np.var(ret)); ad=np.clip((adv-adv.mean())/(adv.std()+1e-6),-5,5); ver+=1; warm=ver<=a.warm; seen+=len(X); S=[]; prog=(time.time()-t0)/3600/a.hours; beta=max(a.klmin,a.klb*(1-prog)); lr=a.lr*min(1,ver/20)*max(.1,1-prog); GO=np.array([x['a'][0] for x in X])
        # Порядок: в каждой части вместе ждущие и ходящие, но считаются раздельно.
        B0={}
        def part(ix,tile,scale):
            Y=[X[i] for i in ix]; o,m=unpack(Y); act=np.array([x['a'] for x in Y]); sl=torch.from_numpy(act[:,1]); tt=torch.from_numpy(act[:,2]); r=torch.arange(len(Y))
            with torch.no_grad(): w0,g0,c0,t0_,_=run(o,m,sl,tile,P0)
            lw,lg,lc,lt,h=run(o,m,sl,tile,Pm); lp=lg+lc[r,sl]+lt[r,tt] if tile else lw; old=torch.tensor([x['lp'] for x in Y]); A_=torch.from_numpy(ad[ix]); R_=torch.from_numpy(ret[ix]); pc=torch.from_numpy(np.stack([x['pc'] for x in Y]).astype(np.int64)); pf=torch.from_numpy(np.stack([x['pf'] for x in Y])); v,vp=cr(h.detach(),pc,pf)
            p0=g0.exp(); kg=p0*(g0-lg)+(1-p0)*(w0-lw); kc=(c0.exp()*(c0-lc).clamp(-30,30)).sum(1); wt=torch.maximum(p0,lg.exp()).detach().clamp(min=.02); kl=kg+wt*kc
            if tile: kl=kl+(t0_.exp()*(t0_-lt).clamp(-30,30)).sum(1)
            ra=(lp-old).clamp(-10,10).exp(); pg=-torch.minimum(ra*A_,ra.clamp(.8,1.2)*A_); vl=F.smooth_l1_loss(v,R_,reduction='sum'); vq=F.smooth_l1_loss(vp,R_,reduction='sum'); l=((0. if warm else 1.)*(pg+beta*kl).sum()+.5*vl+.5*vq)/scale; l.backward(); S.append(np.array([pg.sum().item(),vl.item(),kl.sum().item(),(old-lp).sum().item(),((ra-1).abs()>.2).float().sum().item(),vq.item(),(lg.exp()-p0).sum().item(),len(Y)]))
        stop=False; gn=0.
        for e_ in range(1 if warm else a.epochs):
            pm=np.random.permutation(len(X)); n=a.bs*a.mb
            for s in range(0,len(X)-n//2,n):
                ix=pm[s:s+n]; w_=ix[GO[ix]==0]; g_=ix[GO[ix]>0]; k0=len(S)
                for q in range(0,len(w_),a.bs): part(w_[q:q+a.bs],False,len(ix))
                for q in range(0,len(g_),128): part(g_[q:q+128],True,len(ix))
                if warm:
                    for x in Pm.values(): x.grad=None
                else: gn=float(torch.nn.utils.clip_grad_norm_(list(Pm.values()),.5))
                torch.nn.utils.clip_grad_norm_(cr.parameters(),1.); opt.param_groups[0]['lr']=lr; opt.step(); opt.zero_grad(set_to_none=True)
                with torch.no_grad(): [ema[k].lerp_(x,.02) for k,x in Pm.items()]
                z=np.sum(S[k0:],0)
                if z[3]/z[7]>.02 and not warm: stop=True; break
            if stop: break
        save(); z=np.sum(S,0); q=z[:7]/z[7]
        if ver%4==0 or ver<4: print(time.strftime('%H:%M'),'обучено %dk, вес %d: pg %+.4f оценка %.4f (объяснено %.2f) до учителя %.4f сдвиг %.4f обрезано %.3f оценка без подсказки %.4f чаще учителя %+.4f град %.2f частей %d ход %.3f'%(seen/1000,ver,q[0],q[1],exv,*q[2:],gn,len(S),GO.mean()),flush=True)
        if ver%5==0: torch.save(dict(net=ema,m={k:v.detach().clone() for k,v in Pm.items()},crit=cr.state_dict(),opt=opt.state_dict(),ver=ver),a.name+'.pt')
        if ver%50==0: torch.save(dict(net=ema,crit=cr.state_dict(),ver=ver),'%s_%d.pt'%(a.name,ver))
if __name__=='__main__':
    if a.role=='act': actor()
    else: learner()
