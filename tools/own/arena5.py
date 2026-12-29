import numpy as np,torch,sys,json,time,os
from crsim.vector import VectorBattle; from crsim.config import LadderConfig
from model import *; import data
TAB='/home/claude/w/ext/render/tables/17.456.261206'; VN=open('/home/claude/w/relog/vocab.txt').read().split('\n'); IX={n:i for i,n in enumerate(VN)}
CARD={l.split()[1]:VN[int(l.split()[2])] for l in open('/home/claude/w/own/names_own.txt') if l[0]=='C'}
KT=open('/home/claude/w/MergeTacticsAI/app/src/main/java/com/mergetacticsai/duel/Host.kt').read(); import re
DECKS={k:v.split() for k,v in re.findall(r'"([^"]+)" to "([a-z_0-9 ]+)"',KT)}; DECKS['Голем GolemSmash']='golem mini_pekka phoenix bomber fireball zap elite_barbarians night_witch'.split()
def deck(k): return [CARD[c] for c in (DECKS[k] if isinstance(k,str) else k)]
def obs2batch(o,m):
    """o N×7024 int32, m N×2307: тот же словарь, что data.batch."""
    N=len(o); f=o.astype(np.float32); n=o[:,48]; r=o[:,224:].reshape(N,200,34); top=max(1,int(n.max())); r=r[:,:top]; k=r[:,:,1]; keep=(np.arange(top)[None]<n[:,None])&((k==1)|(k==4)); bi,_=np.nonzero(keep); q=r[keep]
    x=np.clip(q[:,4]/1000.,0,17.99); y=np.clip(q[:,5]/1000.,0,31.99); cx=np.floor(x); cy=np.floor(y); own=q[:,2]==0; hp=np.where((q[:,6]<0)|(q[:,7]<=0),1.,np.clip(q[:,6]/np.maximum(q[:,7],1),.004,1)); c=np.where((q[:,3]<0)|(q[:,3]>=UNK),UNK,q[:,3])
    ft=np.stack([own,~own,q[:,1]==1,q[:,1]==4,q[:,8]!=0,q[:,17]>0,hp,x-cx-.5,y-cy-.5,np.zeros(len(q))],1); ce=[c];fe=[ft];ge=[bi*576+cy.astype(int)*18+cx.astype(int)]
    w=o[:,65:81].reshape(N,4,4)
    for j in range(3):
        p=np.nonzero(w[:,j,0]>=0)[0]
        if len(p)==0: continue
        px=np.clip(w[p,j,1]/1000.,0,17.99); py=np.clip(w[p,j,2]/1000.,0,31.99); z=np.zeros(len(p)); oo=np.ones(len(p)); ce.append(w[p,j,0]); fe.append(np.stack([oo,z,z,z,z,z,oo,px-np.floor(px)-.5,py-np.floor(py)-.5,oo],1)); ge.append(p*576+np.floor(py).astype(int)*18+np.floor(px).astype(int))
    t=o[:,0]/20.; free=(o[:,2]-o[:,3])/1e4; foe=o[:,115]/1e4; tw=np.floor(np.clip(o[:,36:48:2]*255./np.maximum(o[:,37:48:2],1),0,255))/255.
    G=np.concatenate([np.stack([t/300,t<120,(t>=120)&(t<240),t>=240,t>=180,free/10,foe/10,free>=9.8,foe>=9,o[:,4]/3,o[:,5]/3,np.minimum(t,20)/20],1),tw],1)
    cid=lambda a:np.where((a<0)|(a>=UNK),NO,a).astype(np.int64); hand=np.where(o[:,15:19]>0,NO,cid(o[:,7:11])); form=o[:,97:101]; tm=m[:,1:2305].reshape(N,4,576)
    T=data.T; pc=o[:,116:116+54].reshape(N,6,9)
    return dict(c=T(np.concatenate(ce),torch.int64),f=T(np.concatenate(fe)),g=T(np.concatenate(ge),torch.int64),G=T(G),hand=T(hand,torch.int64),hf=T(np.stack([o[:,11:15]/10.,form&1,form>>1&1],-1)),can=T(tm.any(2),torch.bool),next=T(cid(o[:,19]),torch.int64),queue=T(cid(o[:,189:192]),torch.int64),seen=T(cid(o[:,28:36]),torch.int64),pc=T(cid(pc[:,:,0]),torch.int64),age=T(pc[:,:,3]/20.),tm=T(tm,torch.bool),B=N)
