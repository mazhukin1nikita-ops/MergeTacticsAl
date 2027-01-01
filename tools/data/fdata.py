# кадры роликов для сети «где войско»: вид 368x489, рамки → клетки (x, y+0,65 — нижняя точка войска)
import json,csv,numpy as np,cv2,pyarrow.parquet as pq
from collections import defaultdict
R='/home/claude/w/cr/out/'; D='/home/claude/w/MergeTacticsAI/tools/data/'; CL=list(csv.DictReader(open(D+'classes.csv'))); SP=json.load(open(D+'split.json')); GX,GY,GW,GH=33.5,46.4,16.644,13.359
SX=GW/30.889*2; SY=GH/25*2; M=np.float32([[SX,0,GX-6*GW/30.889+.5*(SX-1)],[0,SY,GY-64*GH/25+.5*(SY-1)]])
def view(b): return cv2.warpAffine(cv2.cvtColor(cv2.imdecode(np.frombuffer(b,np.uint8),1),cv2.COLOR_BGR2RGB),M,(368,489),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
def cell(r): return ((r[0]+r[2])/2-6)/30.889,(r[3]-64)/25-.65
UN=np.array([c['kind'] in('unit','building') for c in CL])
def frames(part):
    """[(где лежит, [(x, y, номер класса, надёжно ли)])]"""
    want=set(v for v,s in SP.items() if part=='all' or s==part); F={}
    for k in(0,1):
        for v,n,o,l,h in json.load(open(R+'fr/idx_%d.json'%k))['frames']:
            if v in want: F[n]=(k,o,l,v)
    T=pq.read_table(R+'index.parquet',columns=['source','video','frame','cls','how','x0','y0','x1','y1'],filters=[('source','=','hf_tracks')]); c={k:T.column(k).to_numpy(zero_copy_only=False) for k in T.column_names}; m=np.isin(c['frame'],list(F)); B=defaultdict(list)
    for i in np.nonzero(m)[0]:
        x,y=cell((c['x0'][i],c['y0'][i],c['x1'][i],c['y1'][i])); B[c['frame'][i]].append((x,y,int(c['cls'][i]),c['how'][i] in('user','auto','trusted')))
    return [(F[f],B[f]) for f in F]
_f={}
def read(z):
    k,o,l,_=z
    if k not in _f: _f[k]=open(R+'fr/frames_%d.bin'%k,'rb')
    _f[k].seek(o); return _f[k].read(l)
