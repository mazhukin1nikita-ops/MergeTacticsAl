import json; from base import *; from truth15 import truth; from gen import NONE,IX
r=np.random.default_rng(15); C={}; X=[];Y=[];H=[]; IX=dict(IX,berserker=100,barbarian_king=101,none=NONE)
for f,s,x,y,n,_ in truth():
    if f not in C: C[f]=phone('b15',f)
    for j in range(10): X.append(crop(C[f],x+(r.normal(0,.22) if j else 0),y+(r.normal(0,.25) if j else 0),r.uniform(.93,1.07) if j else 1.)); Y.append(IX[n]); H.append(f)
np.save('X15.npy',np.stack(X)); np.save('Y15.npy',np.array(Y)); np.save('H15.npy',np.array(H)); from collections import Counter; print(len(Y),Counter(n for *_,n,_ in truth()))
