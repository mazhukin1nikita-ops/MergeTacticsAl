import glob,os,re,numpy as np
from PIL import Image,ImageDraw
X=[];M=[]
for i in (1,2,3,4,5,6,7,8,9,10,11,13,21,22):
    d={21:'vs1',22:'vs2'}.get(i,f'm{i}'); fr={re.sub(r'\D','',os.path.basename(f))[:6]:f for f in glob.glob(d+'/frames/*')}; cur=None
    for l in open(f'fbox{i}.txt'):
        n,k,c,cx,cy,st,nm,p=l.split(); cx=float(cx)/2; cy=float(cy)/2
        if n!=cur: im=Image.open(fr[n]).convert('RGB'); cur=n
        if im.width!=540: im=im.resize((540,1200))
        x=round(cx-10); y=round(cy); X.append(np.asarray(im.crop((x-36,y+4,x+36,y+88)))); M.append((i,int(n),k,int(c),st,nm,float(p)))
X=np.stack(X); np.save('cropsF.npy',X); np.save('metaF.npy',np.array(M,dtype=object),allow_pickle=True)
C=16;R=7
for pg in range(0,len(X),C*R):
    W=Image.new('RGB',(C*96,R*132))
    for q,j in enumerate(range(pg,min(len(X),pg+C*R))):
        im=Image.fromarray(X[j]).resize((92,107),3); a,b=q%C*96,q//C*132; W.paste(im,(a,b)); ImageDraw.Draw(W).text((a,b+107),f'{j} {M[j][5][:10]}\n{M[j][2]} {M[j][6]:.2f} {M[j][0]}.{M[j][1]}',fill=(255,255,0))
    W.save(f'fp{pg//(C*R)}.png')
print(len(X))
