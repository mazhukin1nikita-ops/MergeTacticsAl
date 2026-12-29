import torch,time,sys,os,numpy as np,torch.nn.functional as F,copy,argparse
from model import *; from data import *; from pick import only
a=argparse.ArgumentParser(); A=a.add_argument
A('--name'); A('--shards',default='0-31'); A('--init',default=''); A('--lr',type=float,default=1.5e-3); A('--bs',type=int,default=1024); A('--steps',type=int,default=6500); A('--rest',type=float,default=.35); A('--hog',type=float,default=1.); A('--h26',type=float,default=1.); A('--c',type=int,default=96); A('--blocks',type=int,default=8); A('--log',type=int,default=500); A('--compile',type=int,default=1); A('--warm',type=int,default=300); A('--resume',type=int,default=0); a=a.parse_args()
torch.set_num_threads(int(os.environ.get("TH","2"))); rng=np.random.default_rng(a.resume+1); torch.manual_seed(1)
m=Net(a.c,a.blocks); opt=None; step=0
if a.init: m.load_state_dict(torch.load(a.init,weights_only=False)['net'])
n=copy.deepcopy(m).to(memory_format=torch.channels_last).bfloat16(); mp=dict(m.named_parameters()); np_=dict(n.named_parameters()); ema=copy.deepcopy(m); ep=dict(ema.named_parameters())
flat=lambda k: 'name' in k or 'q0' in k or 'pos' in k or mp[k].ndim<2
opt=torch.optim.AdamW([dict(params=[p for k,p in mp.items() if not flat(k)],weight_decay=.03),dict(params=[p for k,p in mp.items() if flat(k)],weight_decay=0)],lr=a.lr,betas=(.9,.98))
if a.resume: z=torch.load('%s.pt'%a.name,weights_only=False); m.load_state_dict(z['m']); ema.load_state_dict(z['net']); opt.load_state_dict(z['opt']); step=z['step']; [np_[k].data.copy_(p) for k,p in mp.items()]
print('параметров %.2f млн'%(sum(p.numel() for p in m.parameters())/1e6),flush=True)
def fwd(n,b,board):
    for k in('f','G','hf','age'): b[k]=b[k].bfloat16()
    g,G=features(n,b); h,f=board(g.contiguous(memory_format=torch.channels_last),G.bfloat16()); cs,q=n.cards(h,b['hand'],b['hf']); j=torch.nonzero(b['act']>0)[:,0]; sl=b['slot'][j]; tl=n.tiles(f[j],q[j,sl],b['hand'][j,sl])
    return n.gate(h)[:,0].float(),cs.float().masked_fill(~b['can'],-1e9),tl.float(),n.value(h)[:,0].float(),j
def lossf(b,o):
    gate,cs,tl,val,j=o; ww=torch.where(b['q']>=1,1.,.4); wp=ww[j]*torch.where(b['res'][j]>0,1.,.6); sw=wp.sum(); dec=(b['res']!=0)
    lg=(F.binary_cross_entropy_with_logits(gate,b['act'],reduction='none')*ww).mean(); lc=(F.cross_entropy(cs[j],b['slot'][j],reduction='none')*wp).sum()/sw; lt=(F.cross_entropy(tl,b['tile'][j],reduction='none',label_smoothing=.03)*wp).sum()/sw; lv=(F.binary_cross_entropy_with_logits(val,(b['res']>0).float(),reduction='none')*dec).mean()
    return lg+.7*lc+.6*lt+.3*lv,(lg,lc,lt,lv)
