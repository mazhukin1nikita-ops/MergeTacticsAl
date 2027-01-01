"""Проверка разметки: рамки, двойные рамки, спор двух разметок на одних кадрах. quality.py index.parquet"""
import sys,csv,os,numpy as np,pyarrow.parquet as pq
from collections import Counter,defaultdict
CL=list(csv.DictReader(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'classes.csv'),encoding='utf8'))); BASE=[c['base'] for c in CL]; NM=[c['name'] for c in CL]
T=pq.read_table(sys.argv[1]); C={c:T.column(c).to_numpy(zero_copy_only=False) for c in T.column_names}; n=len(C['cls']); x0,y0,x1,y1=(C[k] for k in('x0','y0','x1','y1')); w,h=x1-x0,y1-y0
print('строк',n)
for s in sorted(set(C['source'])):
    k=C['source']==s; b=dict(перевёрнутых=(w<=0)|(h<=0),за_краем=(x0<-6)|(y0<-6)|(x1>574)|(y1>902),мельче_8=(w<8)|(h<8),крупнее_260=(w>260)|(h>260)); print('%-18s %8d  '%(s,k.sum()),{a:int((v&k).sum()) for a,v in b.items()})
def iou(a,b): X=np.maximum(0,np.minimum(a[:,None,2],b[None,:,2])-np.maximum(a[:,None,0],b[None,:,0])); Y=np.maximum(0,np.minimum(a[:,None,3],b[None,:,3])-np.maximum(a[:,None,1],b[None,:,1])); I=X*Y; A=lambda q:(q[:,2]-q[:,0])*(q[:,3]-q[:,1]); return I/np.maximum(1e-6,A(a)[:,None]+A(b)[None]-I)
B=np.c_[x0,y0,x1,y1]
# двойные рамки одного войска
for s in ('hf_tracks','hf_synth'):
    k=np.nonzero(C['source']==s)[0]; g=defaultdict(list)
    for i in k: g[C['frame'][i]].append(i)
    d=e=0; keys=list(g)[::max(1,len(g)//20000)]; m=0
    for f in keys:
        i=np.array(g[f]); m+=len(i); I=np.triu(iou(B[i],B[i]),1); a,b=np.nonzero(I>.8); d+=len(a); e+=sum(BASE[C['cls'][i[p]]]!=BASE[C['cls'][i[q]]] for p,q in zip(a,b))
    print(s,'кадров проверено',len(keys),'войск',m,'двойных рамок (IoU>0,8)',d,'из них с разными именами',e)
# две независимые разметки одних и тех же кадров
a=np.nonzero(C['source']=='hf_video_labels')[0]; fr=set(C['frame'][a]); g=defaultdict(list); u=defaultdict(list)
for i in a: g[C['frame'][i]].append(i)
for i in np.nonzero(np.isin(C['source'],['hf_tracks','hf_grades']))[0]:
    if C['frame'][i] in fr: u[C['frame'][i]].append(i)
res=defaultdict(Counter); conf=Counter()
for f,i in g.items():
    if f not in u: continue
    i=np.array(i); j=np.array(u[f]); I=iou(B[j],B[i])
    for p,q in enumerate(j):
        r=I[p].argmax()
        if I[p,r]<.6: res[C['how'][q]]['нет пары']+=1; continue
        A,D=C['cls'][q],C['cls'][i[r]]; k='совпало' if A==D else 'та же карта, другой вид' if BASE[A]==BASE[D] else 'спор'; res[C['how'][q]][k]+=1
        if k=='спор' and C['how'][q] in('user','auto','trusted'): conf[NM[A]+' / '+NM[D]]+=1
print('кадровая разметка против дорожек:'); [print('  ',k,dict(v),'совпало %.1f %%'%(100*(v['совпало']+v['та же карта, другой вид'])/max(1,sum(v.values())-v['нет пары']))) for k,v in res.items()]; print('  частые споры',conf.most_common(12))
# дорожка, имя которой дала копия, против ответа автора — в одном ролике одно войско не бывает двумя картами
k=C['best']&(C['kind']=='real'); print('дорожек с именем:',Counter(C['how'][k]))
