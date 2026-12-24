# Сравнение сетей для войск соперника: размер картинки, сила искажений. Перекрёстно по записям.
import warnings,sys; warnings.filterwarnings('ignore')
import cv2,numpy as np
src=open('lab9.py').read(); i=src.index("def data2("); exec(src[:i])
W_,H_,HID,K,JIT=int(sys.argv[1]),int(sys.argv[2]),int(sys.argv[3]),int(sys.argv[4]),float(sys.argv[5])
def sm(x): return cv2.resize(x,(W_,H_),interpolation=cv2.INTER_AREA).astype(np.float32).ravel()/255
def aug2(x):
    s=rs.uniform(.82,1.2); a=rs.uniform(-6,6)*np.pi/180*JIT; c,d=s*np.cos(a),s*np.sin(a)
    t=np.float32([[c,-d,36-36*c+30*d+rs.uniform(-5,5)],[d,c,34-36*d-34*c+rs.uniform(-6,6)]])
    z=cv2.warpAffine(x,t,(72,84),borderMode=cv2.BORDER_REFLECT).astype(np.float32)*rs.uniform(.8,1.18)*(1+rs.uniform(-.06,.06,3)*JIT)+rs.uniform(-10,10); z=np.clip(z,0,255)
    if rs.rand()<.3: yy=rs.randint(18,72); xx=rs.randint(-20,55); z[yy:yy+7,max(0,xx):xx+46]=(70,165,235) if rs.rand()<.6 else (200,45,60)
    return z.astype(np.uint8)
def d3(o,f,k):
    A=[];B=[]
    for n in range(len(N)):
        jo=o[y[o]==n]; jf=f[y[f]==n]
        if len(jo)==0 and len(jf)==0: continue
        kf=min(int(k*.65),len(jf)*30) if len(jf) else 0
        for i in list(rs.choice(jo,min(k-kf,k//2)) if len(jo) else [])+list(rs.choice(jf,kf) if kf else []):
            x=X[i]
            if i>=n0 and rs.rand()<.4: x=x[:,::-1]
            A.append(sm(aug2(np.ascontiguousarray(x))) if rs.rand()<.85 else sm(x)); B.append(n)
    return np.array(A),np.array(B)
P=[]
for F in ((2,9,22),(6,10,1),(7,15,3,5),(8,14,13),(21,11,4)):
    hold=np.isin(rF[foe-n0],F); A,B=d3(own,foe[~hold],K); m=MLPClassifier((HID,),alpha=3e-3,max_iter=25,random_state=0).fit(A,B); t=foe[hold]; pr=m.predict_proba(np.stack([sm(X[i]) for i in t])); P+=[(y[a],b,c) for a,b,c in zip(t,m.classes_[pr.argmax(1)],pr.max(1))]
P=np.array(P); ok=P[:,0]==P[:,1]; h=P[:,2]>.85; bb=P[:,0]==N.index('boss_bandit')
import collections
print(sys.argv[1:],'верно %.3f, уверенных %.3f, верно %.3f | Босс-бандитка %.2f'%(ok.mean(),h.mean(),ok[h].mean(),ok[bb].mean()),collections.Counter(N[int(v)] for v in P[bb&~ok,1]).most_common(5),flush=True)
