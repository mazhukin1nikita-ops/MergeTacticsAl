import sys,re,json,glob,random,ast,numpy as np,cv2,onnxruntime as ort,time
N='/home/claude/pbatch/nov/clashroyalebuildabot/'; D='/home/claude/wty-yy/crd/images/part2/'
src=open(N+'detectors/unit_detector.py').read(); U=[u.lower() for u in re.findall(r'Units\.(\w+),',src[src.index('DETECTOR_UNITS = ['):src.index('class UnitDetector')])]
o=ort.SessionOptions(); o.intra_op_num_threads=2
S=ort.InferenceSession(N+'models/units_tiles.onnx',o,providers=['CPUExecutionProvider'])
AL={'elixir_golem_big':'elixir_golem_large','elixir_golem_mid':'elixir_golem_medium','goblin_brawler':'brawler','mini_pekka':'minipekka','phoenix_big':'phoenix_large','royal_guardian':'royal_guardian','hog':'hog'}
def norm(l):
    n=l.replace('-','_').replace('_evolution',''); return AL.get(n,n)
SKIP=set()
def labels(j):
    d=json.load(open(j)); r=[]
    for s in d['shapes']:
        m=re.match(r'([a-z\-]+?)(\d)?(_.*)?$',s['label']); 
        if not m: continue
        n=norm(m.group(1)); 
        if n not in U or n in('bomb',): SKIP.add(n); continue
        p=np.array(s['points']); r.append((n,int((m.group(2) or '0')[0]),p[:,0].min(),p[:,1].min(),p[:,0].max(),p[:,1].max()))
    return r
# сетка в кадре датасета (568x896) и в модели (368x652)
G=(6.,64.,562.,864.); M=(33.5,79.4,333.1,506.9); TOP=33
def warp(im,dx=0,dy=0,sx=1,sy=1,border=cv2.BORDER_REPLICATE,G=G):
    ax=(M[2]-M[0])/(G[2]-G[0])*sx; ay=(M[3]-M[1])/(G[3]-G[1])*sy; cx=(M[0]+M[2])/2; cy=(M[1]+M[3])/2
    A=np.float32([[ax,0,cx-ax*(G[0]+G[2])/2+dx],[0,ay,cy-ay*(G[1]+G[3])/2-TOP+dy]])
    return cv2.warpAffine(im,A,(368,489),flags=cv2.INTER_AREA if ax<.6 else cv2.INTER_LINEAR,borderMode=border)
def run(v): return S.run(None,{'images':v[None]})[0][0]
def decode(p,peak=.4,mn=.7):
    q=np.pad(p,((0,0),(1,1),(1,1)),constant_values=-1); mx=np.max([q[:,1+a:33+a,1+b:19+b] for a in(-1,0,1) for b in(-1,0,1)],0)
    k=((p>=mx)&(p>=peak))|(p>=mn); return [(U[c//2],1-c%2 if 0 else c%2,x+.5,y+.5,float(p[c,y,x])) for c,y,x in zip(*np.nonzero(k))]
def frames(n,seed=1,pat='*'):
    f=sorted(glob.glob(D+pat+'/*/*.json')); random.Random(seed).shuffle(f); return f[:n]
def load(j): return cv2.cvtColor(cv2.imread(j[:-4]+'jpg'),cv2.COLOR_BGR2RGB)
def tile(l):
    cw=(G[2]-G[0])/18; ch=(G[3]-G[1])/32; return ((l[2]+l[4])/2-G[0])/cw,(l[5]-G[1])/ch
def match(det,lab,R=2.0,name=True):
    c=[]
    for i,d in enumerate(det):
        for k,l in enumerate(lab):
            if d[1]!=l[1] or (name and d[0]!=l[0]): continue
            tx,ty=tile(l); dd=((d[2]-tx)**2+(d[3]-ty)**2)**.5
            if dd<=R: c.append((dd,i,k))
    c.sort(); a=set();b=set();e=[]
    for dd,i,k in c:
        if i in a or k in b: continue
        a.add(i);b.add(k);e.append((i,k))
    return e