class Own:
    def __init__(s,path,shift=25.,heat=.25,bias=0.,mir=0.):
        s.mir=mir>0;
        d=torch.load(path,weights_only=False) if isinstance(path,str) else path; s.n=Net(d.get('c',96),d.get('blocks',8)); s.n.load_state_dict(d['net']); s.n=s.n.to(memory_format=torch.channels_last).bfloat16().eval(); s.shift=np.log(shift)-bias; s.heat=heat; s.board=s.n.board
    @torch.no_grad()
    def logits(s,o,m):
        b=obs2batch(o,m); 
        for k in('f','G','hf','age'): b[k]=b[k].bfloat16()
        g,G=data.features(s.n,b); h,f=s.board(g.contiguous(memory_format=torch.channels_last),G.bfloat16()); cs,q=s.n.cards(h,b['hand'],b['hf']); N=b['B']
        ff=f.flatten(2); qq=s.n.q(q); tl=torch.bmm(qq,ff).float()+s.n.q0(b['hand']).float(); gate=s.n.gate(h)[:,0].float()-s.shift
        return gate,cs.float().masked_fill(~b['can'],-1e9),tl.masked_fill(~(b['tm'].reshape(N,4,32,18).flip(3).reshape(N,4,576) if s.mir else b['tm']),-1e9),torch.sigmoid(s.n.value(h)[:,0].float())
    def act(s,o,m,rng):
        gate,cs,tl,_=s.logits(o,m); p=torch.sigmoid(gate).numpy(); go=rng.random(len(p))<p; sl=torch.multinomial(torch.softmax(cs/s.heat,1),1)[:,0]; t=tl[torch.arange(len(p)),sl]; tt=torch.multinomial(torch.softmax(t/s.heat,1),1)[:,0]
        tt=tt.numpy(); tt=(tt//18)*18+17-tt%18 if s.mir else tt; return np.where(go,1+sl.numpy()*576+tt,0)
class Golem:
    def __init__(s,th=2,heat=.25,f='/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx',up=False):
        import onnxruntime as ort; s.up=up; O=ort.SessionOptions(); O.intra_op_num_threads=th; s.s=ort.InferenceSession(f,O,providers=['CPUExecutionProvider']); s.heat=heat
        b=open(f,'rb').read(); k=b'crforge.metadata'; at=b.index(k)+len(k)+1; n=0;sh=0
        while True:
            x=b[at]; at+=1; n|=(x&127)<<sh; sh+=7
            if x<128: break
        v=json.loads(b[at:at+n])['vocabulary']; old={x:i for i,x in enumerate(v['names'])}; ob={x:i for i,x in enumerate(v['buff_names'])}; s.to=np.array([old.get(x,-1) for x in VN]+[-1],np.int32); s.ob=ob; s.bt=None
    def conv(s,o,buffs):
        if s.bt is None: s.bt=np.array([s.ob.get(x,-1) for x in buffs]+[-1],np.int32)
        z=o.copy(); f=lambda a: np.where(a>=0,s.to[a],a); ix=[7,8,9,10,19]+list(range(20,36))+[65,69,73,77,101,107]+[116+9*k for k in range(8)]+[117+9*k for k in range(8)]+[188,189,190,191]; z[:,ix]=f(z[:,ix]); r=z[:,224:].reshape(len(z),200,34); r[:,:,3]=f(r[:,:,3])
        for b in (23,25,27): r[:,:,b]=np.where(r[:,:,b]>=0,s.bt[r[:,:,b]],r[:,:,b])
        n=o[:,48]; pad=np.arange(200)[None]>=n[:,None]; r[pad]=o[:,224:].reshape(len(z),200,34)[pad]; return z
    def lift(s,z):
        # Модель училась на 16-м уровне, а бой идёт на 11-м: здоровье пересчитываем, расстановка сил та же.
        if not s.up: return z
        z=z.copy(); K=16; q=1.1**(K-11)
        for a in list(range(36,48)): z[:,a]=np.where(z[:,a]>0,(z[:,a]*q).astype(np.int32),z[:,a])
        z[:,192:200]=np.where(z[:,192:200]==11,K,z[:,192:200]); r=z[:,224:].reshape(len(z),200,34)
        for a in (6,7,8): r[:,:,a]=np.where(r[:,:,a]>0,(r[:,:,a]*q).astype(np.int32),r[:,:,a])
        r[:,:,11]=np.where(r[:,:,11]==11,K,r[:,:,11]); return z
    def act(s,o,m,rng,buffs):
        a,t=s.s.run(['first_logp','tile_logp'],dict(observations=s.lift(s.conv(o,buffs)),masks=m.astype(bool))); N=len(o); go=rng.random(N)<1-np.exp(a[:,0]); tm=m[:,1:2305].reshape(N,4,576).astype(bool); can=tm.any(2)
        cs=torch.from_numpy(np.where(can,a[:,1:5],-1e9))/s.heat; sl=torch.multinomial(torch.softmax(cs.double(),1),1)[:,0].numpy(); tl=torch.from_numpy(np.where(tm,t.reshape(N,4,576),-1e9)[np.arange(N),sl])/s.heat; tt=torch.multinomial(torch.softmax(tl.double(),1),1)[:,0].numpy()
        return np.where(go,1+sl*576+tt,0)
class GolemT(Golem):
    def __init__(s,f='/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx',up=False):
        super().__init__(1,.25,f,up); s.s=None; from onx import Graph; s.g=Graph(f)
        class R:
            def run(q,names,fd): r=s.g.run({k:torch.from_numpy(np.ascontiguousarray(v)) for k,v in fd.items()}); return [r[0].float().numpy(),r[1].float().numpy()]
        s.s=R()
def play(me,foe,mine,foes,n=64,par=32,seed=1,log=False):
    """Наша сторона чередуется; расклад задаётся номером, поэтому разные модели играют одно и то же. Возвращает массив [победа, перевес, карт]."""
    rng=np.random.default_rng(seed); env=VectorBattle(par,2,tables=TAB,config=LadderConfig()); env.autoreset=False
    try: env._env.set_autoreset(False)
    except Exception: pass
    A=np.full((n,3),np.nan); job=[-1]*par; nxt=0; dn=deck(mine) if mine else None; names=sorted(DECKS)
    def start(i):
        nonlocal nxt
        if nxt>=n: job[i]=-1; return
        k=nxt; nxt+=1; job[i]=k; r=np.random.default_rng(seed*1000+k); fd=deck(foes[r.integers(len(foes))]) if foes else deck(names[r.integers(len(names))]); s=k%2; md=dn if dn else deck(names[r.integers(len(names))]); D=[None,None]; D[s]=md; D[1-s]=fd; pend.append((i,seed*1000+k,D)); A[k]=0
    def flush():
        # Новые бои начинаются разом: остальные продолжаются с того же места.
        for i,sd,D in pend: single[i]=VectorBattle(1,1,tables=TAB,config=LadderConfig()) if single[i] is None else single[i]; single[i]._env.set_autoreset(False); single[i].reset([sd],[D[0]],[D[1]])
        pend.clear()
    single=[None]*par; pend=[]
    for i in range(par): start(i)
    flush(); t0=time.time(); st=0
    while any(j>=0 for j in job):
        L=[i for i in range(par) if job[i]>=0]; act={}
        for who,ag in ((0,me),(1,foe)):
            I=[]; 
            for i in L:
                s=job[i]%2; s=s if who==0 else 1-s
                if single[i].masks[0,s,1:2305].any(): I.append((i,s))
            if I:
                o=np.stack([single[i].observations[0,s] for i,s in I]); m=np.stack([single[i].masks[0,s] for i,s in I]); a=ag.act(o,m,rng,env.buff_names) if isinstance(ag,Golem) else ag.act(o,m,rng)
                for (i,s),z in zip(I,a): act[i,s]=int(z)
                if who==0:
                    for (i,s),z in zip(I,a): A[job[i],2]+=z>0
        for i in L:
            single[i].step(np.array([[act.get((i,0),0),act.get((i,1),0)]],np.int32))
            if single[i].dones[0]:
                k=job[i]; s=k%2; o=single[i].observations[0,s]; hp=lambda a:sum(o[a+2*q]/max(1,o[a+2*q+1]) for q in range(3))/3; A[k,0]=(single[i].rewards[0,s]+1)/2; A[k,1]=o[4]-o[5]+hp(36)-hp(42); start(i)
        flush(); st+=1
        if log and st%100==0: d=~np.isnan(A[:,0])&~np.isin(np.arange(n),[j for j in job]); print(st,int(d.sum()),'%.0f с'%(time.time()-t0),A[d].mean(0),flush=True)
    return A
def ci(x): x=np.asarray(x,float); return x.mean(),1.96*x.std(ddof=1)/len(x)**.5
if __name__=='__main__':
    torch.set_num_threads(int(os.environ.get('TH','1'))); n=int(sys.argv[1]); mine=sys.argv[2]; R={}
    for w in sys.argv[3:]:
        t=time.time(); me=GolemT() if w=='golem' else GolemT('/home/claude/w/gs2/golemsmash_v2.onnx',w=='v2up') if w[:2]=='v2' else Own(*[x if i==0 else float(x) for i,x in enumerate(w.split(','))]); A=play(me,GolemT(),mine if mine!='-' else None,None,n,par=24,seed=1200,log=bool(os.environ.get("LOG"))); R[w]=A; a,b=ci(A[:,0]); c,d=ci(A[:,1]); print('%-24s побед %.1f%% ±%.1f башни %+.2f ±%.2f карт %.0f (%.0f с)'%(w,100*a,100*b,c,d,A[:,2].mean(),time.time()-t),flush=True); np.save('/tmp/ar_%s_%s.npy'%(w.replace('/','_').replace(',','_'),mine.replace(' ','')),A)
