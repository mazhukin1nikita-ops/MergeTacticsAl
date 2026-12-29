import torch,torch.nn as nn,torch.nn.functional as F,sys,numpy as np
from model import *
class Raw(nn.Module):
    """Обёртка для телефона: поле в том виде, в каком его описывает Smash.view, → логарифмы вероятностей (ждать, 4 карты, 2 способности, 4×576 клеток)."""
    def __init__(s,n,shift=25.): super().__init__(); s.n=n; s.shift=float(np.log(shift)); s.register_buffer('cells',torch.arange(576)[None,:,None])
    def forward(s,obs,mask):
        n=s.n; o=obs.float(); i=obs.long(); m=mask.view(-1,2307).float()
        r=o[0,224:].view(200,34); q=i[0,224:].view(200,34); idx=torch.arange(200); k=q[:,1]; keep=(idx<i[0,48])&((k==1)|(k==4)); own=(q[:,2]==0).float()
        hp=torch.where((q[:,6]<0)|(q[:,7]<=0),torch.ones(200),torch.clamp(r[:,6]/torch.clamp(r[:,7],min=1.),.004,1.))
        def cid(c): return torch.where((c<0)|(c>=UNK),torch.full_like(c,NO),c)
        z=torch.zeros(200); x=torch.clamp(r[:,4]/1000.,0.,17.99); y=torch.clamp(r[:,5]/1000.,0.,31.99); cx=torch.floor(x); cy=torch.floor(y)
        c=torch.where((q[:,3]<0)|(q[:,3]>=UNK),torch.full_like(q[:,3],UNK),q[:,3])
        f=torch.stack([own,1-own,(k==1).float(),(k==4).float(),(q[:,8]!=0).float(),(q[:,17]>0).float(),hp,x-cx-.5,y-cy-.5,z],1); g=(cy*18+cx).long()
        w=i[0,65:81].view(4,4)[:3]; wo=o[0,65:81].view(4,4)[:3]; px=torch.clamp(wo[:,1]/1000.,0.,17.99); py=torch.clamp(wo[:,2]/1000.,0.,31.99); o3=torch.ones(3); z3=torch.zeros(3)
        fw=torch.stack([o3,z3,z3,z3,z3,z3,o3,px-torch.floor(px)-.5,py-torch.floor(py)-.5,o3],1); c=torch.cat([c,cid(w[:,0])]); f=torch.cat([f,fw]); g=torch.cat([g,(torch.floor(py)*18+torch.floor(px)).long()]); keep=torch.cat([keep,w[:,0]>=0])
        e=n.ents(c,f)*keep.float()[:,None]; hot=(s.cells[0]==g[None,:]).float(); grid=(hot@e).view(1,32,18,48).permute(0,3,1,2)
        t=o[:,0]/20.; free=(o[:,2]-o[:,3])/1e4; foe=o[:,115]/1e4; tw=torch.clamp(torch.floor(o[:,36:48:2]*255/torch.clamp(o[:,37:48:2],min=1.)),0,255)/255.
        G=torch.cat([torch.stack([t/300,(t<120).float(),((t>=120)&(t<240)).float(),(t>=240).float(),(t>=180).float(),free/10,foe/10,(free>=9.8).float(),(foe>=9).float(),o[:,4]/3,o[:,5]/3,torch.clamp(t,max=20.)/20],1),tw],1)
        hand=torch.where(i[:,15:19]>0,torch.full((1,4),NO),cid(i[:,7:11])); form=i[:,97:101]; hf=torch.stack([o[:,11:15]/10.,torch.remainder(form,2).float(),torch.remainder(torch.floor(form.float()/2),2)],-1)
        pc=torch.stack([i[:,116+9*j] for j in range(6)],1); age=torch.stack([o[:,119+9*j] for j in range(6)],1)/20.
        nm=n.name; ok=lambda a:(a!=NO).float()[...,None]; nx=cid(i[:,19]); qu=cid(i[:,189:192]); se=cid(i[:,28:36]); pc=cid(pc)
        gv=torch.cat([G,(nm(hand)*ok(hand)).sum(1),nm(nx)*ok(nx),(nm(qu)*ok(qu)).sum(1),(nm(se)*ok(se)).sum(1)/2,(nm(pc[:,:4])*ok(pc[:,:4])).sum(1)/2,(nm(pc)*ok(pc)*torch.exp(-age/4)[...,None]).sum(1)],1)
        h,fm=n.board(grid,gv); cs,qq=n.cards(h,hand,hf); tm=m[:,1:2305].view(1,4,576); can=tm.amax(2)
        gate=n.gate(h)[:,0]-s.shift; wait=F.logsigmoid(-gate); cl=F.log_softmax(cs+torch.log(can+1e-9),1)+F.logsigmoid(gate)[:,None]
        tl=torch.cat([n.tiles(fm,qq[:,j],hand[:,j]) for j in range(4)],0)[None]; tl=F.log_softmax(tl+torch.log(tm+1e-9),2)
        return torch.cat([wait[:,None],cl,torch.full((1,2),-60.)],1),tl,torch.sigmoid(n.value(h))
def main(p,out,shift=25.):
    n=Net(); d=torch.load(p,weights_only=False); n=Net(d.get('c',96),d.get('blocks',6)); n.load_state_dict(d['net']); r=Raw(n,shift).eval(); o=torch.zeros(1,7024,dtype=torch.int32); m=torch.zeros(1,2307,dtype=torch.bool); m[0,0]=True; m[0,1:600]=True
    torch.onnx.export(r,(o,m),out,input_names=['observations','masks'],output_names=['first_logp','tile_logp','value'],opset_version=17,dynamo=False); 
if __name__=='__main__': main(sys.argv[1],sys.argv[2],float(sys.argv[3]) if len(sys.argv)>3 else 25.)
