import torch,torch.nn as nn,torch.nn.functional as F
V=1674  # 1672 имени + «неизвестно» (1672) + «пусто» (1673)
UNK,NO=1672,1673
K=40;Q=48
class Net(nn.Module):
    """board/heads общие для обучения и для выгрузки в ONNX. Без нормировок: вклад каждого слоя вначале мал."""
    def __init__(s,c=96,blocks=8):
        super().__init__(); s.c=c
        s.name=nn.Embedding(V,K); nn.init.normal_(s.name.weight,0,.3)
        s.ent=nn.Sequential(nn.Linear(K+10,64),nn.ReLU(),nn.Linear(64,48))
        s.stem=nn.Conv2d(48+6,c,4,2,1); s.pos=nn.Parameter(torch.zeros(1,c,16,9)); s.fpos=nn.Parameter(torch.zeros(1,6,32,18)); nn.init.normal_(s.fpos,0,.1)
        s.glob=nn.Sequential(nn.Linear(18+K*6,256),nn.ReLU(),nn.Linear(256,256),nn.ReLU()); s.g2c=nn.Linear(256,c)
        s.conv=nn.ModuleList([nn.Conv2d(c,c,3,padding=1) for _ in range(blocks)]); s.mix=nn.ModuleList([nn.Linear(2*c+256,c) for _ in range(blocks//4)])
        s.body=nn.Sequential(nn.Linear(2*c+256,256),nn.ReLU())
        s.gate=nn.Linear(256,1); s.value=nn.Linear(256,1); s.card=nn.Sequential(nn.Linear(256+K+3,96),nn.ReLU(),nn.Linear(96,1))
        s.up=nn.Conv2d(c,4*Q,1); s.fine=nn.Conv2d(48+6,Q,3,padding=1); s.f2=nn.Conv2d(Q,Q,1); s.q=nn.Sequential(nn.Linear(256+K+3,128),nn.ReLU(),nn.Linear(128,Q)); s.q0=nn.Embedding(V,576); nn.init.zeros_(s.q0.weight)
        for k in s.conv: nn.init.normal_(k.weight,0,.3/(9*c)**.5)
    def ents(s,c,feat): return s.ent(torch.cat([s.name(c),feat],-1))
    def board(s,grid,g):
        b=grid.shape[0]; fg=torch.cat([grid,s.fpos.expand(b,-1,-1,-1)],1); g=s.glob(g); x=F.relu(s.stem(fg)+s.pos+s.g2c(g)[:,:,None,None])
        for i,k in enumerate(s.conv):
            y=k(x)
            if i%4==3: y=y+s.mix[i//4](torch.cat([x.mean((2,3)),x.amax((2,3)),g],1))[:,:,None,None]
            x=F.relu(x+y)
        h=s.body(torch.cat([x.mean((2,3)),x.amax((2,3)),g],1)); f=s.f2(F.relu(F.pixel_shuffle(s.up(x),2)+s.fine(fg))); return h,f
    def cards(s,h,hc,hf): # hc B×4 номера, hf B×4×3
        q=torch.cat([h[:,None].expand(-1,hc.shape[1],-1),s.name(hc),hf],-1); return s.card(q)[...,0],q
    def tiles(s,f,q,c): # f B×Q×32×18, q B×(256+K+3), c — номер карты
        return torch.bmm(s.q(q)[:,None],f.flatten(2))[:,0]+s.q0(c)
