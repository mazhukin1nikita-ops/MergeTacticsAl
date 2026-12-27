import warnings; warnings.filterwarnings('ignore')
from lab3 import *
from sklearn.model_selection import KFold
lab=np.where(y>=0)[0]; fr=np.array([hash((m[0],m[1]//12))%5 for m in M]); P=np.zeros((len(X),len(N)))
T=np.stack([small(x) for x in X]); np.save('T.npy',T)
for f in range(5):
    A,B=data(lab[fr[lab]!=f],450); m=MLPClassifier((40,),alpha=1e-3,max_iter=30,random_state=f).fit(A,B); j=np.where(fr==f)[0]; P[np.ix_(j,m.classes_)]=m.predict_proba(T[j])
np.save('Pcv.npy',P); g=P.argmax(1); c=P.max(1); d=np.where((y>=0)&(g!=y))[0]; u=np.where((y<0)&(c>.9))[0]
print('спорных',len(d),'неразмеченных уверенно',len(u),'неразмеченных прочих',((y<0)&(c<=.9)).sum())
from collections import Counter; print(Counter((N[a],N[b]) for a,b in zip(y[d],g[d])).most_common(12)); print(Counter(N[b] for b in g[u]))
rs2=np.random.RandomState(3); sh=np.concatenate([d[np.argsort(-c[d])][:120],rs2.choice(u,60,False)])
W=Image.new('RGB',(20*74,9*98)); dr=ImageDraw.Draw(W)
for k,i in enumerate(sh): a,b=(k%20)*74,(k//20)*98; W.paste(Image.fromarray(X[i]),(a,b+12)); dr.text((a+1,b),(N[y[i]][:5]+'>' if y[i]>=0 else '+')+N[g[i]][:6],fill=(255,255,0))
W.save('q10.png'); np.save('dsp.npy',d)
