"""Общий индекс разметки: одна строка — одно войско на одном кадре. index.py папка_набора выход.parquet
Реальные и нарисованные кадры помечены (kind), исходный номер класса, рамка в точках кадра 568x896, ролик, матч, кадр и дорожка сохранены.
Имя берём по надёжности: автор руками → копия его ответа на почти такую же дорожку → проверенное имя набора → догадка детектора."""
import sys,os,csv,json,glob,re,tarfile,numpy as np,pyarrow as pa,pyarrow.parquet as pq
from collections import Counter,defaultdict
HERE=os.path.dirname(os.path.abspath(__file__)); W,H=568,896
CL=list(csv.DictReader(open(os.path.join(HERE,'classes.csv'),encoding='utf8'))); ID={c['name']:int(c['id']) for c in CL}
COLS=dict(source=str,kind=str,video=str,match=str,frame=str,t=float,track=int,cls=int,how=str,best=bool,x0=float,y0=float,x1=float,y1=float)
class Out:
    def __init__(s,p): s.p=p; s.w=None; s.b=defaultdict(list); s.n=0
    def add(s,**k):
        for c in COLS: s.b[c].append(k[c])
        s.n+=1
        if len(s.b['cls'])>=200000: s.flush()
    def flush(s):
        if not s.b['cls']: return
        ty={str:pa.string(),float:pa.float32(),int:pa.int32(),bool:pa.bool_()}; t=pa.table({c:pa.array(s.b[c],ty[v]) for c,v in COLS.items()})
        if s.w is None: s.w=pq.ParquetWriter(s.p,t.schema,compression='zstd')
        s.w.write_table(t); s.b.clear()
    def close(s): s.flush(); s.w.close()
def js(p): return json.load(open(p,encoding='utf8')) if os.path.exists(p) else {}
def sec(f):
    try: return float(f.rsplit('_',1)[1])
    except Exception: return -1.
def main(R,O):
    o=Out(O); st=Counter(); bad=Counter()
    # 1. дорожки с YouTube: все рамки всех кадров
    vids=sorted({os.path.basename(p)[:-4] for p in glob.glob(R+'/bundles/*.tar')}|set(os.listdir(R+'/track_grades')))
    for v in vids:
        G=R+'/track_grades/%s/grades.csv'%v; user=js(R+'/track_labels/%s/names_user.json'%v); auto={k:(x['label'] if isinstance(x,dict) else x) for k,x in js(R+'/track_labels/%s/auto_user.json'%v).items()}; tru=js(R+'/track_labels/%s/trusted.json'%v); rej=js(R+'/track_labels/%s/yn_rejects.json'%v); gr={}
        if os.path.exists(G):
            for r in csv.DictReader(open(G,encoding='utf8')): gr[r['track_id']]=(r['label'],r['source'])
        def name(k,guess):
            if k in gr: return gr[k]
            if k in user: return user[k],'user'
            if k in auto: return auto[k],'auto'
            if k in tru: return tru[k],'trusted'
            return guess,'guess'
        b=R+'/bundles/%s.tar'%v
        if os.path.exists(b):
            T=tarfile.open(b); tr=json.load(T.extractfile(v+'/tracks.json'))['tracks']
            for x in tr:
                k=str(x['id']); n,how=name(k,x['guess'])
                if how=='guess' and k in rej: how='rejected'
                if n not in ID: bad[n]+=1; continue
                for i,q in enumerate(x['boxes']):
                    p=q['path'].split('/'); f=p[-2]+'_'+p[-1].rsplit('.',1)[0]; o.add(source='hf_tracks',kind='real',video=v,match=p[-2],frame=f,t=sec(f),track=x['id'],cls=ID[n],how=how,best=i==x['best'],**dict(zip(('x0','y0','x1','y1'),map(float,q['xyxy']))))
                st['дорожек '+how]+=1
        elif os.path.exists(G):
            for r in csv.DictReader(open(G,encoding='utf8')):
                if r['label'] not in ID: bad[r['label']]+=1; continue
                f=r['frame']; o.add(source='hf_grades',kind='real',video=v,match=f.rsplit('_',1)[0],frame=f,t=sec(f),track=int(r['track_id']),cls=ID[r['label']],how=r['source'],best=r['is_best']=='1',x0=float(r['x0']),y0=float(r['y0']),x1=float(r['x1']),y1=float(r['y1']))
            st['роликов без пакета']+=1
    # 2. кадровая разметка шести роликов
    for p in glob.glob(R+'/video_labels/*/*.txt'):
        v=p.split('/')[-2]; f=os.path.basename(p)[:-4]
        for l in open(p):
            z=l.split()
            if len(z)!=5: bad['строка '+p]+=1; continue
            c,x,y,w,h=int(z[0]),*map(float,z[1:]); o.add(source='hf_video_labels',kind='real',video=v,match=f.rsplit('_',1)[0],frame=f,t=sec(f),track=-1,cls=c,how='detector',best=False,x0=(x-w/2)*W,y0=(y-h/2)*H,x1=(x+w/2)*W,y1=(y+h/2)*H)
    # 3. нарисованные кадры: картинка лежит в файле shard, строка row
    for p in sorted(glob.glob(R+'/synth_ann/*.parquet')):
        a='archive__' in p
        for t in pq.ParquetFile(p).iter_batches(2000):
            for q in t.to_pylist():
                v=q.get('backdrop_video') or '?'
                for bb,c in zip(q['objects']['bbox'],q['objects']['category']): o.add(source='hf_synth_archive' if a else 'hf_synth',kind='synthetic',video=v,match='',frame='%s#%d'%(q['shard'],q['row']),t=-1.,track=-1,cls=ID[c] if isinstance(c,str) else int(c),how='pasted',best=False,x0=bb[0],y0=bb[1],x1=bb[2],y1=bb[3])
    o.close(); print('строк',o.n,dict(st),'не разобрано',dict(bad.most_common(8)))
if __name__=='__main__': main(sys.argv[1].rstrip('/'),sys.argv[2])
