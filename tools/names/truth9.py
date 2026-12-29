# Бой 29.12 18:58: имена следов поставлены вручную по вырезкам (mont2.py)
import mont2; mont2.GE['b9']=(6.588,138.6,29.268,23.4914)
L={}
def a(n,*t):
    for k in t:
        if isinstance(k,tuple): L.setdefault(k[0],[]).append((n,k[1],k[2]))
        else: L.setdefault(k,[]).append((n,0,999))
a('hog_rider',1,5,(53,75,78)); a('tombstone',(7,10,15),(15,17,24),(73,113,127)); a('skeleton',11,26,38,(41,51,51),42,60,(69,105,110),74,82,86,87,(89,124,125),90,98,99,104,105,113,(118,144,146))
a('barbarian_king',8,12,21,23,(24,29,31),(29,32,35),83,88,(95,129,141),117); a('giant_skeleton',(15,27,31),(24,32,34),(29,36,38),(36,41,48),(73,129,131),102,(106,136,137),(108,139,141),(114,143,143),122)
a('musketeer',20,28,(31,35,35),(45,60,73),(68,105,109),(92,125,134)); a('ice_golem',(22,23,27),32,(39,49,58),(96,128,130),(115,142,146)); a('cannon',25,(120,145,146)); a('baby_dragon',44,(67,105,113),(108,137,138),(114,139,142),119)
a('spear_goblin',47,49); a('dart_goblin',54,93,(106,134,135)); a('firecracker',55); a('royal_recruit',56,(59,83,86)); a('ice_spirit',58,94,109); a('none',76,(39,61,66),(120,147,149))
def truth():
    T=mont2.tracks('b9'); o=[]
    for k,v in T.items():
        for f,x,y,_,s in v:
            for n,p,q in L.get(k,[]):
                if p<=f<=q: o.append((f,s,x,y,n,k))
    return o
if __name__=='__main__':
    from collections import Counter; t=truth(); print(len(t),Counter(x[4] for x in t)); T=mont2.tracks('b9'); print('без метки',[k for k in T if k not in L])
