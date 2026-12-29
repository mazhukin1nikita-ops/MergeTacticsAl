"""Доучивание GolemSmash (willyy5, MIT) под телефон. Сервер отвечает на вопросы боёв, копит подсказки учителя и между делом учит ученика."""
import socket,selectors,struct,numpy as np,torch,time,sys,os,argparse,collections,torch.nn.functional as F
from onx import Graph
a=argparse.ArgumentParser(); A=a.add_argument; A('--name'); A('--init',default=''); A('--lr',type=float,default=4e-5); A('--bs',type=int,default=128); A('--new',type=int,default=4096); A('--steps',type=int,default=40); A('--buf',type=int,default=120000); A('--hours',type=float,default=2); A('--port',type=int,default=9931); A('--eval',type=int,default=0); A('--warm',type=int,default=80); a=a.parse_args()
torch.set_num_threads(int(os.environ.get('TH','2'))); M='/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx'; rng=np.random.default_rng(int(time.time()))
T=Graph(M); S=Graph(M); FIX={'w1','w2'}
if a.init: d=torch.load(a.init); [S.w.__setitem__(k,v.float().clone()) for k,v in d.items()]
P={k:v for k,v in S.w.items() if k[0]=='w' and v.is_floating_point() and k not in FIX and v.numel()>1}; E={k:v.clone() for k,v in P.items()}; R=Graph(M); R.w=dict(R.w); R.w.update(E)
opt=torch.optim.AdamW([dict(params=[v for v in P.values() if v.ndim>1],weight_decay=.01),dict(params=[v for v in P.values() if v.ndim<=1],weight_decay=0)],lr=a.lr,betas=(.9,.98))
def run(g,X):
    n=len(X); o=np.zeros((n,7024),np.int32); m=np.zeros((n,2307),bool)
    for i,(h,k) in enumerate(X): o[i,:len(h)]=h; m[i]=k
    f=[];t=[]
    for i in range(0,n,64): x=g.run(dict(observations=torch.from_numpy(o[i:i+64]),masks=torch.from_numpy(m[i:i+64]))); f.append(x[0].float()); t.append(x[1].float())
    return torch.cat(f),torch.cat(t).reshape(n,4,576)
TK=40
class Buf:
    def __init__(s,c): s.c=c; s.k=0; s.n=0; s.o=[None]*c; s.f=np.zeros((c,7),np.float32); s.i=np.zeros((c,4,TK),np.int16); s.p=np.zeros((c,4,TK),np.float32); s.w=np.ones(c,np.float32)
    def add(s,o,f,i,p,w): k=s.k; s.w[k]=w; s.o[k]=o; s.f[k]=f; s.i[k]=i; s.p[k]=p; s.k=(k+1)%s.c; s.n=min(s.c,s.n+1)
