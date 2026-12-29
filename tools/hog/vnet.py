# Сеть оценки «Мастера» на настоящих боях. python3 vnet.py выход.txt [H=128,48] [EP=6] [HOG=4 — вес боёв Хога]
import sys,os,glob,time,numpy as np,torch,torch.nn as nn
sys.path.insert(0,'/home/claude/w/MergeTacticsAI/tools/lab')
torch.set_num_threads(int(os.environ.get('TH','2'))); out=sys.argv[1]; H=[int(x) for x in os.environ.get('H','64,32').split(',')]; EP=int(os.environ.get('EP','6')); HW=float(os.environ.get('HOG','4')); torch.manual_seed(1)
Z=[np.load(f) for f in sorted(glob.glob('f/*.npz'))]; X=np.concatenate([z['X'] for z in Z]); y=np.concatenate([z['y'] for z in Z]); g=np.concatenate([z['id'] for z in Z]); hog=np.concatenate([z['hog'] for z in Z]); del Z
if os.environ.get('MORE'):
    for f in os.environ['MORE'].split(','): a=np.fromfile(f,'<f4').reshape(-1,92); X=np.concatenate([X,a[:,:90].astype(np.float16)]); y=np.concatenate([y,a[:,90]]); g=np.concatenate([g,a[:,91].astype(g.dtype)+10**8]); hog=np.concatenate([hog,np.ones(len(a),bool)])
va=(g%16)==0; X=torch.from_numpy(X); y=torch.from_numpy(y); w=torch.from_numpy(np.where(hog,HW,1.).astype(np.float32)); tr=torch.from_numpy(np.nonzero(~va)[0]); te=np.nonzero(va)[0]; teh=torch.from_numpy(te[hog[te]]); te=torch.from_numpy(te)
s0=X[tr[::7]].float(); m=s0.mean(0); sd=1/(s0.std(0)+.05); m[17:]=0; m[82:84]=0; sd[82:84]=1; del s0
fl=list(range(90))
for k in (0,5): fl[k],fl[k+1],fl[k+2],fl[k+3]=k+1,k,k+3,k+2
for k in (0,1):
    b=17+k*24
    for j in range(12): fl[b+j]=b+12+j; fl[b+12+j]=b+j
    for b in (68,74,78): fl[b+k*2]=b+k*2+1; fl[b+k*2+1]=b+k*2
fl=torch.tensor(fl); z=[90]+H+[1]; net=nn.Sequential(*[l for i in range(len(z)-1) for l in ([nn.Linear(z[i],z[i+1])]+([nn.ReLU()] if i<len(z)-2 else []))]); L=[l for l in net if isinstance(l,nn.Linear)]
with torch.no_grad(): L[-1].weight.mul_(.1); L[0].weight[:,82:84]=0
opt=torch.optim.AdamW(net.parameters(),lr=2e-3,weight_decay=.01); N=len(tr); BS=4096; T=EP*(N//BS); t0=time.time(); c=0
def ev(ix):
    with torch.no_grad(): q=torch.cat([net((X[ix[i:i+65536]].float()-m)*sd)[:,0] for i in range(0,len(ix),65536)]); a=y[ix]; return nn.functional.binary_cross_entropy_with_logits(q,a).item(),((q>0).float()==a)[a!=.5].float().mean().item()
print('снимков',len(y),'на проверку',len(te),'Хог',len(teh))
for ep in range(EP):
    p=tr[torch.randperm(N)]
    for i in range(0,N-BS,BS):
        ix=p[i:i+BS]; x=X[ix].float(); f=torch.rand(BS)<.5; x[f]=x[f][:,fl]; q=net((x-m)*sd)[:,0]; l=(nn.functional.binary_cross_entropy_with_logits(q,y[ix],reduction='none')*w[ix]).sum()/w[ix].sum(); c+=1
        for gr in opt.param_groups: gr['lr']=2e-3*(.5*(1+np.cos(np.pi*c/T)))+2e-5
        opt.zero_grad(); l.backward(); opt.step()
        with torch.no_grad(): L[0].weight[:,82:84]=0
    print(ep,'%.0f с все %.4f %.3f | Хог %.4f %.3f'%(time.time()-t0,*ev(te),*ev(teh)),flush=True)
with torch.no_grad():
    a=X[te[::3]].float(); b=a.clone(); b[:,10]=(b[:,10]+.1).clamp(max=1); ok=a[:,10]<.85; d=(net((b-m)*sd)-net((a-m)*sd))[ok,0].mean().item(); print('логит за каплю %.4f'%d)
    e=a.clone(); e[:,0]=(e[:,0]-.2).clamp(min=0); print('логит за 20%% своей башни %.3f'%(net((a-m)*sd)-net((e-m)*sd))[a[:,0]>.3,0].mean().item())
v=[len(z)]+z; o=[' '.join(map(str,v)),'%.5f'%max(.03,d)]+[' '.join('%.4g'%q for q in m.tolist()),' '.join('%.4g'%q for q in sd.tolist())]
for l in L: o+=[' '.join('%.5g'%q for q in l.weight.detach().t().reshape(-1).tolist()),' '.join('%.5g'%q for q in l.bias.tolist())]
open(out,'w').write('\n'.join(o)+'\n')
