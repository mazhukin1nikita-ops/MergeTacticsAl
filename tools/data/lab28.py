# войска из боя 01.01 09:45 по именам из записи; эво-кабаны размечены руками
import numpy as np,re,json,cv2; from base import phone,crop; from gen import NONE,IX; from collections import Counter
IX=dict(IX,barbarian_king=101)
FOE={'Скелеты':'skeleton','Огненная лучница':'firecracker','Мегарыцарь':'mega_knight','Валькирия':'valkyrie','Королевские кабаны':'royal_hog','Гигантский скелет':'giant_skeleton','Ведьма':'witch','Летучие мыши':'bat','Король варваров':'barbarian_king'}
OWN={'Скелеты':'skeleton','Мушкетёр':'musketeer','Рыцарь':'knight','Всадник на кабане':'hog_rider','Ледяной голем':'ice_golem','Ледяной дух':'ice_spirit'}
EVO={123:[(.9,14.5),(2.1,14.5),(3.2,14.2),(4.3,13.9)],124:[(1.,16.9),(2.2,16.9),(3.3,16.6),(4.4,16.3)],125:[(1.6,18.6),(2.7,19.7),(3.3,18.7)],126:[(1.7,20.5),(2.7,21.3),(3.7,20.5),(4.7,20.5)],127:[(1.8,22.9),(2.5,23.4),(4.,23.4)],128:[(3.6,25.5),(4.9,25.4),(6.,25.2),(7.,25.4)],130:[(6.2,28.5),(6.6,27.)],131:[(6.4,27.),(6.3,28.5)],132:[(6.4,26.9),(6.3,28.7)],133:[(6.6,27.1),(6.2,28.7)]}
O=[]
for l in open('/home/claude/w/b28/battle.txt',encoding='utf8'):
    m=re.match(r'\[(.{12})\] f(\d+) \| ВИЖУ (.*)',l)
    if not m: continue
    f=int(m[2])
    for s,x,y,n in json.loads(m[3])['units']:
        if s==1 and 122<=f<=136 and (x<8 and y>12): continue
        k=(FOE if s else OWN).get(n)
        if k: O.append((f,x,y,k,s,0))
O+=[(f,x,y,'royal_hog',1,1) for f,l in EVO.items() for x,y in l]
C={};g=np.random.default_rng(28);X=[];Y=[];F=[];J=[];S=[];V=[]
for f,x,y,k,s,e in sorted(O):
    if f not in C: C.clear(); C[f]=phone('b28',f)
    for j in range(8 if e else 4): X.append(crop(C[f],x+(g.normal(0,.2) if j else 0),y+(g.normal(0,.22) if j else 0),g.uniform(.94,1.06) if j else 1.)); Y.append(IX[k]); F.append(f); J.append(j); S.append(s); V.append(e)
X=np.stack(X); np.savez('D28.npz',X=X,Y=np.array(Y),F=np.array(F),J=np.array(J),S=np.array(S),V=np.array(V)); print(len(O),Counter((o[4],o[3]) for o in O)); q=[i for i in range(len(V)) if V[i] and J[i]==0]; q+=[q[0]]*(-len(q)%15); cv2.imwrite('/tmp/x28.png',np.vstack([np.hstack([X[i][:,:,::-1] for i in q[a:a+15]]) for a in range(0,len(q),15)]))
