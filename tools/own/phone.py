import numpy as np
from model import UNK
class Phone:
    """Портит поле так, как его видит телефон: имена, пропуски, дрожь, здоровье, эликсир соперника. Ошибка живёт вместе с войском, а не мигает каждый кадр."""
    def __init__(s,n,seed=0,power=1.):
        s.n=n; s.r=np.random.default_rng(seed); s.p=power; s.name=np.zeros((n,2048),np.int16); s.vis=np.zeros((n,2048),np.int8); s.j=np.zeros((n,2048,2),np.float32); s.hp=np.zeros((n,2048),np.int8); s.el=np.zeros(n,np.float32); s.miss=np.zeros((n,256),bool)
    def reset(s,i):
        s.name[i]=0; s.vis[i]=0; s.j[i]=0; s.hp[i]=0; s.el[i]=s.r.normal(0,.6)*s.p; s.miss[i]=s.r.random(256)<.10*s.p
    def see(s,I,o):
        """I — номера боёв, o — их поля (N×7024). Возвращает испорченные копии."""
        z=o.copy(); N=len(o); r=s.r; p=s.p; R=z[:,224:].reshape(N,200,34); n=z[:,48]
        top=int(n.max()) if N else 0; q=R[:,:top]; bi,ri=np.nonzero((np.arange(top)[None]<n[:,None])&(q[:,:,1]==1)); e=np.asarray(I)[bi]; id_=q[bi,ri,0]%2048; m=len(bi)
        new=s.vis[e,id_]==0; v=s.vis[e,id_]
        # 0 — ещё не было, 1..3 — появляется, 4 — видно, 5 — потеряли.
        v=np.where(new,np.where(r.random(m)<.5*p,2,3),np.where(v<4,v+1,np.where(v==4,np.where(r.random(m)<.025*p,5,4),np.where(r.random(m)<.35,4,5)))); s.vis[e,id_]=v
        nm=s.name[e,id_]; k=r.random(m); nm=np.where(new,np.where(k<.06*p,1,np.where(k<.12*p,2,0)),np.where((nm>0)&(r.random(m)<.06),0,nm)); s.name[e,id_]=nm; c=q[bi,ri,3]
        s.j[e,id_]=s.j[e,id_]*.7+r.normal(0,.15*p,(m,2)); h=s.hp[e,id_]; h=np.where(new,np.where(r.random(m)<.2*p,1,2),h); s.hp[e,id_]=h
        q[bi,ri,3]=np.where(nm==1,UNK,np.where(nm==2,c[r.integers(0,max(m,1),m)] if m else c,c)); q[bi,ri,4]=np.clip(q[bi,ri,4]+s.j[e,id_,0]*1000,0,17990); q[bi,ri,5]=np.clip(q[bi,ri,5]+s.j[e,id_,1]*1000,0,31990)
        mx=q[bi,ri,7]; q[bi,ri,6]=np.where((h==1)|(q[bi,ri,6]<0),mx,np.clip(q[bi,ri,6]*(1+r.normal(0,.04*p,m)),1,np.maximum(mx,1))); q[bi,ri,1]=np.where(v==4,1,0)  # невидимое войско пропускаем
        s.el[I]=s.el[I]*.985+r.normal(0,.17*p,N); z[:,115]=np.clip(z[:,115]+s.el[I]*1e4,0,1e5); z[:,2]=np.minimum(z[:,2]//10000*10000+4000,100000)
        # Пропущенные карты соперника
        P=z[:,116:188].reshape(N,8,9); num=(z[:,114][:,None]-np.arange(8)[None])%256; gone=s.miss[np.asarray(I)[:,None],num]&(P[:,:,0]>=0); P[:,:,0]=np.where(gone,-1,P[:,:,0]); return z
