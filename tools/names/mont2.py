import json,cv2,numpy as np,sys
from collections import defaultdict,Counter
GE={'b1':(11.5938,150.48,28.7118,23.045),'b2':(11.5938,150.48,28.7118,23.045),'rec3':(11.5938,150.48,28.7118,23.045),'rec4':(11.5938,150.48,28.7118,23.045),'rec5':(6.588,138.6,29.268,23.4914),'b6':(9.8442,151.68,28.9062,23.201)}
def tracks(rec,minh=3):
    T=defaultdict(list)
    for l in open(f'/tmp/r_{rec}.jsonl'):
        d=json.loads(l)
        for q in d['tracks']:
            if q[7]<.05: T[q[0]].append((d['f'],q[2],q[3],q[5],q[1]))
    return {k:v for k,v in T.items() if len(v)>=minh}
def sheet(rec,S=66,cols=4,per=100,nc=5):
    T=tracks(rec); G=GE[rec]; ks=sorted(T); print(rec,len(ks)); pages=[]
    for s in range(0,len(ks),per):
        rows=[]
        for k in ks[s:s+per]:
            v=T[k]; ix=np.unique(np.linspace(0,len(v)-1,min(len(v),nc)).astype(int)); c=Counter(x[3] for x in v).most_common(2); lab=np.zeros((S,78,3),np.uint8); cv2.putText(lab,'%d%s'%(k,'E' if v[0][4] else 'o'),(2,13),0,.42,(0,255,255),1); cv2.putText(lab,'%d-%d'%(v[0][0],v[-1][0]),(2,28),0,.34,(255,255,255),1)
            for i,(n,m) in enumerate(c): cv2.putText(lab,'%s %d'%(n[:9],m),(2,44+i*14),0,.32,(180,255,180),1)
            cells=[lab]
            for i in ix:
                f,x,y=v[i][:3]; im=cv2.imread('/home/claude/w/%s/f_%04d.jpg'%(rec,f)); cx=G[0]+x*G[2]; cy=G[1]+y*G[3]-24; p=cv2.copyMakeBorder(im,60,60,60,60,cv2.BORDER_CONSTANT); a=p[int(cy)+60-52:int(cy)+60+52,int(cx)+60-52:int(cx)+60+52]; a=cv2.resize(a,(S,S),interpolation=cv2.INTER_AREA); cv2.putText(a,str(f),(2,9),0,.3,(255,255,255),1); cells.append(a)
            while len(cells)<nc+1: cells.append(np.zeros((S,S,3),np.uint8))
            rows.append(np.hstack(cells))
        while len(rows)%cols: rows.append(np.zeros_like(rows[0]))
        n=len(rows)//cols; W=np.hstack([np.vstack(rows[i*n:(i+1)*n]) for i in range(cols)]); f='/tmp/mm_%s_%d.png'%(rec,len(pages)); cv2.imwrite(f,W); pages.append(f); print(f,W.shape)
if __name__=='__main__':
    for r in sys.argv[1:]: sheet(r)
