# train.py выход шагов [all] — сеть летящей бочки. Без all бой rec4 только для проверки.
import sys; sys.path.insert(0,'/home/claude/w/fly'); from data import *
import torch,torch.nn as nn,torch.nn.functional as F,time,os
out,steps,ALL=(sys.argv[1],int(sys.argv[2]),len(sys.argv)>3) if __name__=="__main__" else (None,0,False); r=np.random.default_rng(1); torch.manual_seed(1); torch.set_num_threads(2)
class Net(nn.Module):
    def __init__(s):
        super().__init__(); c=lambda a,b,st=1,d=1: nn.Sequential(nn.Conv2d(a,b,3,st,d,dilation=d,bias=False),nn.BatchNorm2d(b),nn.ReLU(inplace=True))
        s.f=nn.Sequential(c(3,12,2),c(12,24,2),c(24,32,2),c(32,32),c(32,40,1,2),c(40,40)); s.o=nn.Conv2d(40,1,1); nn.init.constant_(s.o.bias,-4.)
    def forward(s,x): return s.o(s.f(x))
if __name__=='__main__':
    cache='/home/claude/w/fly/views.npz'
    if not os.path.exists(cache):
        V=[];K=[]
        for d in sorted(glob.glob(W+'b?')+glob.glob(W+'b??')+glob.glob(W+'rec?')):
            rec=d.split('/')[-1]
            if rec=='b19': continue
            for f in sorted(glob.glob(d+'/f_*.jpg')): V.append(view(cv2.imread(f))[:, :, ::-1]); K.append((rec,int(f[-8:-4])))
        np.savez(cache,V=np.array(V),R=np.array([k[0] for k in K]),F=np.array([k[1] for k in K]))
    z=np.load(cache); V=z['V']; R=z['R']; Fr=z['F']; print(V.shape,flush=True)
    pos={}
    for rec,D in (('b21',B21),('rec4',R4)):
        for f,l in D.items(): pos[int(np.nonzero((R==rec)&(Fr==f))[0][0])]=[v(p) for p in l]
    cuts=[]
    for rec,f,c,a in np.load('/home/claude/w/fly/cut.npy',allow_pickle=True):
        if rec=='rec4' and not ALL: continue
        if (rec,f) in (('rec4',63),('rec4',61),('b21',66)): continue
        h=cv2.convexHull(cv2.findNonZero(a)); m=np.zeros_like(a); cv2.fillConvexPoly(m,h,255); cuts.append((c[:,:,::-1].copy(),cv2.GaussianBlur(m,(3,3),0)))
    print('вырезок',len(cuts)); neg=np.array([i for i in range(len(V)) if i not in pos and (ALL or R[i]!='rec4')]); tp=[i for i in pos if ALL or R[i]!='rec4']
    P=160; HARD=np.load('/home/claude/w/fly/hard.npy') if ALL else []
    def sprite():
        c,a=cuts[r.integers(len(cuts))]; c=c.astype(np.float32); n=c.shape[0]; g=r.uniform(0,360); s=S*r.uniform(.8,1.2); k=int(72); M=cv2.getRotationMatrix2D((n/2,n/2),g,s); M[:,2]+=k/2-n/2
        if r.random()<.5: c=c[:,::-1].copy(); a=a[:,::-1].copy()
        if r.random()<.5: # полосы серебро <-> золото и другие облики
            gray=(np.abs(c[...,0]-c[...,2])<40)&(c.mean(2)>90); t=np.float32([1.15,.95,.45]) if r.random()<.6 else r.uniform(.6,1.2,3).astype(np.float32); c=np.where(gray[...,None],c*t,c)
        c=c*r.uniform(.75,1.2)*r.uniform(.9,1.1,3)
        if r.random()<.12: c=c*.6+np.float32([190,90,230])*.4
        return cv2.warpAffine(c.astype(np.float32),M,(k,k),flags=cv2.INTER_AREA),cv2.warpAffine(a.astype(np.float32)/255,M,(k,k))[...,None]
    def item():
        q=r.random(); real_=q<.18 and tp
        if real_: i=tp[r.integers(len(tp))]; im=V[i]; ps=list(pos[i]); x0=int(np.clip(ps[0][0]-r.uniform(20,140),0,368-P)); y0=int(np.clip(ps[0][1]-r.uniform(20,140),0,489-P))
        elif len(HARD) and r.random()<.35: i,hx,hy=HARD[r.integers(len(HARD))]; im=V[i]; ps=[]; x0=int(np.clip(hx-r.uniform(20,140),0,368-P)); y0=int(np.clip(hy-r.uniform(20,140),0,489-P))
        else: i=neg[r.integers(len(neg))]; im=V[i]; ps=[]; x0=int(r.integers(0,368-P+1)); y0=int(r.integers(0,489-P+1))
        x=im[y0:y0+P,x0:x0+P].astype(np.float32).copy(); ps=[(a-x0,b-y0) for a,b in ps if 0<=a-x0<P and 0<=b-y0<P]
        if not real_ and r.random()<.6:
            for _ in range(1 if r.random()<.85 else 2):
                c,a=sprite(); k=c.shape[0]; cx,cy=r.uniform(6,P-6,2); X=int(cx-k/2); Y=int(cy-k/2); X1,Y1=max(0,X),max(0,Y); X2,Y2=min(P,X+k),min(P,Y+k)
                x[Y1:Y2,X1:X2]=x[Y1:Y2,X1:X2]*(1-a[Y1-Y:Y2-Y,X1-X:X2-X])+c[Y1-Y:Y2-Y,X1-X:X2-X]*a[Y1-Y:Y2-Y,X1-X:X2-X]; ps.append((X+k/2,Y+k/2))
        if r.random()<.5: x=x[:,::-1].copy(); ps=[(P-1-a,b) for a,b in ps]
        x=x*r.uniform(.8,1.2)*r.uniform(.92,1.08,3); x=x+r.normal(0,r.uniform(0,5),x.shape)
        t=np.zeros((P//8,P//8),np.float32); w=np.ones_like(t); yy,xx=np.mgrid[0:P//8,0:P//8]*8+4.
        for a,b in ps: d=np.hypot(xx-a,yy-b); w[(d<16)&(t<1)]=0; t[d<7.5]=1; w[d<7.5]=1
        return np.clip(x,0,255).astype(np.float32)/255,t,w
    m=Net(); (m.load_state_dict(torch.load('/home/claude/w/fly/f1a.pt')) if ALL else None); m=m.to(memory_format=torch.channels_last); opt=torch.optim.AdamW(m.parameters(),lr=3e-3,weight_decay=.01)
    def test(te):
        m.eval(); o=[]
        with torch.no_grad():
            for i in range(0,len(te),32): o.append(m(torch.from_numpy(V[te[i:i+32]].astype(np.float32)/255).permute(0,3,1,2)).sigmoid()[:,0])
        m.train(); return torch.cat(o).numpy()
    t0=time.time(); hard=[]
    for k in range(1,steps+1):
        for g in opt.param_groups: g['lr']=3e-3*min(1,k/50)*(.5*(1+np.cos(np.pi*k/steps))*.98+.02)
        B=[item() for _ in range(32)]; x=torch.from_numpy(np.stack([b[0] for b in B])).permute(0,3,1,2).to(memory_format=torch.channels_last); t=torch.from_numpy(np.stack([b[1] for b in B])); w=torch.from_numpy(np.stack([b[2] for b in B]))
        z=m(x)[:,0]; p=z.sigmoid(); l=(F.binary_cross_entropy_with_logits(z,t,reduction='none')*w*torch.where(t>0,3*(1-p)**1,p**2+.0*p)).sum()/t.sum().clamp(min=1); opt.zero_grad(); l.backward(); nn.utils.clip_grad_norm_(m.parameters(),3.); opt.step()
        if k%300==0 or k==steps:
            te=np.nonzero(R=='rec4')[0]; q=test(te); a=[]; b=[]
            for j,i in enumerate(te):
                if i in pos:
                    h=q[j].copy()
                    for X,Y in pos[i]: cy,cx=int(Y//8),int(X//8); a.append(h[max(0,cy-2):cy+3,max(0,cx-2):cx+3].max()); h[max(0,cy-4):cy+5,max(0,cx-4):cx+5]=0
                    b.append(h.max())
                else: b.append(q[j].max())
            b=np.array(b); print(k,'%.0f с потеря %.3f | rec4: бочки %s; ложные выше .5: %d из %d кадров, самая сильная %.2f'%(time.time()-t0,l.item(),np.round(sorted(a),2),(b>.5).sum(),len(b),b.max()),flush=True); torch.save(m.state_dict(),out)
