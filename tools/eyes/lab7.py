# Доучивание на новой записи: уверенные ответы прежней сети + ручная разметка сомнительных.
import warnings; warnings.filterwarnings('ignore')
import lab3; from lab3 import *
import json
X1=np.load('crops.npy'); y1=np.load('final_y.npy'); X2=np.load('crops9.npy'); L=[l.split() for l in open('eye9.txt')]
N=lab3.N+['skeleton_king']; lab3.N=N
y2=np.array([N.index(p[6]) if float(p[7])>.93 and p[6] in N else -1 for p in L])
H={'skeleton_king':[1769,1784,1795,1805,1827,1838,1848,1858,1869,1880,1890,1899],
'archer_queen':[1307,1318,1328,1338,1348,1359,1369,1379,1390,1411,1422,1433,1444,1453,1463,1473,1483,1499,1549,1581,1592,1614,1624,1634,1645,1656,1687],
'dart_goblin':[360,373,380,1548,1559,1570,1676,1812,1823],'boss_bandit':[1811,1822,1833,1844,1854,1864,1875,1885,1897,1905],
'firecracker':[716,815,835,1050,1069,1746,1757,97,571],'archer':[1735,1084],'princess':[1728,1847],'golden_knight':[945,1381,1371,1153],'bomber':[1579,1673,1155,344,194,30,11],'pekka':[233,313,317,213],'musketeer':[237,1450,1480],'spear_goblin':[305,310,521],'magic_archer':[277],'mega_knight':[1440,1850,1721],'giant':[1486,1722]}
for n,ii in H.items(): y2[ii]=N.index(n)
L3=[]
for i in(10,11,12): L3+=[l.split() for l in open('eye%d.txt'%i)]
X3=np.load('crops12.npy'); s3=np.load('y12.npy'); y3=np.array([(N.index('junk') if 'junk' in N and L3[j][6]=='junk' else N.index(v)) if v and v in N else -1 for j,v in enumerate(s3)])
X=np.concatenate([X1,X2,X3]); y=np.concatenate([y1,y2,y3]); print('junk' in N, len(N)); lab3.X=X; lab3.y=y; T=np.stack([small(x) for x in X]); lab=np.where(y>=0)[0]
print({N[i]:int((y==i).sum()) for i in range(len(N))})
from sklearn.neural_network import MLPClassifier
def rep(m,t,nm):
    pr=m.predict_proba(T[t]); q=m.classes_[pr.argmax(1)]; ok=q==y[t]; h=pr.max(1)>.85; print(nm,len(t),'верно %.4f'%ok.mean(),'уверенных %.3f верно %.4f'%(h.mean(),ok[h].mean()),flush=True)
g=np.arange(len(y))//40%5  # куски подряд идущих кадров
A,B=lab3.data(lab[g[lab]!=0],700); m=MLPClassifier((48,),alpha=2e-3,max_iter=30,random_state=0).fit(A,B); rep(m,lab[g[lab]==0],'отложенные куски')
t=lab[(g[lab]==0)&(lab>=len(X1)+len(X2))]; rep(m,t,'из них новая запись')
A,B=lab3.data(lab,900); m=MLPClassifier((48,),alpha=2e-3,max_iter=45,random_state=0).fit(A,B); rep(m,lab,'всё')
nm=[N[i] for i in m.classes_]; q=lambda a:[int(round(v*1000)) for v in np.asarray(a).ravel()]
json.dump({'about':'Узнавание войск по картинке: 14x16 RGB → 48 → классы. Обучено на 11 записях и видео каток, веса ×1000.','w':14,'h':16,'names':nm,'hidden':48,'w1':q(m.coefs_[0]),'b1':q(m.intercepts_[0]),'w2':q(m.coefs_[1]),'b2':q(m.intercepts_[1])},open('unit_eyes3.json','w'),ensure_ascii=False,separators=(',',':'))
