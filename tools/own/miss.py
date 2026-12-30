import numpy as np,collections,json,sys
b=open('/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx','rb').read(); k=b'crforge.metadata'; at=b.index(k)+len(k)+1; n_=0;sh=0
while True:
    x=b[at]; at+=1; n_|=(x&127)<<sh; sh+=7
    if x<128: break
V=json.loads(b[at:at+n_])['vocabulary']['names']; R=7024*8+2307*2; f=sys.argv[1]; mm=np.memmap(f,np.uint8,'r'); n=len(mm)//R
# ходы: (бой, время, карта) в точном и в телефонном
def plays(e): return [(int(e[0]-e[116+q*9+3]),V[e[116+q*9]]) for q in range(8) if e[116+q*9]>=0]
E=set();P=set();g=0;pt=0
for i in range(n):
    e=mm[i*R:i*R+7024*4].view(np.int32); p=mm[i*R+7024*4:i*R+7024*8].view(np.int32)
    if e[0]<pt: g+=1
    pt=e[0]
    for t,c in plays(e): E.add((g,t,c))
    for t,c in plays(p): P.add((g,t,c))
def uniq(S):
    r=[]
    for g,t,c in sorted(S):
        if any(a==g and d==c and abs(t-u)<40 for a,u,d in r[-60:]): continue
        r.append((g,t,c))
    return r
E=uniq(E);P=uniq(P); M=collections.Counter();A=collections.Counter();T=collections.Counter();used=set(); late=[]
for g,t,c in E:
    T[c]+=1; m=[(abs(u-t),j) for j,(a,u,d) in enumerate(P) if a==g and d==c and abs(u-t)<100 and j not in used]
    if m: used.add(min(m)[1]); late.append((P[min(m)[1]][1]-t)/20)
    else: M[c]+=1
for j,(g,t,c) in enumerate(P):
    if j not in used: A[c]+=1
print('ходов',len(E),'пропущено',sum(M.values()),'лишних',sum(A.values()),'сдвиг времени',np.percentile(late,[5,50,95]))
print('пропуски',[(c,k,T[c]) for c,k in M.most_common(25)]); print('лишние',A.most_common(25))
