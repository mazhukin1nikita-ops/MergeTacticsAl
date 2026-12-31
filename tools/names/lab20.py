import json,numpy as np; from base import *; from gen import NONE,IX
# b24: номера вырезок из m24.py, размечены глазами. b23: бот звал войска верно, имена из журнала (кроме явных ошибок).
L=json.load(open('/tmp/b24/u.json')); T={'valkyrie':[1,5,7,8,9,11,13,15,17,19,21,23,25,26,30,31,32,33,94,96,99,100,101,102,103,104,105,106,107,108,109,110,111,157,159,161,162],'minipekka':[10,12,14,18,20,22,24,83,84,85,86,87,88,89,90,91,92,145,173,174,175,176,177,183,185],'wizard':[39,41,42,43,44,45,46,47,48,49,50,54,55,112,167,169,170,171],'firecracker':[66,68,70,72,74,76,78,178,180,182,184],'mega_knight':[57,58,60,61,63,64,65,67,69,71,73,123,131,132,135,136],'royal_giant':[113,114,115,116,117,121,124,127,128,130]}
r=np.random.default_rng(20); C={}; X=[];Y=[];H=[]; IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103,none=NONE)
O=[('b24',L[i][0],L[i][1],L[i][2],n) for n,l in T.items() for i in l]
import re
RU={'Принцесса':'princess','Адская башня':'inferno_tower','Рыцарь':'knight','Гоблины':'goblin','Гоблины-копейщики':'spear_goblin','Ледяной дух':'ice_spirit'}
for l in open('/home/claude/w/b23/battle.txt'):
    m=re.search(r' f(\d+) \| ВИЖУ .*?"units":\[(.*?)\],"ghost"',l)
    if m and int(m[1])<166 and int(m[1]) not in (68,69,70,144,146,150):
        for x,y,n in re.findall(r'\[1,([\d.]+),([\d.]+),"(.*?)"\]',m[2]):
            if n in RU: O.append(('b23',int(m[1]),float(x),float(y),RU[n]))
for b,f,x,y,n in O:
    if (b,f) not in C: C[b,f]=phone(b,f)
    for j in range(12 if b=='b24' else 3): X.append(crop(C[b,f],x+(r.normal(0,.22) if j else 0),y+(r.normal(0,.25) if j else 0),r.uniform(.93,1.07) if j else 1.)); Y.append(IX[n]); H.append(f+(1000 if b=='b24' else 0))
np.save('X20.npy',np.stack(X)); np.save('Y20.npy',np.array(Y)); np.save('H20.npy',np.array(H)); from collections import Counter; print(len(Y),Counter(o[4] for o in O))
