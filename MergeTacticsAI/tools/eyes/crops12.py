import glob,os,re
import numpy as np
from PIL import Image
Xc=[];M=[]
for i in (10,11,12):
    fr={os.path.basename(f)[2:8]:f for f in glob.glob('m%d/frames/*'%i)}; cur=None
    for l in open('box%d.txt'%i):
        n,k,loc,cx,cy,st=l.split(); cx=float(cx)/2; cy=float(cy)/2
        if n!=cur: im=Image.open(fr[n]).convert('RGB'); cur=n
        x=round(cx-10); y=round(cy)
        c=im.crop((x-36,y+4,x+36,y+88)); Xc.append(np.asarray(c)); M.append((i,int(n),k,int(loc),cx,cy,int(st)))
Xc=np.stack(Xc); np.save('crops12.npy',Xc); np.save('meta12.npy',np.array(M,dtype=object),allow_pickle=True); print(Xc.shape)
