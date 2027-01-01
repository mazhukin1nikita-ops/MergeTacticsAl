import numpy as np,re,json,cv2,sys; from base import phone,crop; from gen import NONE,IX; from collections import Counter
RU={'Скелеты':'skeleton','Мушкетёр':'musketeer','Рыцарь':'knight','Всадник на кабане':'hog_rider','Ледяной голем':'ice_golem','Ледяной дух':'ice_spirit','Огненная лучница':'firecracker','Мегарыцарь':'mega_knight','Мини П.Е.К.К.А.':'minipekka','Валькирия':'valkyrie','Королевский гигант':'royal_giant','Колдун':'wizard'}
O=[]
for l in open('/home/claude/w/b27/battle.txt',encoding='utf8'):
    m=re.match(r'\[(.{12})\] f(\d+) \| ВИЖУ (.*)',l)
    if not m: continue
    f=int(m[2])
    for s,x,y,n in json.loads(m[3])['units']:
        k=RU.get(n)
        if s==1 and 130<=f<=146 and x<6 and n in('Рыцарь','Мать ведьм','Колдун'): k='wizard'
        elif s==1 and k in('musketeer','knight','hog_rider','ice_golem','ice_spirit'): k='valkyrie' if 199<=f<=205 and n=='Всадник на кабане' and 13<x<15.2 else None
        elif s==0 and k in('firecracker',): k=None
        if k: O.append((f,x,y,k,s))
C={};g=np.random.default_rng(27);X=[];Y=[];F=[];J=[];S=[]
for f,x,y,k,s in O:
    if f not in C: C.clear(); C[f]=phone('b27',f)
    for j in range(4): X.append(crop(C[f],x+(g.normal(0,.2) if j else 0),y+(g.normal(0,.22) if j else 0),g.uniform(.94,1.06) if j else 1.)); Y.append(IX[k]); F.append(f); J.append(j); S.append(s)
X=np.stack(X); np.save('X27.npy',X); np.save('Y27.npy',np.array(Y)); np.save('F27.npy',np.array(F)); np.save('J27.npy',np.array(J)); np.save('S27.npy',np.array(S)); print(len(O),Counter((o[4],o[3]) for o in O))
R=[]
for nm,s in (('knight',0),('wizard',1),('valkyrie',1),('musketeer',0)):
    q=[i*4 for i,o in enumerate(O) if o[3]==nm and o[4]==s][::3][:24]; R.append(np.hstack([X[i][:,:,::-1] for i in q]+[np.zeros((72,72,3),np.uint8)]*(24-len(q))))
cv2.imwrite('/tmp/x27.png',np.vstack(R))
