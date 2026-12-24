import numpy as np, cv2
from PIL import Image,ImageDraw
from sklearn.linear_model import LogisticRegression
SEED={'mega_knight':[3,33,38,44,54,73,88,97,101,131,154],'goblin_machine':[4,102],'knight':[5,11,36,62,66,146,162,164,173,153],'firecracker':[7,16,19,27,34,39,42,55,78,79-79+91,92,96,114,118,139,160,161,175,112],
'pekka':[8,14,20,35,51,80,90,95,120,121,136,152,167,176],'giant':[9,24,60,82,94,99,115,135,148],'dark_prince':[10,46,61,81,143,144],'archer':[13,56,67,145,147],'spear_goblin':[17,41,76,117,122],'musketeer':[18,72,158,166],
'dart_goblin':[21,65,79,93,110,150,172],'dummy':[23,116],'bomber':[1,26,49,53,75,86,104,128,137],'boss_bandit':[29,70,124,133],'princess':[30,48,69,125,177],'royal_ghost':[31,57,134],'magic_archer':[37,43,45,89,119],
'goblins':[52,64,123],'valkyrie':[2,59,83,179],'archer_queen':[87,126],'witch':[100,138],'golden_knight':[103],'pot':[159],'junk':[0,12,15,40,63,74,85,111,132,169,108,141,142]}
def feats(X): return np.stack([cv2.resize(x,(14,16),interpolation=cv2.INTER_AREA) for x in X]).astype(np.float32).reshape(len(X),-1)/255
if __name__=='__main__':
    X=np.load('crops.npy'); F=np.load('F.npy'); L=np.load('L.npy'); N=list(SEED); y=np.full(len(L),-1)
    for i,n in enumerate(N):
        for c in SEED[n]: y[L==c]=i
    tr=y>=0; print(tr.sum(),len(y)); m=LogisticRegression(C=.3,max_iter=300).fit(F[tr],y[tr]); p=m.predict_proba(F); np.save('p1.npy',p); q=p.argmax(1); c=p.max(1)
    bad=np.where(tr&(q!=y))[0]; print('несогласных с разметкой',len(bad))
    un=np.where((~tr)|(c<.8)|(tr&(q!=y)))[0]; print('сомнительных',len(un))
    r=np.random.RandomState(0); un=un[np.argsort(c[un])]; pick=un[np.linspace(0,len(un)-1,200).astype(int)]
    W=Image.new('RGB',(20*74,10*98)); d=ImageDraw.Draw(W)
    for k,i in enumerate(pick): x,yy=(k%20)*74,(k//20)*98; W.paste(Image.fromarray(X[i]),(x,yy+12)); d.text((x+1,yy),N[m.classes_[q[i]]][:9]+' %d'%(100*c[i]),fill=(255,255,0))
    W.save('q6.png')
