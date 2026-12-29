# Куда и что ставят топы на «Хоге 2.6» в зависимости от угрозы. Пишет prior.txt: для 4 положений и 8 карт — насколько охотно играют карту и карту клеток.
# Клетки — глазами игрока, своя сторона внизу (как в Duel), угроза всегда слева (правую отражаем).
import sys,numpy as np; sys.path.insert(0,'/home/claude/w/relog'); sys.path.insert(0,'/home/claude/w/hog'); from dt import D,E,V; from feat import T,R,H26
from scipy.ndimage import gaussian_filter
KEY='hog musketeer ice_golem ice_spirit skeletons cannon fireball log'.split(); C=np.zeros((4,8,32,18)); N=np.zeros((4,8)); P=np.zeros((4,8)); ctxn=np.zeros(4)
for k in range(32):
    h=np.memmap(R+'%d.h'%k,D,'r'); e=np.memmap(R+'%d.e'%k,E,'r'); own=np.concatenate([h['hand'],h['next'][:,None],h['queue']],1); I=np.nonzero((np.isin(own,H26).sum(1)>=7)&(h['q']>=1))[0]
    if not len(I): continue
    q=np.asarray(h[I]); n=q['n'].astype(np.int64); B=len(q); bi=np.repeat(np.arange(B),n); st=np.cumsum(n)-n; ix=np.arange(n.sum())-np.repeat(st,n)+np.repeat(q['off'].astype(np.int64),n); r=e[ix]
    c=np.minimum(r['c'].astype(int),len(V)); a=T[c]; ok=((r['f']&7)==1)&((r['f']>>3&1)==1)&(a[:,0]>=.25)&(a[:,1]==0); y=r['y'][ok]/1000.; x=r['x'][ok]/1000.; b=bi[ok]
    ymin=np.full(B,99.); np.minimum.at(ymin,b,y); o=np.nonzero(y==ymin[b])[0]; xx=np.full(B,9.); xx[b[o]]=x[o]
    ctx=np.where(ymin>=24,0,np.where(ymin>=17,1,np.where(ymin>=9.5,2,3))); fl=(xx>=9)&(ctx>0); np.add.at(ctxn,ctx,1)
    for j,card in enumerate(H26):
        s=(q['hand']==card); has=s.any(1)&(q['can']>>s.argmax(1)&1==1); np.add.at(N,(ctx[has],j),1)
        m=(q['act']==1)&(q['hand'][np.arange(B),np.minimum(q['slot'],3)]==card); np.add.at(P,(ctx[m],j),1)
        ty=31-q['tile'][m]//18; tx=17-q['tile'][m]%18  # в записи клетки отражены слева направо
        tx=np.where(fl[m],17-tx,tx); np.add.at(C,(ctx[m],j,ty,tx),1)
        z=ctx[m]==0; np.add.at(C,(np.zeros(z.sum(),int),j,ty[z],17-tx[z]),1)
print('снимков по угрозе',ctxn.astype(int)); rate=P/np.maximum(N,1); print('ходов на карту',P.sum(0).astype(int)); print(np.round(rate,3)); np.set_printoptions(linewidth=200)
with open('prior.txt','w') as o:
    for t in range(4):
        g=np.log(rate[t]/ (P[t].sum()/N[t].sum()))
        for j in range(8):
            f=gaussian_filter(C[t,j],.6)+C[t,j].sum()*2e-4; f=f/f.max(); l=np.round(-10*np.log(f)).clip(0,70).astype(int); o.write('%d %s %.3f %s\n'%(t,KEY[j],g[j],' '.join(map(str,l.ravel()))))
            top=np.argsort(-C[t,j].ravel())[:4]; print(t,KEY[j],[(int(z%18),int(z//18),int(C[t,j].ravel()[z])) for z in top])
