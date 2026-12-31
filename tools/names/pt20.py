# вырезки войск из подписанных розыгрышей (часы уже погасли) → X20p.npy
import sys; sys.path.insert(0,'/home/claude/w/tw'); import numpy as np,cv2; from data import load; from gen import IX
IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103); CU={l.split()[0]:(l.split()[1],int(l.split()[2])) for l in open('cu.txt')}
X,Y,S,P,T,B,C=load(); r=np.random.default_rng(5); O=[];L=[];H=[]
for i in range(len(X)):
    if not 1.0<=T[i]<=2.35 or Y[i] not in CU: continue
    u,n=CU[Y[i]]
    if n>2 or u not in IX: continue
    d=0.
    for j in range(2):
        w=70.2*(r.uniform(.94,1.06) if j else 1); cx=64+(r.normal(0,4) if j else 0); cy=60.6+(r.normal(0,4) if j else 0); M=np.float32([[72/w,0,36-cx*72/w],[0,72/w,36-cy*72/w]]); O.append(cv2.warpAffine(X[i],M,(72,72),flags=cv2.INTER_LINEAR)[:,:,::-1]); L.append(IX[u]); H.append(B[i][0])
np.save('X20p.npy',np.stack(O)); np.save('Y20p.npy',np.array(L)); np.save('H20p.npy',np.array(H)); from collections import Counter; inv={v:k for k,v in IX.items()}; print(len(L),len(set(L)),[(inv[k],v) for k,v in Counter(L).most_common()])
