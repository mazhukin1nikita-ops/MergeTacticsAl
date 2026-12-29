# Войска из боя 29.12 13:00: X8 — весь бой, H8 — номер кадра для честной проверки; новый класс 100 — berserker
from base import *; from truth8 import truth; from gen import NONE,IX
r=np.random.default_rng(9); C={}; X=[];Y=[];H=[]; IX=dict(IX,berserker=100,none=NONE)
for f,s,x,y,n,_ in truth():
    if f not in C: C[f]=phone('b8',f)
    for j in range(10): X.append(crop(C[f],x+(r.normal(0,.22) if j else 0),y+(r.normal(0,.25) if j else 0),r.uniform(.93,1.07) if j else 1.)); Y.append(IX[n]); H.append(f)
np.save('X8.npy',np.stack(X)); np.save('Y8.npy',np.array(Y)); np.save('H8.npy',np.array(H)); print(len(Y))
import cv2; k=[i for i in range(0,len(Y),10)][::7][:60]; W=np.vstack([np.hstack([X[j] for j in k[i*15:(i+1)*15]]) for i in range(4)]); cv2.imwrite('/tmp/x8.png',W[:,:,::-1])
