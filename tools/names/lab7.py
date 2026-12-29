# Войска из боя 28.12 22:53 в обучение: первая половина (для честной проверки на второй) и весь бой (для выпуска)
from base import *; from truth7 import truth; from gen import NONE,IX
r=np.random.default_rng(9); C={}
for tag,lim in (('3',75),('4',999)):
    X=[];Y=[]
    for f,s,x,y,n,_ in truth():
        if f>lim: continue
        if f not in C: C[f]=phone('b7',f)
        px=7.4628+x*29.1708; py=141+y*23.4134; xx=(px-PH[0])/PH[2]; yy=(py-PH[1])/PH[3]
        for _ in range(10): X.append(crop(C[f],xx+r.normal(0,.22),yy+r.normal(0,.25),r.uniform(.93,1.07))); Y.append(NONE if n=='none' else IX[n])
    np.save('X%s.npy'%tag,np.stack(X)); np.save('Y%s.npy'%tag,np.array(Y)); print(tag,len(Y))
