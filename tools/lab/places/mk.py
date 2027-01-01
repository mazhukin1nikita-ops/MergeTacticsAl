import numpy as np,json,base64,sys; sys.path.insert(0,'/tmp')
import mkbook as B
RU=dict(royal_giant='Королевский гигант',mega_knight='Мегарыцарь',royal_hogs='Королевские кабаны',giant_skeleton='Гигантский скелет',valkyrie='Валькирия',mini_pekka='Мини П.Е.К.К.А.',barbarian_king='Король варваров',firecracker='Огненная лучница',wizard='Колдун',witch='Ведьма',knight='Рыцарь',princess='Принцесса',xbow='Арбалет',goblin_gang='Банда гоблинов')
C=B.CARDS; T=[t for t in B.UN if any(k[0]==t for k in B.M)]; print(len(T),T)
COST=dict(knight=3,cannon=3,musketeer=4,ice_golem=2,ice_spirit=1,skeletons=1)
# показатели: итог (капли), башня спасена (%), остановил (% положений), урон чужой башне (%), размен (капли), что осталось для контратаки (капли)
def layer(t,c):
    S=np.zeros((6,17,18)); N=np.zeros((17,18)); Z=np.zeros((17,18)); W=np.zeros((17,18))
    for p in range(6):
        k=(t,c,p)
        if k not in B.H: continue
        b=B.B[k]
        for (x,y),v in B.H[k].items():
            i=(y-15,x); N[i]+=1; S[0][i]+=B.val(v,b); S[1][i]+=100*(b[0]-v[0]); S[3][i]+=100*(v[1]-b[1]); S[4][i]+=(b[3]-v[3])-(COST[c]-v[2]); S[5][i]+=v[2]
            if b[0]>=.25: W[i]+=1; Z[i]+=v[0]<=.1*1+0*b[0]
    return S,N,Z,W
def sm(a):
    q=np.zeros_like(a); w=np.zeros_like(a); ok=~np.isnan(a)
    for dy in(-1,0,1):
        for dx in(-1,0,1):
            g=(1 if dy==0 else .5)*(1 if dx==0 else .5); s=np.full_like(a,np.nan); H,Wd=a.shape
            s[max(0,-dy):H-max(0,dy),max(0,-dx):Wd-max(0,dx)]=a[max(0,dy):H-max(0,-dy),max(0,dx):Wd-max(0,-dx)]; m=~np.isnan(s); q[m]+=g*s[m]; w[m]+=g
    return np.where(ok,q/np.maximum(w,1e-9),np.nan)
out=[]; tot={}
for c in C:
    A=[layer(t,c) for t in T]; sets=[('all',A)]+[(t,[a]) for t,a in zip(T,A)]
    for nm,L in sets:
        S=sum(a[0] for a in L); N=sum(a[1] for a in L); Z=sum(a[2] for a in L); W=sum(a[3] for a in L)
        with np.errstate(all='ignore'): M=S/N; M[2]=100*Z/W
        if np.nansum(W)==0: M[2]=np.nan
        M=np.array([sm(m) for m in M]); tot[(nm,c)]=M; out.append((nm,c,M))
