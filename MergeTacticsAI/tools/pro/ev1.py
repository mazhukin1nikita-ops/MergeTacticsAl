import pickle,numpy as np,sys,re
v=sys.argv[1]; DK,O=pickle.load(open(v+'.pkl','rb')); n=len(O); S=np.array([o[1] for o in O],np.float32); B=len(DK)-1
CH="0123456789:+"
def clk(a):
    s='';p=0
    for c in a:
        if c!=p and c: s+=CH[c-1]
        p=c
    m=re.fullmatch(r'(\+?)(\d):([0-5]\d)',s); return None if not m else (int(m[2])*60+int(m[3]))+(1000 if m[1] else 0)
C=[clk(o[2]) for o in O]
# карта в каждом месте: сглаженный лучший вариант
L=S[:,:4].argmax(2); L[S[:,:4].max(2)<.45]=-1
ev=[]
for k in range(4):
    cur=-1;cnt=0
    for i in range(n-6):
        c=L[i,k]
        if c>=0 and c!=B: 
            if c==cur: cnt+=1
            else:
                cur=c;cnt=1
        elif c==B and cur>=0:
            if cnt>=5 and (L[i:i+4,k]==B).sum()>=3: ev.append((i,k,cur))
            cur=-1;cnt=0
ev.sort(); print(len(ev),'карта ушла',{DK[c]:sum(e[2]==c for e in ev) for c in range(B)}); print('часы видно %.2f'%np.mean([c is not None for c in C]))
pickle.dump((DK,ev,C),open(v+'_ev.pkl','wb'))
for i,k,c in ev[:12]: print('%.1f'%O[i][0],C[i],DK[c],k,[b for j in range(i-2,i+8) for b in O[j][3]][:8])
