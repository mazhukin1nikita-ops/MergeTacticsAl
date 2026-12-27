import cv2,pickle,numpy as np,sys,collections
v=sys.argv[1]; DK,O=pickle.load(open(v+'.pkl','rb')); _,ev,C=pickle.load(open(v+'_ev.pkl','rb')); n=len(O); B=len(DK)-1
S=np.array([o[1] for o in O],np.float32)[:,:4]; L=S.argmax(2); L[S.max(2)<.45]=-1
W=[]
for i,k,c in ev:
    j=i
    while j<n-1 and (L[j,k]==B or L[j,k]==-1) and j<i+60: j+=1
    # карта вернулась — передумал
    q=[x for x in L[j:j+8,k] if x>=0 and x!=B]; W.append((i,k,c,j,bool(q) and max(set(q),key=q.count)==c))
print(v,'ходов',sum(not w[4] for w in W),'передумал',sum(w[4] for w in W))
W=[w for w in W if not w[4]]; need=set()
for i,k,c,j,_ in W: need|=set(range(max(0,i-2),min(j+4,i+45)))
cap=cv2.VideoCapture(v+'.mp4')
if v=='a': 
    e=[q for q in ev if DK[q[2]]=='goblin_drill' and C[q[0]] is not None][3]; cap.set(0,(O[e[0]][0]+.2)*1000); ok,f=cap.read(); t=f[121:138,354:400]; cv2.imwrite('tpl.png',t); cap.set(1,0)
tp=cv2.imread('tpl.png',0); mk=lambda g:cv2.threshold(g,205,255,0)[1]; tb=mk(tp); M={}; k=-1
while 1:
    k+=1
    if k%3 or k//3 not in need:
        if not cap.grab(): break
        continue
    ok,f=cap.read()
    if not ok: break
    g=mk(cv2.cvtColor(f[:575,100:560],cv2.COLOR_BGR2GRAY)); r=cv2.matchTemplate(g,tb,cv2.TM_CCOEFF_NORMED); l=[]
    for _ in range(4):
        _,m,_,p=cv2.minMaxLoc(r)
        if m<.55: break
        l.append((p[0]+100+tp.shape[1]/2,p[1]+tp.shape[0]/2,m)); r[max(0,p[1]-10):p[1]+10,max(0,p[0]-25):p[0]+25]=-1
    M[k//3]=l
R=[]
for i,k,c,j,_ in W:
    # цепочка надписей, начавшаяся вместе с уходом карты
    cur=None;last=None;miss=0
    for q in range(max(0,i-2),min(j+4,i+45)):
        l=M.get(q,[])
        if cur is None:
            old={(round(a[0]/12),round(a[1]/12)) for a in M.get(q-1,[])}; z=[a for a in l if (round(a[0]/12),round(a[1]/12)) not in old] if q>i-2 else []
            if z and q-i<=12: cur=max(z,key=lambda a:a[2])
        elif l:
            a=min(l,key=lambda a:abs(a[0]-cur[0])+abs(a[1]-cur[1])); 
            if abs(a[0]-cur[0])+abs(a[1]-cur[1])<200: cur=a;miss=0
            else: miss+=1
        else: miss+=1
        if miss>4: break
    if cur is None: continue
    tm=next((C[q] for q in range(i,max(0,i-30),-1) if C[q] is not None),None); R.append([O[i][0],tm,DK[c],cur[0],cur[1],i,j])
print('с местом',len(R)); pickle.dump(R,open(v+'_pl.pkl','wb'))
