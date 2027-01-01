import sys; lab=sys.argv[1]; sys.argv=['x']; sys.path.insert(0,'/tmp')
import fld,cv2,random,numpy as np; random.seed(5); G={0:[],1:[]}
for b in ['b23','b24','b25','b26','b28','b29']:
    T=fld.truth(b); K=np.array(sorted(T))
    for t,U,l in fld.frames(b,'/tmp/r11_%s'+lab+'.txt'):
        if t>min(K[-1]-2,fld.LIM.get(b,999)): break
        f=int(l.split()[0][1:]); near=[q for k in K[abs(K-t)<1.2] for q in T[k]]
        for u in U:
            if not any(q[0]==u[0] and np.hypot(q[2]-u[2],q[3]-u[3])<3.5 for q in near): G[u[0]].append((b,f,u[1],u[2],u[3]))
print({k:len(v) for k,v in G.items()}); from collections import Counter; print(Counter((k,g[2]) for k,v in G.items() for g in v).most_common(16)); rows=[]
for k in (1,1,0):
    I=[]
    for b,f,n,x,y in random.sample(G[k],10):
        im=cv2.imread('/home/claude/w/%s/f_%04d.jpg'%(b,f)); X=int(6.588+x*29.268); Y=int(138.6+y*23.4934); im=cv2.copyMakeBorder(im,100,100,100,100,cv2.BORDER_CONSTANT); c=im[Y+100-110:Y+100+90,X+100-95:X+100+95].copy(); cv2.circle(c,(95,110),6,(255,255,0),1); cv2.putText(c,'%s %d %s'%(b,f,n[:10]),(3,195),0,.45,(0,0,255),2); I.append(c)
    rows.append(np.hstack(I))
cv2.imwrite('/tmp/o6.jpg',np.vstack(rows))
