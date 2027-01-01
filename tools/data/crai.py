import numpy as np,torch,zipfile,glob,cv2,pyarrow.parquet as pq; from bench_m import *; from pdata import MAP,NONE,CL; import rcrops as C; from collections import Counter,defaultdict
T=pq.read_table('/home/claude/w/cr/out/index_rf.parquet',columns=['source','frame','cls','x0','y0','x1','y1'],filters=[('source','=','rf_crai')]).to_pandas(); Z=zipfile.ZipFile(glob.glob('/home/claude/w/rf3/x/*.zip')[0]); G=defaultdict(list); [G[n.split('/')[-1].split('.rf.')[0]].append(n) for n in Z.namelist() if n.endswith('.jpg')]; K=sorted(G)[::25]; X=[];Y=[]; g=T[T.frame.isin(K)].groupby('frame')
for k,d in g:
    im=cv2.imdecode(np.frombuffer(Z.read(G[k][0]),np.uint8),1)
    for r in d.itertuples():
        y=MAP[r.cls]
        if y<0 or y==NONE: continue
        X.append(C.patch(im,(r.x0+r.x1)/2,r.y1,640/568,640/896)[13:85,13:85,::-1]); Y.append(y)
X=np.stack(X);Y=np.array(Y); m=Plain(107); m.load_state_dict(torch.load('n26f.pt')); m.eval(); o=[]
with torch.no_grad():
    for i in range(0,len(X),256): o.append(m(torch.from_numpy(X[i:i+256].copy()).permute(0,3,1,2).float()/255).argmax(1).numpy())
print('картинок',len(g),'войск',len(Y),'верно %.3f'%(np.concatenate(o)==Y).mean(),'классов войск',len(set(Y)))
