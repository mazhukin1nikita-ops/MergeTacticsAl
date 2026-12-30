import sys; from gap2 import *
import json,collections
b=open('/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx','rb').read(); k=b'crforge.metadata'; at=b.index(k)+len(k)+1; n_=0;sh=0
while True:
    x=b[at]; at+=1; n_|=(x&127)<<sh; sh+=7
    if x<128: break
V=json.loads(b[at:at+n_])['vocabulary']['names']; I={x:i for i,x in enumerate(V)}
def rows(o): n=o[48]; return o[224:224+34*n].reshape(n,34)
def put(o,r): r=r[:200]; o[224:]=0; o[224:224+34*len(r)]=r.ravel(); o[48]=len(r)
UP={x for x in V if 'Projectile' in x and not any(s in x for s in('Log','Barrel','Fireball','Rocket','Arrows','Snowball','Lightning'))}
allp=collections.Counter(V[r[3]] for o in Oe for r in rows(o) if r[1]==3 and r[2]==1); print('чужие снаряды:',allp.most_common(40)); print('чужие зоны:',collections.Counter(V[r[3]] for o in Oe for r in rows(o) if r[1]==4 and r[2]==1).most_common(30))
spell=lambda r:r[1]==3 and r[2]==1 and (('Spell' in V[r[3]]) or any(s in V[r[3]] for s in('Log','Fireball','Rocket','Arrows','Snowball','Barrel')) and 'DartBarrell' not in V[r[3]])
cur=Ob.copy(); kl(cur,Me,'телефон')
def match(a,c,alias=False):
    used=set();P=[]
    for q in range(len(a)):
        nm=a[q,3]; ok=[nm]+([I['Goblin_Stab']] if alias and V[nm]=='BarrelGoblin' else [])
        s=[((a[q,4]-c[r,4])**2+(a[q,5]-c[r,5])**2,r) for r in range(len(c)) if r not in used and c[r,1]==a[q,1] and c[r,2]==a[q,2] and c[r,3] in ok]
        if s and min(s)[0]<2500**2: r=min(s)[1]; used.add(r); P.append((q,r))
    return P,used
for i in range(len(cur)):
    x=np.array([r for r in rows(Oe[i]) if spell(r)],np.int32).reshape(-1,34); put(cur[i],np.concatenate([rows(cur[i]),x]))
kl(cur,Me,'+ заклинания соперника в полёте')
cur[:,114:188]=Oe[:,114:188]; kl(cur,Me,'+ его эликсир и история ходов'); cur[:,28:36]=Oe[:,28:36]
for i in range(len(cur)):
    c=rows(cur[i]).copy(); P,u=match(rows(Oe[i]),c,True)
    for q,r in P: c[r,3]=rows(Oe[i])[q,3]
    put(cur[i],c)
kl(cur,Me,'+ гоблины из бочки своим именем')
for i in range(len(cur)):
    a=rows(Oe[i]); c=rows(cur[i]); P,u=match(a,c); x=np.array([a[q] for q in range(len(a)) if q not in {p for p,_ in P} and a[q,1]==1 and a[q,2]==1],np.int32).reshape(-1,34); put(cur[i],np.concatenate([c,x]))
kl(cur,Me,'+ невидимые чужие войска')
for i in range(len(cur)): a=rows(Oe[i]); c=rows(cur[i]).copy(); P,u=match(a,c); put(cur[i],c[[r for r in range(len(c)) if r in u or c[r,1]!=1 or c[r,2]==0]])
kl(cur,Me,'- лишние чужие')
for i in range(len(cur)): a=rows(Oe[i]); c=rows(cur[i]).copy(); P,u=match(a,c); put(cur[i],c[[r for r in range(len(c)) if r in u or c[r,1]!=1]])
kl(cur,Me,'- лишние свои')
for i in range(len(cur)):
    a=rows(Oe[i]); c=rows(cur[i]).copy(); P,u=match(a,c)
    for q,r in P: t=c[r,14]; z=c[r,0]; c[r]=a[q]; c[r,14]=t; c[r,0]=z
    put(cur[i],c)
kl(cur,Me,'+ точные числа войск')
for i in range(len(cur)): a=rows(Oe[i]); c=rows(cur[i]); put(cur[i],np.concatenate([c[c[:,1]!=3],a[a[:,1]==3]]))
kl(cur,Me,'+ все снаряды точные')
