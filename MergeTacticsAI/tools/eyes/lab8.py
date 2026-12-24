# Войска соперника: ручная разметка кадров «Готовься», боя и просмотра поля + свои войска с новой записи.
import warnings; warnings.filterwarnings('ignore')
import lab3; from lab3 import *
import json,sys
X1=np.load('crops.npy'); y1=np.load('final_y.npy'); X2=np.load('crops9.npy'); L=[l.split() for l in open('eye9.txt')]
N=lab3.N+['skeleton_king']; lab3.N=N
y2=np.array([N.index(p[6]) if float(p[7])>.93 and p[6] in N else -1 for p in L])
src=open('lab7.py').read(); a=src.index("H={"); b=src.index("L3=[]"); exec(src[a:b])
L3=[]
for i in(10,11,12): L3+=[l.split() for l in open('eye%d.txt'%i)]
X3=np.load('crops12.npy'); s3=np.load('y12.npy'); y3=np.array([(N.index('junk') if L3[j][6]=='junk' else N.index(v)) if v and v in N else -1 for j,v in enumerate(s3)])
X4=np.load('crops13.npy'); s4=np.load('y13.npy'); y4=np.array([N.index(v) if v in N else -1 for v in s4])
XF=np.load('cropsF.npy'); sF=np.load('yF.npy'); MF=np.load('metaF.npy',allow_pickle=True); yF=np.array([N.index(v) if v in N else (N.index('junk') if v else -1) for v in sF])
X=np.concatenate([X1,X2,X3,X4,XF]); y=np.concatenate([y1,y2,y3,y4,yF]); n0=len(X)-len(XF); T=np.stack([small(x) for x in X])
rF=np.array([m[0] for m in MF]); lab=np.where(y>=0)[0]; own=lab[lab<n0]; foe=lab[lab>=n0]; g=np.arange(len(y))//40%5
def data2(o,f,k,share=float(__import__("os").environ.get("SH",".5"))):
    A=[];B=[]
    for n in range(len(N)):
        jo=o[y[o]==n]; jf=f[y[f]==n]
        if len(jo)==0 and len(jf)==0: continue
        kf=0 if len(jf)==0 else int(k*(share if len(jo) else 1)); kf=min(kf,len(jf)*25)
        for i in list(rs.choice(jo,k-kf) if len(jo) and k>kf else [])+list(rs.choice(jf,kf) if kf else []):
            x=X[i]
            if i>=n0 and rs.rand()<float(__import__("os").environ.get("FL",".3")): x=x[:,::-1]
            A.append(small(aug(np.ascontiguousarray(x))) if rs.rand()<.8 else small(x)); B.append(n)
    return np.array(A),np.array(B)
def rep(m,t,nm):
    pr=m.predict_proba(T[t]); q=m.classes_[pr.argmax(1)]; ok=q==y[t]; h=pr.max(1)>.85; print(nm,len(t),'верно %.4f'%ok.mean(),'уверенных %.3f верно %.4f'%(h.mean(),ok[h].mean()),flush=True); return q
H0=int(sys.argv[1]) if len(sys.argv)>1 else 48; K=int(sys.argv[2]) if len(sys.argv)>2 else 800; OUT=sys.argv[3] if len(sys.argv)>3 else None
if not OUT:
    hold=np.isin(rF[foe-n0],(11,13,22)); A,B=data2(own[g[own]!=0],foe[~hold],K); m=MLPClassifier((H0,),alpha=2e-3,max_iter=30,random_state=0).fit(A,B)
    q=rep(m,foe[hold],'соперник, записи не из обучения'); rep(m,own[g[own]==0],'свои, отложенные куски')
    t=foe[hold]; import collections; print(collections.Counter((N[a],N[b]) for a,b in zip(y[t],q) if a!=b).most_common(20))
else:
    A,B=data2(own,foe,K); m=MLPClassifier((H0,),alpha=2e-3,max_iter=45,random_state=0).fit(A,B); rep(m,own,'свои, всё'); rep(m,foe,'соперник, всё')
    nm=[N[i] for i in m.classes_]; q=lambda a:[int(round(v*1000)) for v in np.asarray(a).ravel()]
    json.dump({'about':f'Узнавание войск по картинке: 14x16 RGB → {H0} → классы. Обучено на 12 записях и видео каток, свои и чужие войска; веса ×1000.','w':14,'h':16,'names':nm,'hidden':H0,'w1':q(m.coefs_[0]),'b1':q(m.intercepts_[0]),'w2':q(m.coefs_[1]),'b2':q(m.intercepts_[1])},open(OUT,'w'),ensure_ascii=False,separators=(',',':'))
