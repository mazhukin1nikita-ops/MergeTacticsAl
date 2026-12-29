# Бой 29.12 13:00: имена следов поставлены вручную по вырезкам (mont2.py)
import mont2; mont2.GE['b8']=(6.588,138.6,29.268,23.4914)
L={}
def a(n,*t):
    for k in t:
        if isinstance(k,tuple): L[k[0]]=(n,k[1],k[2])
        else: L[k]=(n,0,999)
a('hog_rider',(1,4,5),2,5,90,125,129,150); a('goblin_hut',3,97); a('spear_goblin',9,15,17,110,116); a('furnace',(14,16,22),55,79,81,91,124,164); a('ice_golem',16,33,39,(59,70,99),(89,118,122),132,160)
a('skeleton',20,27,35,38,(44,56,58),(53,60,64),54,66,72,75,96,100,103,104,111,(135,144,145),(139,146,147),141,152); a('ice_spirit',(22,27,28),(56,64,66),94,(127,139,141),(165,170,170)); a('barbarian',26,143); a('musketeer',(28,34,38),40,(83,113,121),(107,130,134),(142,152,160))
a('berserker',42,(133,142,143),136,(157,157,162),(161,164,166),(169,172,174)); a('cannon',(63,74,79)); a('valkyrie',117,131); a('none',21,(106,130,130)); a('lumberjack',57)
X=[(165,'none',172,177),(169,'none',175,177)]
def truth():
    T=mont2.tracks('b8'); o=[]
    for k,v in T.items():
        for f,x,y,_,s in v:
            for n,p,q in ([L[k]] if k in L else [])+[(n,p,q) for t,n,p,q in X if t==k]:
                if p<=f<=q: o.append((f,s if n!='hog_rider' else 0,x,y,n,k))
    return o
if __name__=='__main__':
    from collections import Counter; t=truth(); print(len(t),Counter(x[4] for x in t))
