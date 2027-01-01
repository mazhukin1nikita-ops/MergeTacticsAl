"""Дубликаты: одинаковые файлы, почти одинаковые кадры и вырезки, один матч в двух роликах. dups.py папка_набора папка_кадров выход.json"""
import sys,json,glob,hashlib,io,numpy as np,pyarrow.parquet as pq
from collections import defaultdict,Counter
R,F,O=sys.argv[1:4]; res={}
pc=np.array([bin(i).count('1') for i in range(65536)],np.uint8)
def ham(a,b): x=a^b; return pc[x&65535]+pc[(x>>16)&65535]+pc[(x>>32)&65535]+pc[(x>>48)&65535]
# 1. вырезки: точные копии внутри и между частями
H=defaultdict(list)
for name,p in (('crops',R+'/crops.parquet'),('crops_predicted',R+'/crops_predicted/train-00000-of-00001.parquet')):
    for b in pq.ParquetFile(p).iter_batches(2000,columns=['image','video_id','track_id']):
        for q in b.to_pylist(): H[hashlib.sha1(q['image']['bytes']).digest()].append((name,q['video_id'],q['track_id']))
d=[v for v in H.values() if len(v)>1]; same=sum(len({(a[1],a[2]) for a in v})==1 for v in d); res['вырезки']=dict(всего=sum(map(len,H.values())),разных=len(H),повторов=sum(len(v)-1 for v in d),та_же_дорожка_в_двух_частях=same,разные_дорожки=len(d)-same)
# 2. кадры: грубый отпечаток ловит и одинаковую арену, поэтому каждую пару сверяем по точкам (кадр 71x112, все войска видны)
import cv2
fr=[];G=[]
for p in sorted(glob.glob(F+'/idx_*.json')):
    k=p.rsplit('_',1)[1][:-5]; f=open(F+'/frames_%s.bin'%k,'rb')
    for v,n,o,l,h in json.load(open(p))['frames']: f.seek(o); g=cv2.imdecode(np.frombuffer(f.read(l),np.uint8),0); fr.append((v,n,h)); G.append(cv2.resize(g,(71,112),interpolation=cv2.INTER_AREA))
G=np.stack(G).astype(np.int16); h=np.array([x[2] for x in fr],np.uint64).astype(np.int64); u=np.unique([x[0] for x in fr],return_inverse=True)[1]; near=set(); cross=Counter(); drop=set(); D=[]
def far(i,j): d=np.abs(G[i]-G[j]); return d.mean(),(d>24).mean()
for i in range(len(h)):
    j=ham(h[i],h[i+1:]); k=np.nonzero(j<=3)[0]+i+1
    for q in k[:200]:
        m,e=far(i,q)
        if m<2.2 and e<.004:
            if u[q]==u[i]: near.add(int(q))
            else: cross[(fr[i][0],fr[q][0])]+=1; D.append((fr[i][0],fr[i][1],fr[q][0],fr[q][1])); drop.add(int(q))
res['кадры']=dict(всего=len(fr),почти_повтор_в_том_же_ролике=len(near),один_и_тот_же_кадр_в_двух_роликах=len(drop),пары_роликов=[(a,b,n) for (a,b),n in cross.most_common(12)]); res['пары']=D[:3000]; res['лишние_кадры']=[fr[i][:2] for i in sorted(near|drop)]
json.dump(res,open(O,'w'),ensure_ascii=False,indent=1); res.pop('пары');res.pop('лишние_кадры'); print(json.dumps(res,ensure_ascii=False,indent=1))