def score(net,H,E_,noise):
    r=np.random.default_rng(5); S=np.zeros(8)
    with torch.no_grad():
        for i in range(0,len(H),1024):
            b=batch(H[i:i+1024],E_,r,noise=noise,flip=False); gt,cs,tl,v,j=fwd(net,b,net.board); s=b['slot'][j]; t=b['tile'][j]; mm=tl.argmax(1); d=torch.sqrt(((mm%18-t%18)**2+(mm//18-t//18)**2).float())
            S+=np.array([b['B'],F.binary_cross_entropy_with_logits(gt,b['act'],reduction='sum').item(),len(j),(cs[j].argmax(1)==s).sum().item(),(mm==t).sum().item(),(d<=2.1).sum().item(),F.cross_entropy(tl,t,reduction='sum').item(),((v>0)==(b['res']>0)).sum().item()])
    return 'ход/ждать %.3f карта %.1f%% клетка %.1f%% рядом %.1f%% (%.2f) исход %.1f%%'%(S[1]/S[0],100*S[3]/S[2],100*S[4]/S[2],100*S[5]/S[2],S[6]/S[2],100*S[7]/S[0])
lst=[int(x) for p in a.shards.split(',') for x in range(int(p.split('-')[0]),int(p.split('-')[-1])+1)]
def ready(i): return os.path.exists(R+'%d.done'%i)
def val(k,cnt):
    H=[];Es=[];o=0
    for i in range(0,32):
        if not ready(i): continue
        h,e=shard(i); h=h[(h['id']%50==7)&only(h,k)]
        if sum(map(len,H))>=cnt: break
        h=h[:cnt].copy(); nn_=h['n'].astype(np.int64); st=np.cumsum(nn_)-nn_; ix=np.arange(nn_.sum())-np.repeat(st,nn_)+np.repeat(h['off'].astype(np.int64),nn_); h['off']=st+o; o+=len(ix); H.append(h); Es.append(e[ix]); del e
    return np.concatenate(H)[:cnt],np.concatenate(Es)
V26=val('26',6000); VA=val('',6000); print('проверочных',len(V26[0]),len(VA[0]),flush=True)
board=torch.compile(n.board,dynamic=False) if a.compile else n.board
t0=time.time(); s0=step; run=None; sh=step//200; ids=np.array([],int)
while step<a.steps:
    i=lst[sh%len(lst)]; sh+=1; w=0
    while not ready(i):
        if w==0: print('жду кусок',i,flush=True)
        w=1; time.sleep(5)
    h,e=shard(i); o26=only(h,'26'); oh=only(h,'hog'); u=rng.random(len(h)); k=(h['id']%50!=7)&(u<np.where(o26,a.h26,np.where(oh,a.hog,a.rest))); ids=np.nonzero(k)[0]; rng.shuffle(ids)
    for q in range(0,len(ids)-a.bs+1,a.bs):
        if step>=a.steps: break
        lr=a.lr*min(1,(step+1)/a.warm)*(.5*(1+np.cos(np.pi*step/a.steps))*.97+.03)
        for z in opt.param_groups: z['lr']=lr
        b=batch(h[ids[q:q+a.bs]],e,rng); l,p=lossf(b,fwd(n,b,board)); l.backward()
        for kk,x in np_.items(): mp[kk].grad=None if x.grad is None else x.grad.float(); x.grad=None
        torch.nn.utils.clip_grad_norm_(m.parameters(),2.); opt.step(); step+=1; d=min(.998,(1+step)/(10+step))
        with torch.no_grad():
            for kk,x in mp.items(): np_[kk].copy_(x); ep[kk].lerp_(x,1-d)
        v=np.array([x.item() for x in p]); run=v if run is None else .98*run+.02*v
        if step%100==0: open('%s.prog'%a.name,'w').write('%d %.0f/с кусок %d %s'%(step,(step-s0)*a.bs/(time.time()-t0),i,np.round(run,3)))
        if step%a.log==0 or step==a.steps:
            en=copy.deepcopy(ema).to(memory_format=torch.channels_last).bfloat16(); print(time.strftime('%H:%M'),step,'%.0f/с'%((step-s0)*a.bs/(time.time()-t0)),np.round(run,3),'| Хог 2.6:',score(en,*V26,False),'| все:',score(en,*VA,False),flush=True); torch.save(dict(net=ema.state_dict(),m=m.state_dict(),opt=opt.state_dict(),step=int(step),c=a.c,blocks=a.blocks),'%s.pt'%a.name)
print('готово',flush=True)
