# Войска из боя 29.12 18:58 и ложные отметки телефона (лужи эликсира, облики башен, буквы): X9, Y9, H9
import json; from base import *; from truth9 import truth; from gen import NONE,IX
r=np.random.default_rng(10); C={}; X=[];Y=[];H=[]; IX=dict(IX,berserker=100,barbarian_king=101,none=NONE)
E=json.load(open('ex9.json')); M={}
def a(n,*t):
    for k in t:
        for i in (range(k[0],k[1]+1) if isinstance(k,tuple) else (k,)): M[i]=n
a('none',(10,20),(27,34),(37,43),(45,49),(53,57),(60,73),(75,81),(84,90),(93,100),(103,110),113,(115,129),(131,133),(137,147),152,(155,160),164,(168,183),185,186,193,(198,200),203,209,211,213,214,219,221,222,230,231,277,281,(286,288),295,299,300,(303,305))
a('hog_rider',1,7,8); a('ice_golem',22,24,25,26); a('ice_spirit',50,51,52); a('musketeer',101,130); a('spear_goblin',114,207,210,212,216,217,218,220,228,298); a('tombstone',136,233,234,(256,261),263,314,315)
a('skeleton',162,163,165,166,167,187,269,271,272,274,276,285,289,290,292,293,294,301,302,306,309,311); a('giant_skeleton',204,205,(251,255),262,265,(282,284)); a('dart_goblin',215); a('barbarian_king',225,243,(246,249),267,296); a('baby_dragon',226,227,229,232,(235,240))
L=[(f,x,y,n) for f,s,x,y,n,_ in truth()]+[(E[i][2],E[i][3],E[i][4],n) for i,n in M.items()]
for f,x,y,n in L:
    if f not in C: C[f]=phone('b9',f)
    for j in range(10): X.append(crop(C[f],x+(r.normal(0,.22) if j else 0),y+(r.normal(0,.25) if j else 0),r.uniform(.93,1.07) if j else 1.)); Y.append(IX[n]); H.append(f)
np.save('X9.npy',np.stack(X)); np.save('Y9.npy',np.array(Y)); np.save('H9.npy',np.array(H)); from collections import Counter; print(len(Y),Counter(n for *_,n in L))
import cv2; k=list(range(0,len(Y),10))[::9][:90]; W=np.vstack([np.hstack([X[j] for j in k[i*18:(i+1)*18]]) for i in range(len(k)//18)]); cv2.imwrite('/tmp/x9.png',W[:,:,::-1])
