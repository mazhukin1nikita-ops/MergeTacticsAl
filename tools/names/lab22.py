import re,numpy as np; from base import *; from gen import NONE,IX
RU={'Принцесса':'princess','Адская башня':'inferno_tower','Рыцарь':'knight','Гоблины':'goblin','Гоблины-копейщики':'spear_goblin','Ледяной дух':'ice_spirit'}
from collections import Counter
O=[];al=Counter()
for l in open('/home/claude/w/b25/battle.txt'):
    m=re.search(r' f(\d+) \| ВИЖУ .*?"units":\[(.*?)\],"ghost"',l)
    if m:
        for x,y,n in re.findall(r'\[1,([\d.]+),([\d.]+),"(.*?)"\]',m[2]):
            al[n]+=1
            if n in RU: O.append((int(m[1]),float(x),float(y),RU[n]))
print(al); g=np.random.default_rng(22); C={};X=[];Y=[]
for f,x,y,n in O:
    if f not in C: C.clear(); C[f]=phone('b25',f)
    for j in range(4): X.append(crop(C[f],x+(g.normal(0,.2) if j else 0),y+(g.normal(0,.22) if j else 0),g.uniform(.94,1.06) if j else 1.)); Y.append(IX[n])
np.save('X22.npy',np.stack(X)); np.save('Y22.npy',np.array(Y)); print(len(Y),Counter(o[3] for o in O))
import cv2; r=[X[i*4][:,:,::-1] for i in range(len(O))]
while len(r)%24: r.append(np.zeros((72,72,3),np.uint8))
cv2.imwrite('/tmp/b25u.png',np.vstack([np.hstack(r[i:i+24]) for i in range(0,len(r),24)]))
print([(i,o[3][:4]) for i,o in enumerate(O)][::24])
