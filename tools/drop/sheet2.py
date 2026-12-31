# sheet2.py имя сторона с по выход [battles] — лист розыгрышей соперника: два кадра (≈1,0 и ≈1,8 с) и номер
import pickle,cv2,sys,numpy as np
nm,side,a,b,o=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),int(sys.argv[4]),sys.argv[5]; Q=pickle.load(open('/home/claude/w/tw/p/%s.pkl'%nm,'rb'))['Q']; import os; pf='/home/claude/w/tw/p/%s_prop.pkl'%nm; PR=pickle.load(open(pf,'rb')) if os.path.exists(pf) and side==1 else {}
I=sorted((k for k,q in enumerate(Q) if q['s']==side),key=lambda k:Q[k]['on'])[a:b]; r=[]; C=8
for k in I:
    q=Q[k]; t=np.array(q['tau']); z=[]
    for w in (.95,1.45,2.1):
        z.append(cv2.imdecode(np.frombuffer(q['p'][int(abs(t-w).argmin())],np.uint8),1) if len(t) else np.zeros((128,128,3),np.uint8))
    m=np.hstack(z)[:, :]; m=cv2.resize(m,(240,80),interpolation=cv2.INTER_AREA) if 0 else m; s='%d %d %.0f'%(I.index(k)+a,q['on'],0); s='%d'%(I.index(k)+a); cv2.putText(m,s,(2,14),0,.5,(0,0,0),3); cv2.putText(m,s,(2,14),0,.5,(0,255,255),1); t2='%s %d'%PR[k] if k in PR else '%ds'%q['on']; cv2.putText(m,t2,(2,124),0,.45,(0,0,0),3); cv2.putText(m,t2,(2,124),0,.45,(255,255,255),1); r.append(m)
C=5
while len(r)%C: r.append(np.zeros((128,384,3),np.uint8))
cv2.imwrite(o,np.vstack([np.hstack(r[i:i+C]) for i in range(0,len(r),C)]))
