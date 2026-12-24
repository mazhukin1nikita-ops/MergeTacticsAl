import numpy as np, cv2, sys
from lab import SEED
from PIL import Image,ImageDraw
from sklearn.neural_network import MLPClassifier
X=np.load('crops.npy'); M=np.load('meta.npy',allow_pickle=True); L=np.load('L.npy'); un=np.load('un.npy'); uL=np.load('unL.npy'); p1=np.load('p1.npy')
S0=dict(SEED); S0['goblin_demolisher']=S0.pop('pot')
N=list(S0)+['bandit','mini_pekka']; y=np.full(len(X),-1); N0=list(SEED)
for n,cs in S0.items():
    for c in cs: y[L==c]=N.index(n)
q=p1.argmax(1); c=p1.max(1)
y[(y>=0)&(c<.88)]=-1
ex={'bandit':[76],'mini_pekka':[26],'goblin_demolisher':[33,70,43],'golden_knight':[58,124],'witch':[17,35,95,148],'archer_queen':[44,138,159],'princess':[3,4,6,94,136,168],'dart_goblin':[0,36,56,61,75,87],'firecracker':[1,23,77,127,102],
'spear_goblin':[24,38,48],'boss_bandit':[10,72,101,115,41],'dark_prince':[37,50],'magic_archer':[31,83,126,131,140,158,156,80],'goblins':[39,164,71],'pekka':[21,62,120,147],'royal_ghost':[47,113,55],'goblin_machine':[105],'valkyrie':[63,161],'bomber':[40,22,143,8,67,169],'knight':[27],'junk':[7,29,49,52,60,65,144,139,111]}
for n,cs in ex.items():
    for k in cs: y[un[uL==k]]=N.index(n)
def small(x): return cv2.resize(x,(14,16),interpolation=cv2.INTER_AREA).astype(np.float32).ravel()/255
rs=np.random.RandomState(0)
wood=[X[i] for i in range(len(X)) if M[i][3]>=100][:0]
def aug(x):
    s=rs.uniform(.88,1.14); t=np.float32([[s,0,36*(1-s)+rs.uniform(-3,3)],[0,s,30*(1-s)+rs.uniform(-4,4)]])
    z=cv2.warpAffine(x,t,(72,84),borderMode=cv2.BORDER_REFLECT); z=np.clip(z*rs.uniform(.85,1.12)+rs.uniform(-8,8),0,255)
    if rs.rand()<.18:   # полоска соседа поперёк
        yy=rs.randint(25,70); xx=rs.randint(-20,50); z[yy:yy+7,max(0,xx):xx+46]=(70,165,235)
    return z.astype(np.uint8)
def grass_mask(x):
    z=x.astype(int); bg=np.median(z[:14].reshape(-1,3),0); d=np.abs(z-bg).max(2)>38; d=cv2.morphologyEx(d.astype(np.uint8),cv2.MORPH_OPEN,np.ones((3,3))); d=cv2.morphologyEx(d,cv2.MORPH_CLOSE,np.ones((7,7))); return d>0
def data(ix,k):
    A=[];B=[]
    for n in range(len(N)):
        jj=ix[y[ix]==n]
        if len(jj)==0: continue
        for i in rs.choice(jj,k): A.append(small(aug(X[i])) if rs.rand()<.8 else small(X[i])); B.append(n)
    return np.array(A),np.array(B)
if __name__=='__main__':
    lab=np.where(y>=0)[0]; rec=np.array([m[0] for m in M]); print({n:int((y==i).sum()) for i,n in enumerate(N)})
    for hold in (8,6):
        A,B=data(lab[rec[lab]!=hold],500); m=MLPClassifier((40,),alpha=1e-3,max_iter=40,random_state=0,early_stopping=False).fit(A,B)
        t=lab[(rec[lab]==hold)]; T=np.stack([small(X[i]) for i in t]); pr=m.predict_proba(T); g=m.classes_[pr.argmax(1)]; r=y[t]
        ok=g==r; print('экзамен на записи',hold,len(t),'верно %.4f'%ok.mean(),'при уверенности>.8: %.4f покрытие %.3f'%(ok[pr.max(1)>.8].mean(),(pr.max(1)>.8).mean()))
        from collections import Counter; print(Counter((N[a],N[b]) for a,b in zip(r[~ok],g[~ok])).most_common(14))
        bad=t[~ok]; np.save('bad%d.npy'%hold,np.stack([bad,g[~ok]]))
