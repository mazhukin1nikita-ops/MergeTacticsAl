import numpy as np, cv2
from PIL import Image,ImageDraw
from sklearn.cluster import KMeans
from sklearn.decomposition import PCA
X=np.load('crops.npy'); F=np.stack([cv2.resize(x,(14,16),interpolation=cv2.INTER_AREA) for x in X]).astype(np.float32).reshape(len(X),-1)/255
np.save('F.npy',F); P=PCA(40,random_state=0).fit_transform(F); K=180
km=KMeans(K,n_init=2,random_state=0).fit(P); L=km.labels_; np.save('L.npy',L)
D=np.linalg.norm(P-km.cluster_centers_[L],axis=1)
W=Image.new('RGB',(15*148,12*100),(0,0,0)); d=ImageDraw.Draw(W)
for k in range(K):
    ix=np.where(L==k)[0]; ix=ix[np.argsort(D[ix])]; a,b=ix[0],ix[int(len(ix)*.85)]
    x,y=(k%15)*148,(k//15)*100; W.paste(Image.fromarray(X[a]),(x,y+14)); W.paste(Image.fromarray(X[b]),(x+72,y+14)); d.text((x+2,y+1),'%d  n%d'%(k,len(ix)),fill=(255,255,0))
W.crop((0,0,2220,600)).save('q5a.png'); W.crop((0,600,2220,1200)).save('q5b.png')
