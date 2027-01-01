"""Деление по роликам (все матчи ролика вместе) и отчёт по классам. split.py index.parquet папка_выхода
Метка «матч» в наборе часто одна на весь ролик, поэтому делим роликами: ни один матч не попадёт в две части.
Нарисованные кадры получают часть ролика, с которого взят фон, но вырезки войск на них могут быть из любого ролика: для честной проверки их не берём."""
import sys,os,csv,json,numpy as np,pyarrow.parquet as pq
from collections import Counter,defaultdict
HERE=os.path.dirname(os.path.abspath(__file__)); CL=list(csv.DictReader(open(HERE+'/classes.csv',encoding='utf8'))); I,O=sys.argv[1:3]; GOOD=('user','auto','trusted')
T=pq.read_table(I,columns=['source','kind','video','match','frame','track','cls','how','best']); C={c:T.column(c).to_numpy(zero_copy_only=False) for c in T.column_names}
k=C['best']&(C['kind']=='real')&np.isin(C['how'],GOOD); V,vi=np.unique(C['video'][k],return_inverse=True); N=np.zeros((len(V),len(CL)),int); np.add.at(N,(vi,C['cls'][k]),1); r=np.random.default_rng(57); tot=N.sum(0); nv=(N>0).sum(0); need=np.nonzero((tot>0)&(nv>=3)&np.array([c['kind'] in('unit','building','spell') for c in CL]))[0]; size=N.sum(1)
best=(-1e9,None)
for _ in range(60000):
    p=r.permutation(len(V)); a=int(r.integers(13,18)); b=int(r.integers(13,18)); te,va=p[:a],p[a:a+b]; tr=p[a+b:]; ft,fv=size[te].sum()/size.sum(),size[va].sum()/size.sum()
    if not(.12<ft<.18 and .12<fv<.18): continue
    t,q,z=N[te].sum(0)[need],N[va].sum(0)[need],N[tr].sum(0)[need]; s=(t>0).sum()+(q>0).sum()+3*(z>0).sum()+.5*((t>=5).sum()+(q>=5).sum())-2*(z<.5*tot[need]).sum()
    if s>best[0]: best=(s,(tr,va,te))
S={}; [S.update({str(V[i]):n for i in j}) for n,j in zip(('train','val','test'),best[1])]; json.dump(S,open(O+'/split.json','w'),indent=0,sort_keys=True); json.dump(S,open(HERE+'/split.json','w'),indent=0,sort_keys=True)
sp=np.array([S.get(v,'') for v in C['video']]); m=defaultdict(set); [m[s].add(x) for s,x in zip(sp[C['kind']=='real'],C['match'][C['kind']=='real'])]; assert not (m['train']&m['val'] or m['train']&m['test'] or m['val']&m['test'])
print({s:(sum(v==s for v in S.values()),'роликов',len(m[s]),'матчей',int((k&(sp==s)).sum()),'дорожек') for s in('train','val','test')},'карт из',len(need),'есть в test',int((N[best[1][2]].sum(0)[need]>0).sum()),'в val',int((N[best[1][1]].sum(0)[need]>0).sum()))
sy=C['kind']=='synthetic'; bad=sy&(C['source']=='hf_synth_archive'); w=csv.writer(open(O+'/classes_report.csv','w',newline='',encoding='utf8')); w.writerow('id class base form kind app_unit real_tracks real_user real_auto real_trusted real_videos real_frames train val test real_boxes_detector synth_frames synth_boxes archive_boxes'.split()); rows=[]
fc={}
for nm,mask in (('real',(C['kind']=='real')&np.isin(C['how'],GOOD)),('syn',sy&~bad)):
    q=np.nonzero(mask)[0]; key=np.unique(np.char.add(np.char.add(C['cls'][q].astype(str),'|'),C['frame'][q].astype(str))); fc[nm]=Counter(int(x.split('|',1)[0]) for x in key)
for i,c in enumerate(CL):
    z=k&(C['cls']==i); h=Counter(C['how'][z]); s=Counter(sp[z]); rows.append([c['id'],c['name'],c['base'],c['form'],c['kind'],c['unit'],int(z.sum()),h['user'],h['auto'],h['trusted'],int(nv[i]),fc['real'][i],s['train'],s['val'],s['test'],int(((C['source']=='hf_video_labels')&(C['cls']==i)).sum()),fc['syn'][i],int((sy&~bad&(C['cls']==i)).sum()),int((bad&(C['cls']==i)).sum())])
w.writerows(rows); u=[x for x in rows if x[4] in('unit','building')]; print('классов войск',len(u),'без реальных',[x[1] for x in u if x[6]==0]); print('меньше 20 реальных',[(x[1],x[6]) for x in u if 0<x[6]<20]); print('по виду',{f:sum(x[6] for x in u if x[3]==f) for f in('base','evo','hero')})
