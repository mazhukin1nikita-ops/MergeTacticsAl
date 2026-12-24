import warnings; warnings.filterwarnings('ignore')
from lab3 import *
import json
P=np.load('Pcv.npy'); T=np.load('T.npy'); g=P.argmax(1); c=P.max(1); y2=y.copy()
u=(y<0)&(c>.9); y2[u]=g[u]
J=N.index('junk'); keep=lambda a,b:(N[a] in('firecracker','pekka','golden_knight','witch','archer_queen')) or (N[a]=='dart_goblin' and N[b]!='bomber')
for i in np.where((y>=0)&(g!=y))[0]:
    if keep(y[i],g[i]): continue
    y2[i]=g[i] if c[i]>.8 and (y[i]==J or (N[y[i]],N[g[i]])==('princess','bomber') or (N[y[i]],N[g[i]])==('dart_goblin','bomber') or N[g[i]]=='royal_ghost') else -1
import lab3; lab3.y=y2; y=y2
lab=np.where(y>=0)[0]; rec=np.array([m[0] for m in M]); print(len(lab))
def rep(m,t,nm):
    pr=m.predict_proba(T[t]); q=m.classes_[pr.argmax(1)]; ok=q==y[t]; h=pr.max(1)>.8; print(nm,len(t),'верно %.4f'%ok.mean(),'уверенных %.3f верно %.4f'%(h.mean(),ok[h].mean()))
if __name__=='__main__':
    for hold in (8,7,6):
        A,B=lab3.data(lab[rec[lab]!=hold],700); m=MLPClassifier((48,),alpha=2e-3,max_iter=35,random_state=0).fit(A,B); rep(m,lab[rec[lab]==hold],'запись %d'%hold)
    A,B=lab3.data(lab,900); m=MLPClassifier((48,),alpha=2e-3,max_iter=45,random_state=0).fit(A,B); rep(m,lab,'всё')
    nm=[N[i] for i in m.classes_]; q=lambda a:[int(round(v*1000)) for v in np.asarray(a).ravel()]
    json.dump({'about':'Узнавание войск по картинке: 14x16 RGB → 48 → классы. Обучено на 8 записях каток, веса ×1000.','w':14,'h':16,'names':nm,'hidden':48,'w1':q(m.coefs_[0]),'b1':q(m.intercepts_[0]),'w2':q(m.coefs_[1]),'b2':q(m.intercepts_[1])},open('unit_eyes.json','w'),ensure_ascii=False,separators=(',',':'))
    np.save('final_y.npy',y)
