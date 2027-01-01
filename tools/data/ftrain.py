# доучивание сети «где войско» на настоящих кадрах роликов. ftrain.py кадров выход.pt исходная.pt [lr]
import sys,time,os,numpy as np,cv2,torch,torch.nn.functional as F; from det import *; from dgen import Views,target; from torch.utils.data import IterableDataset,DataLoader; from fdata import *; import onnxruntime as ort
torch.set_num_threads(int(os.environ.get('TH','2'))); N=int(sys.argv[1]); out=sys.argv[2]; init=sys.argv[3]; lr=float(sys.argv[4]) if len(sys.argv)>4 else 8e-4; B=24; PART='all' if os.environ.get('FULL')=='1' else 'train'
class Real(IterableDataset):
    """Сторону в разметке не пишут: её подсказывает прежняя сеть, а где она молчит — клетку не учим. Клетки, где прежняя сеть видит войско без рамки, тоже не учим: рамка могла потеряться."""
    def __init__(s,seed): s.seed=seed; s.A=frames(PART); s.T=None
    def __iter__(s):
        cv2.setNumThreads(1); w=torch.utils.data.get_worker_info(); r=np.random.default_rng(s.seed+(w.id if w else 0)*77); o=ort.SessionOptions(); o.intra_op_num_threads=1; o.add_session_config_entry('session.intra_op.allow_spinning','0'); T=ort.InferenceSession('find.onnx',o); A=s.A
        q=np.array([1+min(6,sum(UN[l[2]] and l[3] for l in L)) for _,L in A],float); q/=q.sum()
        while 1:
            z,L=A[r.choice(len(A),p=q)]; v=view(read(z)); P=T.run(None,{'images':v[None]})[0].reshape(2,32,18); Q=[];W=np.ones((2,32,18),np.float32); hid=(P>.2)
            for x,y,c,good in L:
                a,b=int(np.clip(np.floor(x),0,17)),int(np.clip(np.floor(y),0,31)); y0,y1,x0,x1=max(0,b-1),b+2,max(0,a-1),a+2; m=P[:,y0:y1,x0:x1].max((1,2)); bad=CL[c]['name']=='drop' or CL[c]['kind'] in('spell','ui','tower')
                if bad:
                    if good: hid[:,y0:y1,x0:x1]=False      # автор сказал «не войско»
                    continue
                if m.max()<.08 or abs(np.log(m[0]+1e-3)-np.log(m[1]+1e-3))<.7: W[:,y0:y1,x0:x1]=0; continue
                sd=int(m.argmax()); Q.append((sd,float(np.clip(x,0,17.99)),float(np.clip(y,0,31.99)))); hid[sd,max(0,b-2):b+3,max(0,a-2):a+3]=False; W[1-sd,y0:y1,x0:x1]*=1.
            W[hid]=0; t=target(Q); W=np.where(t>.5,1.,W); im=v.astype(np.float32)*r.uniform(.85,1.15,3)*r.uniform(.8,1.2)+r.uniform(-14,14)
            if r.random()<.5: # отражение вокруг середины поля
                A2=np.float32([[-1,0,2*(GX+9*GW)-1],[0,1,0]]); im=cv2.warpAffine(im,A2,(368,489),borderMode=cv2.BORDER_REPLICATE); t=t[:,:,::-1].copy(); W=W[:,:,::-1].copy()
            yield torch.from_numpy(np.clip(im,0,255).astype(np.uint8)),torch.from_numpy(t.astype(np.float32)),torch.from_numpy(W.astype(np.float32))
class Home(Views):
    """Свои сборки на фонах записей с телефона: украшенные башни — не войска."""
    def made(s,r,SD,names):
        import dgen,glob
        if not hasattr(s,'bg'): s.bg=[np.load(f)[:896,:568,:3] for f in sorted(glob.glob('/home/claude/w/tw/bg/*.npy'))]
        if r.random()<.6: dgen.MED=[s.bg[r.integers(len(s.bg))]]
        else: dgen.MED=gen_MED()
        return super().made(r,SD,names)
def gen_MED():
    import gen; return gen.MED
def loss(z,t,w):
    p=torch.sigmoid(z).clamp(1e-5,1-1e-5); pos=(t>=.999).float(); n=pos.sum().clamp(min=8); return -(w*(pos*(1-p)**2*torch.log(p)+(1-pos)*(1-t)**4*p**2*torch.log(1-p))).sum()/n
if __name__=='__main__':
    from fev import score as fs; from deval import score as ds
    m=Det().to(memory_format=torch.channels_last); m.load_state_dict(torch.load(init)); seed=int(time.time()); a=iter(DataLoader(Real(seed),batch_size=B//2,num_workers=1,prefetch_factor=4)); b=iter(DataLoader(Home(seed),batch_size=B//2,num_workers=1,prefetch_factor=4)); st=N//B
    V=frames('val'); rr=np.random.default_rng(2); V=[V[i] for i in rr.choice(len(V),500,False)]; V=[(view(read(z)),L) for z,L in V]
    def ev(e):
        def run(v):
            with torch.no_grad(): return torch.sigmoid(e(torch.from_numpy(v).permute(2,0,1)[None].float()/255))[0].numpy()
        return ' '.join('%.2f: %.3f/%.2f'%((t,)+fs(run,V,t)[:2]) for t in(.22,.3))+' | '+str(ds(e,240))
    m.eval(); print('до',ev(m),flush=True); m.train(); opt=torch.optim.AdamW([{'params':[p for p in m.parameters() if p.ndim>1],'weight_decay':.02},{'params':[p for p in m.parameters() if p.ndim<=1],'weight_decay':0}],lr=lr); sch=torch.optim.lr_scheduler.OneCycleLR(opt,lr,total_steps=st,pct_start=.1); ema={k:v.clone() for k,v in m.state_dict().items()}; t0=time.time(); tot=0
    for k in range(st):
        x,t,w=next(a); x2,t2=next(b); x=torch.cat([x,x2]); t=torch.cat([t,t2]); w=torch.cat([w,torch.ones_like(t2)]); x=(x.permute(0,3,1,2).float()/255).to(memory_format=torch.channels_last); z=m(x); l=loss(z.float(),t,w); opt.zero_grad(set_to_none=True); l.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),5.); opt.step(); sch.step(); tot+=l.item(); d=min(.99,k/(k+50))
        for q,v in m.state_dict().items(): ema[q]=ema[q]*d+v*(1-d) if v.is_floating_point() else v.clone()
        if (k+1)%100==0 or k==st-1: e=Det(); e.load_state_dict(ema); e.eval(); torch.save(ema,out); print('шаг %d из %d ошибка %.3f %s %.0f с'%(k+1,st,tot/100,ev(e),time.time()-t0),flush=True); tot=0
