# Чужой набор SudhishNeel/clash-royale-detection (только для учёбы своей сети, картинки никуда не выкладываем): вырезки по рамкам ставим на фон арены в настоящем размере
import pyarrow.parquet as pq,io,csv,glob,os,re,numpy as np,cv2
from PIL import Image
from gen import IX,NONE
from collections import Counter
IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103,ronin=104,minion_giant=105,goblinstein=106); R='/home/claude/w/hfd/'
N=[]
for a,b in re.findall(r"^\s+'?(\d+)'?: (\S+)\s*$",open(R+'README.md',encoding='utf8').read(),re.M):
    if int(a)!=len(N): break
    N.append(b.strip("'"))
SP={'mini-pekka':'minipekka','goblin-brawler':'brawler','elixir-golem-big':'elixir_golem_large','elixir-golem-mid':'elixir_golem_medium','elixir-golem-small':'elixir_golem_small','phoenix-big':'phoenix_large','x-bow':'x_bow','skeleton-army':None,'barbarian-barrel':None,'hog':None,'dirt':None,'bomb':None,'giant-snowball':None}
NO={'drop','poison','graveyard','earthquake','rage','arrows','the-log','goblin-curse','freeze','tornado','clone','void','king-tower','queen-tower','dagger-duchess-tower','cannoneer-tower','clock','elixir','royal-chef'}
def cls(l):
    if l in NO: return NONE
    b=re.sub(r'-(evolution|hero)$','',l); b=SP.get(b,b.replace('-','_')); return IX.get(b,-1) if b else -1
B={}
for f in glob.glob('/home/claude/w/cr/raw/track_grades/*/grades.csv'):
    v=f.split('/')[-2]
    for r in csv.DictReader(open(f,encoding='utf8')):
        if r['is_best']=='1': B[v,int(r['track_id'])]=tuple(float(r[k]) for k in('x0','y0','x1','y1'))
BG=[np.load(f)[:, :, :3] for f in sorted(glob.glob('/home/claude/w/tw/bg/*.npy'))]; print('фонов',len(BG),BG[0].shape)
P=pq.ParquetFile('/home/claude/w/cr/raw/crops.parquet'); lab=np.load(R+'meta.npz')['L']; C=Counter(lab.tolist()); print('без нашего класса',sorted((l,n) for l,n in C.items() if cls(l)<0)); g=np.random.default_rng(25)
ec=np.array([2.5,1,1,1]); X=[];Y=[];V=[];J=[];LB=[]; vid=sorted(set(np.load(R+'meta.npz')['V'].tolist())); vi={v:i for i,v in enumerate(vid)}
for b in P.iter_batches(500,columns=['image','label','video_id','track_id']):
    for q in b.to_pylist():
        if os.path.exists('/home/claude/w/cr/raw/bundles/%s.tar'%q['video_id']): continue
        l=N[q['label']]; k=cls(l)
        if k<0: continue
        n=C[l]; reps=3 if n<100 else 2 if n<250 else 1
        if n>600 and g.random()>600/n: continue
        im=np.asarray(Image.open(io.BytesIO(q['image']['bytes'])).convert('RGB')); m=im.astype(int).sum(2)>24; c=np.nonzero(m.mean(0)>.3)[0]; r=np.nonzero(m.mean(1)>.3)[0]
        if len(c)<8 or len(r)<8: continue
        im=im[r[0]:r[-1]+1,c[0]:c[-1]+1]; x0,y0,x1,y1=B[q['video_id'],q['track_id']]; w,h=x1-x0,y1-y0
        if w<8 or h<8 or w>240 or h>240: continue
        for j in range(reps):
            z=1. if j==0 else g.uniform(.94,1.06); W,H=max(8,round(w*z)),max(8,round(h*z)); s=cv2.resize(im,(W,H),interpolation=cv2.INTER_AREA if W<im.shape[1] else cv2.INTER_LINEAR); bg=BG[g.integers(len(BG))]
            cx=110/2+(g.normal(0,5) if j else 0); by=110/2+42.25+(g.normal(0,5) if j else 0); a=int(g.integers(20,568-130)); e=int(g.integers(120,896-240)); o=bg[e:e+110,a:a+110].astype(np.float32).copy(); X0=int(round(cx-W/2)); Y0=int(round(by-H))
            al=np.zeros((H,W),np.float32); al[2:-2,2:-2]=1; al=cv2.GaussianBlur(al,(0,0),1.5)[...,None]; u0,v0=max(0,X0),max(0,Y0); u1,v1=min(110,X0+W),min(110,Y0+H)
            if u1-u0<8 or v1-v0<8: continue
            p=(slice(v0-Y0,v1-Y0),slice(u0-X0,u1-X0)); o[v0:v1,u0:u1]=o[v0:v1,u0:u1]*(1-al[p])+s[p]*al[p]; X.append(cv2.resize(o,(72,72),interpolation=cv2.INTER_AREA).astype(np.uint8)); Y.append(k); V.append(vi[q['video_id']]); J.append(j); LB.append(N.index(l))
np.save('X26.npy',np.stack(X)); np.savez('M26.npz',Y=np.array(Y),V=np.array(V),J=np.array(J),L=np.array(LB),names=np.array(N)); print(len(Y),'классов',len(set(Y)))
s=[int(i) for l in ('x-bow','valkyrie-hero','berserker-hero','magic-archer-hero','goblin','skeleton-evolution','golem','drop') for i in g.choice(np.nonzero(np.array(LB)==N.index(l))[0],16)]; cv2.imwrite('/tmp/hf2.png',np.vstack([np.hstack([cv2.resize(X[i],(100,100))[:,:,::-1] for i in s[r:r+16]]) for r in range(0,len(s),16)]))
