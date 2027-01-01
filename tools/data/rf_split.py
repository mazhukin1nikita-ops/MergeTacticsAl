# матчи в наборах Roboflow: смена арены (края кадра) или разрыв во времени/номере; делим матчами 70/12/18
import zipfile,json,re,glob,numpy as np,cv2; from collections import defaultdict,Counter; import rcrops as C
SEC=lambda g:(lambda a:int(a[0][-2:])*86400+int(a[1][:2])*3600+int(a[1][2:4])*60+int(a[1][4:]))(re.findall(r'\d+',g))
out={}
for src,zp,key,gap in (('rf_char','/home/claude/w/rf1/x/ClashRoyaleCharDetector.v6i.yolov8.zip',lambda g:int(re.findall(r'\d+',g)[0]),12),('rf_enemy',glob.glob('/home/claude/w/rf2/x/*.zip')[0],SEC,25)):
    Z=zipfile.ZipFile(zp); G=defaultdict(list); [G[n.split('/')[-1].split('.rf.')[0]].append(n) for n in Z.namelist() if n.endswith('.jpg')]; K=sorted(G,key=key); pv=None;pk=None;m=-1;M={};st=0
    for g in K:
        im=cv2.imdecode(np.frombuffer(Z.read(C.pick(Z,G[g])),np.uint8),1); h,w=im.shape[:2]
        if src=='rf_char': e=np.concatenate([cv2.resize(im[int(.15*h):int(.9*h),:int(.05*w)],(2,12),interpolation=cv2.INTER_AREA).ravel(),cv2.resize(im[int(.15*h):int(.9*h),int(.95*w):],(2,12),interpolation=cv2.INTER_AREA).ravel()]).astype(float)
        else: e=None
        k=key(g); new=pk is None or k-pk>gap or (e is not None and np.abs(e-pv).mean()>28)
        new=new or (src=='rf_enemy' and k-st>330); st=k if new else st; m+=new; M[g]=m; pk=k; pv=e
    c=Counter(M.values()); print(src,'матчей',len(c),sorted(c.values(),reverse=True)[:30]); r=np.random.default_rng(5); ids=sorted(c); r.shuffle(ids); tot=sum(c.values()); P={};s=0
    a=b=0
    for i in ids:
        if a<.18*tot and c[i]<.13*tot: P[i]='test'; a+=c[i]
        elif b<.12*tot and c[i]<.1*tot: P[i]='val'; b+=c[i]
        else: P[i]='train'
    out[src]={g:(int(M[g]),P[M[g]]) for g in K}; print(Counter(P[x] for x in M.values()),Counter(P.values()))
json.dump(out,open('/home/claude/w/cr/out/rf_split.json','w'))
