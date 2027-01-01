import numpy as np,re,cv2,torch; from base import *; from bench_m import *; from gen import NONE,IX
from collections import Counter
IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103); U=[l.split() for l in open('/home/claude/w/yt/w/o6.txt') if l[0]=='U']; b=np.fromfile('/home/claude/w/yt/w/o6.bin',np.uint8).reshape(-1,72,72,3)
T={}
for l in open('/home/claude/w/b26/battle.txt',encoding='utf8'):
    m=re.match(r'\[(\d+):(\d+):([\d.]+)\] f(\d+) \| ВИЖУ',l)
    if m: T.setdefault(int(m[4]),int(m[1])*3600+int(m[2])*60+float(m[3]))
t0=min(T.values()); D='x_bow knight tesla archer electro_spirit skeleton'.split()
BL=[('x_bow',3,3.6,13.5,34),('x_bow',96.5,14.5,13.5,31),('x_bow',130.5,1.6,20.3,40),('x_bow',157,6.5,20.3,20),('tesla',26,8,11,30),('tesla',57,8,11,31),('tesla',101.5,12,15,30),('tesla',134.5,4.1,21,30),('tesla',159,9,21,20)]
m=Plain(104); m.load_state_dict(torch.load('n21f.pt')); m.eval(); o=[]
with torch.no_grad():
    for i in range(0,len(b),256): o.append(torch.log_softmax(m(torch.from_numpy(b[i:i+256].copy()).permute(0,3,1,2).float()/255),1))
p=torch.cat(o).numpy(); O=[]
for i,z in enumerate(U):
    f=int(z[2]);x,y=float(z[4]),float(z[5])
    if z[3]!='1' or y<2 or f not in T or f>158: continue
    t=T[f]-t0; n=next((n for n,a,bx,by,d in BL if a+.6<=t<=a+d and abs(x-bx)<1. and abs(y-by)<1.4),None)
    if n is None:
        c=[IX[k] for k in D if k!='x_bow']+[NONE]; j=max(c,key=lambda q:p[i,q]); 
        if p[i].argmax()!=j or p[i,j]<np.log(.5): continue
        n={IX[k]:k for k in D}.get(j,'none')
    O.append((f,x,y,n,i))
print(len(O),Counter(o[3] for o in O)); g=np.random.default_rng(23); X=[];Y=[];F=[];J=[];C={}
for f,x,y,n,i in O:
    if f not in C: C.clear(); C[f]=phone('b26',f)
    for j in range(5): X.append(crop(C[f],x+(g.normal(0,.2) if j else 0),y+(g.normal(0,.22) if j else 0),g.uniform(.94,1.06) if j else 1.)); Y.append(NONE if n=='none' else IX[n]); F.append(f); J.append(j)
np.save('X23.npy',np.stack(X)); np.save('Y23.npy',np.array(Y)); np.save('F23.npy',np.array(F)); np.save('J23.npy',np.array(J))
s=[k*5 for k,q in enumerate(O) if q[3] in('x_bow','tesla')]; r=[]
for k in s: c=X[k][:,:,::-1].copy(); cv2.putText(c,O[k//5][3][:2]+str(O[k//5][0]),(1,10),0,.35,(0,255,255),1); r.append(c)
while len(r)%24: r.append(np.zeros((72,72,3),np.uint8))
cv2.imwrite('/tmp/x23.png',np.vstack([np.hstack(r[i:i+24]) for i in range(0,len(r),24)]))
