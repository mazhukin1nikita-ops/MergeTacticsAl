import numpy as np,torch,sys,glob,os
sys.path.insert(0,'/home/claude/w/relog'); from dt import D,E
from model import V,UNK,NO,K
R='/home/claude/w/relog/out2/'
def shard(i): return np.memmap(R+'%d.h'%i,D,'r'),np.memmap(R+'%d.e'%i,E,'r')
def T(x,t=torch.float32): return torch.from_numpy(np.ascontiguousarray(x)).to(t)
def batch(h,e,rng,noise=True,flip=None):
    """Клетки в записи отражены слева направо (ошибка выгрузки), здесь их возвращаем. h — строки заголовков, e — все войска куска. Возвращает словарь тензоров."""
    B=len(h); n=h['n'].astype(np.int64); bi=np.repeat(np.arange(B),n); st=np.cumsum(n)-n; ix=np.arange(n.sum())-np.repeat(st,n)+np.repeat(h['off'].astype(np.int64),n); r=e[ix]
    kind=r['f']&7; keep=kind!=3; own=(r['f']>>3&1)==0
    c=r['c'].astype(np.int64); x=r['x']/1000.; y=r['y']/1000.; hp=r['hp']/255.
    fl=rng.random(B)<.5 if flip is None else np.full(B,flip)
    if noise:
        lvl=rng.random(B)<.8; L=lvl[bi]; m=len(c)
        keep&=~(L&(rng.random(m)<.09)); z=rng.random(m); c=np.where(L&(z<.03),UNK,np.where(L&(z>.965),c[rng.integers(0,max(1,m),m)] if m else c,c))
        x=x+L*rng.normal(0,.22,m); y=y+L*rng.normal(0,.22,m); hp=np.clip(hp+L*rng.normal(0,.05,m),.02,1)
    x=np.where(fl[bi],18-x,x); x=np.clip(x,0,17.99); y=np.clip(y,0,31.99); cx=np.floor(x); cy=np.floor(y)
    ft=np.stack([own,~own,kind==1,kind==4,r['f']>>4&1,r['f']>>5&1,hp,x-cx-.5,y-cy-.5,np.zeros(len(c))],1)
    ce=[c[keep]]; fe=[ft[keep]]; ge=[(bi*576+cy.astype(np.int64)*18+cx.astype(np.int64))[keep]]
    # свои карты в пути
    for a in (h['p01'][:,0:4],h['p01'][:,4:8],h['p2']):
        q=a[:,0].astype(np.int64)|a[:,1].astype(np.int64)<<8; ok=q!=65535; j=np.nonzero(ok)[0]
        if len(j)==0: continue
        px=a[j,2]/10.; py=a[j,3]/5.; px=np.where(fl[j],18-px,px); px=np.clip(px,0,17.99); py=np.clip(py,0,31.99); z=np.zeros(len(j)); o=np.ones(len(j))
        ce.append(q[j]); fe.append(np.stack([o,z,z,z,z,z,o,px-np.floor(px)-.5,py-np.floor(py)-.5,o],1)); ge.append(j*576+np.floor(py).astype(np.int64)*18+np.floor(px).astype(np.int64))
    t=h['t']/20.; free=h['free']/1000.; foe=h['foe']/1000.
    if noise: foe=np.clip(foe+(rng.random(B)<.5)*rng.normal(0,1.2,B),0,10); free=np.clip(free-rng.random(B)*.3,0,10)
    tw=h['tow']/255.; tw=np.where(fl[:,None],tw[:,[0,2,1,3,5,4]],tw)
    g=np.concatenate([np.stack([t/300,(t<120),(t>=120)&(t<240),t>=240,t>=180,free/10,foe/10,free>=9.8,foe>=9,h['cr'][:,0]/3,h['cr'][:,1]/3,np.minimum(t,20)/20],1),tw],1)
    def nm(a): a=a.astype(np.int64); return np.where(a>=65535,NO,a)
    pl=h['plays'].reshape(B,6,5); pc=nm(pl[:,:,0].astype(np.int64)|pl[:,:,1].astype(np.int64)<<8); age=pl[:,:,2]/4.
    return dict(c=T(np.concatenate(ce),torch.int64),f=T(np.concatenate(fe)),g=T(np.concatenate(ge),torch.int64),G=T(g),hand=T(nm(h['hand']),torch.int64),hf=T(np.stack([(h['cost']&15)/10.,(h['cost']>>4)&1,(h['cost']>>5)&1],-1)),can=T((h['can'][:,None]>>np.arange(4)[None])&1,torch.bool),
        next=T(nm(h['next']),torch.int64),queue=T(nm(h['queue']),torch.int64),seen=T(nm(h['seen']),torch.int64),pc=T(pc,torch.int64),age=T(age),
        act=T(h['act']),slot=T(h['slot'],torch.int64),tile=T(np.where(~fl,(h['tile']//18)*18+17-h['tile']%18,h['tile']),torch.int64),res=T(np.sign(h['res'].astype(int)-4)),q=T(h['q']),B=B)
def features(net,b):
    """Собирает карту и общий вектор."""
    e=net.ents(b['c'],b['f']); grid=torch.zeros(b['B']*576,48,dtype=e.dtype).index_add(0,b['g'],e).view(b['B'],32,18,48).permute(0,3,1,2)
    return grid,globs(net,b)
def globs(net,b):
    nm=net.name; ok=lambda a:(a!=NO).float()[...,None]
    hand=(nm(b['hand'])*ok(b['hand'])).sum(1); nx=nm(b['next'])*ok(b['next']); qu=(nm(b['queue'])*ok(b['queue'])).sum(1); seen=(nm(b['seen'])*ok(b['seen'])).sum(1)/2
    last=(nm(b['pc'][:,:4])*ok(b['pc'][:,:4])).sum(1)/2; fresh=(nm(b['pc'])*ok(b['pc'])*torch.exp(-b['age']/4)[...,None]).sum(1)
    return torch.cat([b['G'],hand,nx,qu,seen,last,fresh],1)
