import torch,torch.nn as nn,torch.nn.functional as F,numpy as np
from bench_m import RB
from model import cb
VW,VH=368,489; GX,GY,GW,GH=33.5,46.4,16.644,13.359
def lerp(n,c):   # строки: клетки; столбцы: точки карты; линейная выборка
    W=np.zeros((len(c),n),np.float32)
    for i,v in enumerate(c): v=min(max(v,0),n-1); a=int(np.floor(v)); b=min(a+1,n-1); W[i,a]+=1-(v-a); W[i,b]+=v-a
    return torch.from_numpy(W)
class Det(nn.Module):
    """Вид поля 368 x 489 -> 2 x 32 x 18: есть ли войско в клетке, своё и чужое."""
    def __init__(s,c=(16,32,48,96,64)):
        super().__init__(); a,b,d,e,u=c
        s.s1=cb(3,a,5,2); s.s2=cb(a,b,3,2); s.s3=nn.Sequential(RB(b,d,2),RB(d,d)); s.s4=nn.Sequential(RB(d,e,2),RB(e,e),RB(e,e)); s.l=nn.Conv2d(e,u,1); s.k=nn.Conv2d(d,u,1); s.h=nn.Sequential(cb(u,u,3)); s.o=nn.Conv2d(u,64,1); s.p=nn.Conv2d(64,2,1)
        n8w,n8h=46,62; s.register_buffer('wx',lerp(n8w,[(GX+(i+.5)*GW)/8-.5 for i in range(18)])); s.register_buffer('wy',lerp(n8h,[(GY+(i+.5)*GH)/8-.5 for i in range(32)]))
    def forward(s,x):
        x=s.s3(s.s2(s.s1(x))); y=s.s4(x); y=F.interpolate(s.l(y),scale_factor=2,mode='nearest')[:,:,:x.shape[2],:x.shape[3]]; z=s.h(F.relu(y+s.k(x)))
        z=s.o(z); z=torch.matmul(s.wy,torch.matmul(z,s.wx.t())); return s.p(F.relu(z))
if __name__=='__main__':
    import time; torch.set_num_threads(2); m=Det().to(memory_format=torch.channels_last); x=torch.randn(8,3,VH,VW).to(memory_format=torch.channels_last); print(m(x).shape,sum(p.numel() for p in m.parameters())//1000,'тыс.')
    ops=[0]; hs=[q.register_forward_hook(lambda m_,i,o: ops.__setitem__(0,ops[0]+m_.weight.numel()*o.shape[-1]*o.shape[-2])) for q in m.modules() if isinstance(q,nn.Conv2d)]; m.eval(); m(x[:1]); [h.remove() for h in hs]; print('MMAC %.0f'%(ops[0]/1e6)); m.train()
    def st():
        with torch.autocast('cpu',torch.bfloat16): l=m(x).float().mean()
        l.backward()
    st(); t=time.time(); st(); st(); st(); print('%.0f кадров/с'%(24/(time.time()-t)))
