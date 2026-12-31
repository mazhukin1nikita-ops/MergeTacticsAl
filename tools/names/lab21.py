import json,numpy as np; from base import *; from gen import NONE,IX
from collections import Counter
IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103,none=NONE)
A=json.load(open('/home/claude/w/yt/w/A.json')); S=set(); F={}
def r(n,s):
    for t in s.split(): F[int(t)]=n
def skip(s): S.update(int(t) for t in s.split())
r('magic_archer','400 405 411 416 423 424 431 432 438 439 447 454 465 472 473 481 575 588 836')
r('mighty_miner','168 172 177 204 265 291 302 319 459 482 589 608 617 657 665 693 696 707 716 717 727 745 776 777 802 943 951')
r('skeleton','80 134 141 163 249 372 379 804 904 330 332 333 341 595'); r('wall_breaker','48 237 590 715 815 728'); r('electro_spirit','133 769 958'); r('bomb_tower','352 362 374 736 856')
r('none','38 150 209 274 483 505 514 524 536 618 637 649 692 735 824 876 1119 1172 1175 1213 1384 1488 1508 1600 1667 1724 1793 2145 2240 2556 2561 2536 1258 1610 1728 986 984 985 987')
r('hunter','1003 1202 1204 1208 1214 1745'); r('spear_goblin','1009 1024 1120 1125 1130 1135 1671 1704'); r('electro_giant','1091 1148 1156 1307 1314 1327 1509 1517 1524 1575 1583 1593 1692 1717 1725 1730 1756 1766 1775')
r('goblin_hut','1110 1274 1283 1291'); r('barbarian','1155 1527 1535 1943 1945'); r('baby_dragon','1189 1335 1342 1345 1348 1701 1714 1726 1736 1744 1754 1765'); r('bowler','1235 1244 1251 1259 1300 1630 1657 1712 1715 1729 1738 1746 1755')
r('bat','1820 1885 2129 2135 2140 2148 2182 2096 2323'); r('cannon','2039 1937 2236 2293 2369 2507 2534'); r('electro_dragon','1847 1896 1907 1913 1926 1939 1982 1986 1989 2030 2079 2089 2188 2211 2221 2227 2233 2361 2377 2429 2434 2442 2468 2504')
r('ice_wizard','2010 2017 2023 2041 2055 2178 2245 2259 2267 2281 2300 2307 2328 2340 2348 2414 2441 2453 2460 2469 2477 2508 2525 2533'); r('knight','1884 1892 2183 2539'); r('skeleton','1924 2413 2470')
r('ice_golem','1010 1044 1057 1175 1186 1191 1195 1346 1380 1465 1586 1594 1763')
q=[n for n,a in enumerate(A) if a['s']==1 and (a['top']!=a['lab'] or a['own']<.5) and a['y']>1.5]; print('не из листа',[(t,F[t],A[t]['lab'],A[t]['s']) for t in F if t not in q and not (A[t]['s']==0 and F[t] in('skeleton','ice_golem'))]); print('пропущены',[(t,A[t]['lab'],round(A[t]['own'],2)) for t in q if t not in F])
O=[]
for n,a in enumerate(A):
    if n in S or a['y']<1.5 and n not in F: continue
    if n in F: O.append((a['k'],a['f'],a['x'],a['y'],F[n],a['s'])); continue
    if a['top']!=a['lab']: continue
    if a['lab']=='none':
        if a['own']>=.3 and a['s']==1: O.append((a['k'],a['f'],a['x'],a['y'],'none',a['s']))
        continue
    if a['own']>=(.5 if a['s'] else .6): O.append((a['k'],a['f'],a['x'],a['y'],a['lab'],a['s']))
bad=[t for t in F if A[t]['s']==0 and F[t]!='none' and F[t] not in('skeleton','ice_golem')]; print('проверь сторону',bad)
U={int(l.split()[1]):l.split() for l in open('/home/claude/w/yt/w/o4.txt') if l[0]=='U'}
Y4=dict(mega_knight='11 15 19 24 28 32 35 38 43 47 51 56 61 247',bowler='79 89 95 96 103 111 118 124 138 148 187 195 201 217 236 248 261 262 272 274 275',electro_giant='73 117 130 147 167 174 234 252 259 264 271 277 239 110',baby_dragon='153 159 165 168 175 224 235 260 273',knight='282 287 293 300 306 324 330 334',ice_wizard='288 294 301 307 312 318 323 329',none='109 154 160 176 186 194 200 209 215 233 246 258 270',spear_goblin='228 237 263')
for n,l in Y4.items():
    for t in l.split(): z=U[int(t)]; O.append((4,int(z[2]),float(z[4]),float(z[5]),n,int(z[3])))
g=np.random.default_rng(21); C={}; X=[];Y=[];H=[];Z=[];FF=[]
for k,f,x,y,n,s in O:
    if (k,f) not in C: C.clear(); C[k,f]=phone('yt/y%d'%k,f)
    for j in range(4): X.append(crop(C[k,f],x+(g.normal(0,.2) if j else 0),y+(g.normal(0,.22) if j else 0),g.uniform(.94,1.06) if j else 1.)); Y.append(IX[n]); H.append(3 if k==3 or k==4 and f>45 else 2 if k==2 or k==4 and f>15 else 1); Z.append((s,j)); FF.append(f if k<4 else 999)
np.save('X21.npy',np.stack(X)); np.save('Y21.npy',np.array(Y)); np.save('H21.npy',np.array(H)); np.save('Z21.npy',np.array(Z)); np.save('F21.npy',np.array(FF)); print(len(Y),{q:Counter(o[4] for o in O if o[0]==q and o[5]==1).most_common() for q in(1,2,3,4)}); print(Counter(o[4] for o in O if o[5]==0))
