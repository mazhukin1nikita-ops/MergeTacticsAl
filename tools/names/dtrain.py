import sys,time,torch,torch.nn.functional as F,numpy as np; from det import *; from dgen import Views; from torch.utils.data import DataLoader
torch.set_num_threads(2); N=int(sys.argv[1]); out=sys.argv[2]; init=sys.argv[3] if len(sys.argv)>3 else None; lr=float(sys.argv[4]) if len(sys.argv)>4 else 2.5e-3; B=24
def loss(z,t):
    p=torch.sigmoid(z).clamp(1e-5,1-1e-5); pos=(t>=.999).float(); n=pos.sum().clamp(min=8); return -(pos*(1-p)**2*torch.log(p)+(1-pos)*(1-t)**4*p**2*torch.log(1-p)).sum()/n
if __name__=='__main__':
    m=Det().to(memory_format=torch.channels_last); torch.nn.init.constant_(m.p.bias,-4.)
    if init: m.load_state_dict(torch.load(init))
    dl=iter(DataLoader(Views(int(time.time())),batch_size=B,num_workers=2,prefetch_factor=4)); st=N//B; dec=[p for p in m.parameters() if p.ndim>1]; nod=[p for p in m.parameters() if p.ndim<=1]
    opt=torch.optim.AdamW([{'params':dec,'weight_decay':.02},{'params':nod,'weight_decay':0}],lr=lr); sch=torch.optim.lr_scheduler.OneCycleLR(opt,lr,total_steps=st,pct_start=.08); ema={k:v.clone() for k,v in m.state_dict().items()}; t0=time.time(); tot=0; m.train()
    from deval import score
    for k in range(st):
        x,t=next(dl); x=(x.permute(0,3,1,2).float()/255).to(memory_format=torch.channels_last)
        with torch.autocast('cpu',torch.bfloat16): z=m(x)
        l=loss(z.float(),t); opt.zero_grad(set_to_none=True); l.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),5.); opt.step(); sch.step(); tot+=l.item()
        if k%4==0:
            d=min(.99,k/(k+200)); 
            for q,v in m.state_dict().items(): ema[q]=ema[q]*d+v*(1-d) if v.is_floating_point() else v.clone()
        if (k+1)%400==0 or k==st-1:
            e=Det(); e.load_state_dict(ema); e.eval(); torch.save(ema,out); print('шаг %d из %d ошибка %.3f %s %.0f с'%(k+1,st,tot/(400 if (k+1)%400==0 else max(1,(k+1)%400)),score(e,240),time.time()-t0),flush=True); tot=0
