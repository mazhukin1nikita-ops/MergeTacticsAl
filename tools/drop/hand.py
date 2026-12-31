# рука: картинки в четырёх местах собираются в кучки, кучка получает имя по картинкам карт (или вручную)
import cv2,glob,os,numpy as np
VW,VH=20,22
def vec(g): v=cv2.resize(g,(VW,VH),interpolation=cv2.INTER_AREA).astype(np.float32).ravel(); v-=v.mean(); n=np.linalg.norm(v); return v/n if n>120 else None
class Hand:
    def __init__(s,slots,w): s.sl=slots; s.w=w; s.C=[]; s.n=[]; s.im=[]; s.M=np.zeros((4000,VW*VH),np.float32)
    def box(s,g,x,y,dx=0,dy=0): a=int(s.w*.36); b=int(s.w*.50); c=int(s.w*.26); return g[y-b+dy:y+c+dy,x-a+dx:x+a+dx]
    def read(s,g,bgr=None):
        r=[]
        for x,y in s.sl:
            V=[vec(s.box(g,x,y,0,dy)) for dy in (0,-4,-8,-11,3)]
            if V[0] is None: r.append(-1); continue
            V=np.stack([v if v is not None else V[0]*0 for v in V])
            if s.C:
                q=s.M[:len(s.C)]@V.T; k=int(q.max(1).argmax()); m=float(q[k].max())
            else: m=0; k=-1
            if m>.80:
                if q[k,0]==q[k].max() and s.n[k]<200: s.C[k]=s.C[k]*s.n[k]+V[0]; s.C[k]/=np.linalg.norm(s.C[k]); s.M[k]=s.C[k]
                s.n[k]+=1; r.append(k)
            elif len(s.C)>=3999: r.append(-1)
            else:
                s.M[len(s.C)]=V[0]; s.C.append(V[0]); s.n.append(1); s.im.append(s.box(bgr if bgr is not None else g,x,y).copy()); r.append(len(s.C)-1)
        return r
    def names(s,arts=()):
        T=[]
        for f in sorted(glob.glob('/tmp/karty/*.jpg'))+list(arts):
            a=cv2.cvtColor(cv2.imread(f),cv2.COLOR_BGR2GRAY)
            for cy in (60,66,72): 
                k=150./s.w; a_=a[max(0,int(cy-s.w*.38*k)):int(cy+s.w*.38*k),int(72-s.w*.36*k)+3:int(72+s.w*.36*k)+3]; T.append((os.path.basename(f).split('.')[0].split('~')[0],vec(a_)))
        M=np.stack([t for _,t in T]); o=[]
        for c in s.C: q=M@c; j=np.argsort(-q)[:1][0]; o.append((T[j][0],float(q[j])))
        return o
if __name__=='__main__':
    import sys,subprocess; from plays import LAY
    v,lay=sys.argv[1:3]; L=LAY[lay]; W,H=L['raw']; h=Hand(L['slots'],L['w']); a=subprocess.Popen(['ffmpeg','-loglevel','error','-i',v,'-vf','fps=2','-f','rawvideo','-pix_fmt','bgr24','-'],stdout=subprocess.PIPE); n=0
    while True:
        b=a.stdout.read(W*H*3)
        if len(b)<W*H*3: break
        im=np.frombuffer(b,np.uint8).reshape(H,W,3); h.read(cv2.cvtColor(im,cv2.COLOR_BGR2GRAY),im); n+=1
    N=h.names(); I=[i for i in np.argsort(-np.array(h.n)) if h.n[i]>=4]; print(n,'кадров, кучек',len(h.C),'частых',len(I)); o=[]
    for i in I[:60]: z=cv2.resize(h.im[i],(100,106)); cv2.putText(z,'%s %.2f'%(N[i][0][:11],N[i][1]),(1,10),0,.36,(0,255,255),1); cv2.putText(z,'%d:%d'%(i,h.n[i]),(1,102),0,.4,(255,255,0),1); o.append(z)
    while len(o)%12: o.append(np.zeros((106,100,3),np.uint8))
    cv2.imwrite(sys.argv[3],np.vstack([np.hstack(o[i:i+12]) for i in range(0,len(o),12)]))
