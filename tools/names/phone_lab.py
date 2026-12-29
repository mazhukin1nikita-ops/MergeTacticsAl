# Войска из старых записей с телефона: какой след кем был (проверено глазами по листам /tmp/mm_*). Боя 28.12 22:53 здесь нет.
from base import *; from mont2 import tracks,GE; from gen import CL,NONE,IX
def P(s):
    o=[]
    for q in s.split():
        a=q.split(':'); r=[tuple(map(int,(z.split('-')*2)[:2])) for z in a[2].split(',')] if len(a)>2 else [(0,9999)]; o.append((int(a[0]),a[1],r))
    return o
LAB={'b6':P('1:skeleton 2:none 3:ice_golem 7:skeleton 8:none:16-17 9:none 10:musketeer:18-20 12:musketeer:22-31 13:golden_knight:22-45 16:barbarian:29-31 17:ice_spirit:35-36 20:hog_rider:36 21:inferno_dragon:35-50 26:ice_golem:44-59 30:ice_spirit:51-52 31:inferno_dragon 32:musketeer:56 33:musketeer:58-64 34:hog_rider:66 36:goblin:70-72 39:giant 41:giant:78-80 45:giant'),
'rec4':P('1:ice_golem:12-30 3:elite_barbarian 5:musketeer:13-22 6:elite_barbarian 8:goblin 12:tombstone:22-23 12:skeleton:25-28 15:baby_dragon:27-30 18:skeleton 20:skeleton:28-29 22:musketeer:30-34 23:skeleton 24:hog_rider 26:tombstone:32-38 30:skeleton 32:musketeer:37-38 34:skeleton:39-40 41:royal_giant:42-55 42:ice_golem 47:musketeer 48:ice_golem:53-55 49:giant:55-57 51:ice_golem:59-66 53:cannon:62-71 54:giant 60:goblin 61:goblin 62:hog_rider:65-68 64:musketeer 69:tombstone:73-81 73:musketeer 76:skeleton 77:skeleton 79:musketeer 81:ice_spirit:97-98 82:elite_barbarian:98-103 84:ice_golem:99-103 90:musketeer 93:skeleton 99:musketeer:115-121 102:tombstone:119-121 103:musketeer:121-130 104:skeleton:121-125 107:skeleton:127-131 108:ice_golem:130-132 111:baby_dragon 114:skeleton:133-138 116:giant:133-134 117:ice_spirit 119:musketeer:136-142 124:tombstone:143-148 124:royal_giant:151-154 125:musketeer 127:skeleton:145-148 128:skeleton 130:ice_golem:154-159 134:skeleton 135:skeleton 136:skeleton:152-158 138:musketeer:157-158 140:giant 142:giant 148:giant:162-164'),
'rec5':P('1:goblin_cage:8-15 1:brawler:18-22 2:none 5:phoenix_large:11-17 9:none 11:elite_barbarian 12:zappy 13:zappy 14:none 16:flying_machine:19-30 19:none 21:phoenix_large:19-22 24:zappy:24-32 37:goblin_cage:44-60 38:elite_barbarian:60-62 39:phoenix_large:63-66 43:elite_barbarian:64-66 44:zappy 45:zappy:64-82 47:elite_barbarian:65-68 48:zappy 51:phoenix_large 58:flying_machine:87-96 62:night_witch:99-102 63:goblin_cage:104-113 68:royal_recruit 70:royal_recruit 71:royal_recruit:112-113 73:none:114-115 74:royal_recruit 76:royal_recruit:116-121 77:royal_recruit:116-122 79:royal_recruit:117-122 80:brawler:117-120 82:zappy 83:zappy:119-140 85:zappy 99:phoenix_egg:132-133 100:night_witch:138-140 101:flying_machine 103:phoenix_large:137-141 104:bomber:140 106:elite_barbarian:140-143 107:elite_barbarian:142-143 109:bomber 116:goblin_cage:151-154 116:brawler:157-164 118:zappy:154-167 121:zappy:155-162 123:minipekka 127:zappy 128:night_witch:161-162 132:elite_barbarian 134:night_witch:167-169 137:elite_barbarian:171-177 140:zappy 143:night_witch:172-175 144:elite_barbarian:175-179 145:royal_recruit 147:royal_recruit 149:royal_recruit:176-185 150:royal_recruit:176-189 153:bomber 154:elite_barbarian:183 160:zappy:187-192 165:bomber:195-196 168:goblin_cage:195 168:brawler:196 170:night_witch:200-202 172:flying_machine:202-214 175:elite_barbarian:210 178:night_witch 180:night_witch:213-214 182:elite_barbarian:214-217 184:zappy:216-223 185:minipekka:219 186:zappy 190:minipekka:222 197:bomber:229 199:zappy:230-232 200:zappy 205:flying_machine:230-233 206:phoenix_large 207:goblin_cage:232-233'),
'b2':P('1:hog_rider:5 6:skeleton:17 9:ice_spirit:23 19:sparky:48-53 20:skeleton:53-54 21:musketeer:56 22:inferno_dragon 23:sparky:59-72 30:sparky:79-83'),
'rec3':P('1:skeleton:6-14 3:skeleton 11:skeleton_barrel:21-25 12:night_witch:24-26 18:mega_minion:31 18:skeleton:33-35 20:mega_minion 24:lumberjack:44-47 25:tesla:45-55 27:baby_dragon:62-68 34:baby_dragon:74-75 38:skeleton_barrel:84-88 42:night_witch:106-107 44:lumberjack:111-112 45:ice_spirit:109-110 46:tesla 47:bat 50:bat:115-118 61:night_witch:127-128 67:skeleton:132-134 70:night_witch 75:skeleton_barrel:143-145'),
'b1':P('4:goblin_drill:6-12 20:goblin_drill 52:goblin_drill 62:goblin_drill:97-101 63:goblin_drill:100-104 5:magic_archer 57:magic_archer:86-89 89:magic_archer 39:goblin_hut:68-83 59:goblin_hut:92-104 84:goblin_hut:118-121 26:musketeer:45-49 33:musketeer 35:musketeer:58-63 47:musketeer:76-82 3:hog_rider:3-4 29:hog_rider:54-57 90:hog_rider:121-123 25:skeleton:43-45 48:skeleton:79-80 80:skeleton:112-114 70:cannon:102-106 16:bomber:30-32')}
def items():
    for rec,l in LAB.items():
        T=tracks(rec,1); G=GE[rec]
        for k,n,rs in l:
            if k not in T: print('нет следа',rec,k); continue
            for f,x,y,_,s in T[k]:
                if any(a<=f<=b for a,b in rs): px=G[0]+x*G[2]; py=G[1]+y*G[3]; yield rec,f,(px-PH[0])/PH[2],(py-PH[1])/PH[3],s,n
if __name__=='__main__':
    from collections import Counter; r=np.random.default_rng(3); X=[];Y=[]; C={}; c=Counter(); m=10; SH=[]
    for rec,f,x,y,s,n in items():
        if (rec,f) not in C: C={(rec,f):phone(rec,f)} if len(C)>40 else {**C,(rec,f):phone(rec,f)}
        c[n]+=1; SH.append(crop(C[(rec,f)],x,y))
        for _ in range(m): X.append(crop(C[(rec,f)],x+r.normal(0,.22),y+r.normal(0,.25),r.uniform(.93,1.07))); Y.append(NONE if n=='none' else IX[n])
    X=np.stack(X); Y=np.array(Y); print(X.shape,c); np.save('X2.npy',X); np.save('Y2.npy',Y)