B=Buf(a.buf); wait={}; new=0; tot=0; steps=0; games=collections.deque(maxlen=600); avg=None; kl0=collections.deque(maxlen=4000)
sel=selectors.DefaultSelector(); L=socket.socket(); L.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); L.bind(('127.0.0.1',a.port)); L.listen(64); L.setblocking(False); sel.register(L,1); C={}; Q=collections.defaultdict(list)
def parse(c):
    b=C[c]; k=0
    while len(b)-k>=12:
        kind,i,n=struct.unpack_from('<iii',b,k)
        if kind==3: games.append((i,n//100000/2,(n%100000-10000)/1000)); k+=12; continue
        z=12+(224+n*34)*4+2307
        if len(b)-k<z: break
        h=np.frombuffer(b,np.int32,224+n*34,k+12).copy(); m=np.frombuffer(b,np.uint8,2307,k+12+(224+n*34)*4)!=0; k+=z
        if kind==2: Q[2].append((i,h,m))
        else: Q[kind].append((c,i,h,m))
    del b[:k]
def send(c,x):
    b=memoryview(x.astype('<f4').tobytes())
    while len(b):
        try: b=b[c.send(b):]
        except BlockingIOError: time.sleep(.0002)
def serve():
    global new,tot
    for kind,g in ((0,R),(1,T)):
        X=Q[kind]
        if not X: continue
        Q[kind]=[]; f,t=run(g,[(h,m) for _,_,h,m in X]); y=torch.cat([f,t.reshape(len(X),-1)],1).numpy()
        for (c,i,h,m),v in zip(X,y):
            send(c,v)
            if kind==0 and not a.eval:
                q=1-np.exp(v[0])   # где ход почти невозможен, хватит каждого четвёртого кадра
                if q>.08 or rng.random()<.25: wait[i]=(h,m,v[:7].copy(),1. if q>.08 else 4.)
    if len(Q[2])>=48 or (Q[2] and not Q[0] and not Q[1]):
        X=[x for x in Q[2] if x[0] in wait]; Q[2]=[]
        if X:
            f,t=run(T,[(h,m) for _,h,m in X]); pr=torch.exp(t); v,ix=pr.topk(TK,2)
            for j,(i,_,_) in enumerate(X):
                h,m,y,ww=wait.pop(i); fj=f[j].numpy(); pt=np.exp(np.maximum(fj,-30)); kl0.append((float((pt*(np.maximum(fj,-30)-np.maximum(y,-30))).sum()),1-pt[0],1-np.exp(y[0]))); B.add((h,np.packbits(m)),fj,ix[j].numpy(),v[j].numpy(),ww); new+=1; tot+=1
        if len(wait)>20000: [wait.pop(k) for k in list(wait)[:10000]]
def learn(k):
    global steps,avg
    for v in P.values(): v.requires_grad_(True)
    for _ in range(k):
        ix=np.where(rng.random(a.bs)<.4,(B.k-1-rng.integers(0,min(B.n,a.new),a.bs))%B.c,rng.integers(0,B.n,a.bs)); o=np.zeros((a.bs,7024),np.int32); m=np.zeros((a.bs,2307),bool)
        for j,i in enumerate(ix): h,q=B.o[i]; o[j,:len(h)]=h; m[j]=np.unpackbits(q)[:2307]>0
        S.big={}; f,t=S.run.__wrapped__(S,dict(observations=torch.from_numpy(o),masks=torch.from_numpy(m)))[:2]; f=f.float(); t=t.float().reshape(a.bs,4,576)
        y=torch.from_numpy(B.f[ix]).clamp(min=-30); py=torch.exp(y); can=torch.from_numpy(m[:,1:2305].reshape(a.bs,4,576)).any(2); ok=torch.cat([torch.ones(a.bs,1,dtype=torch.bool),can,torch.zeros(a.bs,2,dtype=torch.bool)],1); py=py*ok; py=py/py.sum(1,keepdim=True); lf=(py*(torch.log(py+1e-9)-f.clamp(min=-30))).sum(1)
        cp=py[:,1:5]; ti=torch.from_numpy(B.i[ix].astype(np.int64)); tv=torch.from_numpy(B.p[ix]); g=t.gather(2,ti).clamp(min=-30); mk=torch.from_numpy(m[:,1:2305].reshape(a.bs,4,576)).gather(2,ti); tv=tv*mk; sm=tv.sum(2,keepdim=True); tv=tv/(sm+1e-6); lt=((tv*(torch.log(tv+1e-9)-g)).sum(2)*cp*(sm[:,:,0]>.3)).sum(1)
        ww=torch.from_numpy(B.w[ix]); l=((lf*3+lt)*ww).sum()/ww.sum(); l.backward()
        for z in opt.param_groups: z['lr']=a.lr*min(1,(steps+1)/a.warm)*max(.15,1-(time.time()-t0)/3600/a.hours)
        torch.nn.utils.clip_grad_norm_(list(P.values()),1.); opt.step(); opt.zero_grad(set_to_none=True); steps+=1; de=min(.99,(1+steps)/(10+steps))
        with torch.no_grad():
            for k_,v in P.items(): E[k_].lerp_(v,1-de)
        w=np.array([lf.mean().item(),lt.mean().item()]); avg=w if avg is None else .97*avg+.03*w
    for v in P.values(): v.requires_grad_(False)
    R.big={}
t0=time.time(); last=t0
def gs(k): z=[x for x in games if x[0]==k]; return '%d: %.0f%% %+.2f'%(len(z),100*np.mean([x[1] for x in z] or [0]),np.mean([x[2] for x in z] or [0]))
while time.time()-t0<a.hours*3600:
    ev=sel.select(.003)
    for k,_ in ev:
        if k.fileobj is L:
            c,_=L.accept(); c.setsockopt(socket.IPPROTO_TCP,socket.TCP_NODELAY,1); c.setblocking(False); C[c]=bytearray(); sel.register(c,1); continue
        c=k.fileobj
        try: d=c.recv(1<<18)
        except (ConnectionResetError,BlockingIOError): d=b''
        if not d: sel.unregister(c); C.pop(c,None); continue
        C[c]+=d; parse(c)
    # Ждём, пока спросит хотя бы треть боёв, но не дольше трёх миллисекунд.
    if Q[0] or Q[1] or Q[2]:
        if len(Q[0])+len(Q[1])>=max(1,len(C)//2) or not ev: serve()
    if not a.eval and new>=a.new and B.n>=a.new:
        tc=time.time(); learn(a.steps); new=0; k=np.array(kl0); print(time.strftime('%H:%M'),'подсказок %dk шагов %d (сбор %.0f с, учёба %.0f с)'%(tot/1000,steps,tc-last,time.time()-tc),'ошибка обучения',np.round(avg,3),'на новых %.3f, ходит учитель %.3f ученик %.3f'%tuple(k[-4000:].mean(0)),'| Хог против чистой',gs(3),'| Хог против копии',gs(1),'| прочие против чистой',gs(2),flush=True); last=time.time(); torch.save({k:v.half() for k,v in E.items()},a.name+'.pt')
    elif a.eval and time.time()-last>60: last=time.time(); print('Хог против чистой',gs(3),'| прочие против чистой',gs(2),flush=True)
print('готово',flush=True)
