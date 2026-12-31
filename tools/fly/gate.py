import sys; sys.path.insert(0,'/home/claude/w/fly'); from data import *; import torch
from train import Net
AT=np.array([0,.15,.3,.4,.5,.6,.7,.8,.9,1.]); ROW=np.array([1.2,1.5,2.2,3.4,5.7,8.2,11.2,14.6,19,25])
def read(h,sure=.5):
    p=1/(1+np.exp(-h)); H,Wd=p.shape; out={}
    for j,i in zip(*np.nonzero(p>=sure)):
        a=p[max(0,j-2):j+3,max(0,i-2):i+3]
        if p[j,i]<a.max(): continue
        y0,x0=max(0,j-1),max(0,i-1); q=p[y0:j+2,x0:i+2]; yy,xx=np.mgrid[y0:y0+q.shape[0],x0:x0+q.shape[1]]; sx=(q*(xx+.5)).sum()/q.sum()*8; sy=(q*(yy+.5)).sum()/q.sum()*8
        tx=(sx-33.5)/16.644; ty=(sy+33-79.4)/13.359; k=abs(tx-9)/5.5; ok=.06<=k<=1.05 and abs(ty-np.interp(k,AT,ROW))<=1.4+2.2*k
        if ok:
            s=int(tx>=9)
            if s not in out or p[j,i]>out[s][1]: out[s]=(k,p[j,i],sx,sy)
    return out
if __name__=='__main__':
    m=Net(); m.load_state_dict(torch.load(sys.argv[1])); m.eval(); z=np.load('/home/claude/w/fly/views.npz'); V=z['V']; R=z['R']; F=z['F']; o=[]; n=0; seen={('b21',f) for f in B21}|{('rec4',f) for f in R4}; hit=set(); L=[]
    with torch.no_grad():
        for i in range(0,len(V),64):
            h=m(torch.from_numpy(V[i:i+64].astype(np.float32)/255).permute(0,3,1,2)).numpy()[:,0]
            for j in range(len(h)):
                g=read(h[j]); key=(str(R[i+j]),int(F[i+j]))
                if key in seen: hit.add(key) if g else None; continue
                for s,(k,p,x,y) in g.items(): L.append((float(p),key,s,round(k,2))); c=np.pad(V[i+j],((30,30),(30,30),(0,0)))[int(y):int(y)+60,int(x):int(x)+60,::-1]; c=cv2.resize(c,(120,120)); cv2.putText(c,'%s %d'%key,(2,12),0,.4,(0,0,255),1); cv2.putText(c,'%.2f %.2f'%(p,k),(2,115),0,.4,(255,0,0),1); o.append(c)
    print('размеченные',len(hit),'из',len(seen),'нет:',sorted(seen-hit)); print('прочие',len(L)); print(sorted(L,reverse=True)[:60])
    o=o[:112]
    while len(o)%14: o.append(np.zeros_like(o[0]))
    if o: cv2.imwrite('/tmp/gate.jpg',np.vstack([np.hstack(o[i:i+14]) for i in range(0,len(o),14)]))
