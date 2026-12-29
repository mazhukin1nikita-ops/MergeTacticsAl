from base import *; import torch; from truth7 import truth; from collections import defaultdict,Counter
def crops():
    t=truth(); X=[];L=[]; C={}
    for f,s,x,y,n,old in t:
        if f not in C: C[f]=phone('b7',f)
        px=7.4628+x*29.1708; py=141+y*23.4134; xx=(px-PH[0])/PH[2]; yy=(py-PH[1])/PH[3]; X.append(crop(C[f],xx,yy)); L.append((n,s,f,old))
    return np.stack(X),L
