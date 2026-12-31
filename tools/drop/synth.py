# synth.py сколько_на_карту — нарисованные розыгрыши: войска карты в её строю вокруг часиков, на полях из записей. Нужны для карт, которых мало в настоящих кадрах
import sys,os; os.chdir('/home/claude/w/net'); sys.path.insert(0,'/home/claude/w/net'); sys.argv=[sys.argv[0]]+sys.argv[1:]
from base import *; import gen,pickle
from multiprocessing import Pool
F={}
for l in open('/home/claude/w/tw/form.txt'):
    z=l.split(); u=[q.split(':') for q in z[2:]]
    if u and not any(q[0].startswith('?') for q in u): F[z[0]]=(z[1],[(q[0],float(q[1]),float(q[2]),q[3]=='1') for q in u])
ZM=128/(190*SC); SIZE=int(128/ZM)+2
def clock(im,cx,cy,t,r,side):
    R=14.6*r.uniform(.95,1.2); c=(int(cx),int(cy)); d=min(1,t/.95)
    if t>1.55: return
    if .95<t<1.3 and r.random()<.35: k=r.uniform(1.,1.45); cv2.circle(im,c,int(R*k),(255,250,240),-1,cv2.LINE_AA); cv2.circle(im,c,int(R*k*.8),(250,190,185) if side else (190,220,250),-1,cv2.LINE_AA); return
    cv2.circle(im,c,int(R*1.18),(40,30,10),-1,cv2.LINE_AA); cv2.circle(im,(c[0],c[1]-int(R*1.05)),int(R*.32),(225,180,60),-1,cv2.LINE_AA); cv2.circle(im,c,int(R*1.05),(235,190,70),-1,cv2.LINE_AA); cv2.circle(im,c,int(R*.8),(240,240,240),-1,cv2.LINE_AA)
    col=(240,45,40) if side else (110,190,250); cv2.ellipse(im,c,(int(R*.78),int(R*.78)),-90,0,360*d,col,-1,cv2.LINE_AA); a=np.radians(360*d-90) if d<1 else np.radians(-90); cv2.line(im,c,(int(cx+np.cos(a)*R*.7),int(cy+np.sin(a)*R*.7)),(45,35,40),3,cv2.LINE_AA)
def glow(sp,k,ev):
    sp=sp.copy(); c=sp[...,:3].astype(np.float32); g=np.array((235,190,255) if ev else (255,225,110),np.float32); m=c.mean(2,keepdims=True)/255; sp[...,:3]=np.clip(c*(1-k)+g*(.55+.6*m)*k,0,255); return sp
def badge(im,x,y,r,ev):
    s=gen.pick(SPB,r) if r.random()<.0 else None; w,h=17,14; x=int(x-w/2); y=int(y-h); 
    if y<0 or x<0 or y+h>=im.shape[0] or x+w>=im.shape[1]: return
    cv2.rectangle(im,(x,y),(x+w,y+h),(130,15,25),-1); cv2.rectangle(im,(x,y),(x+w,y+h),(70,5,10),1); cv2.putText(im,str(r.choice([16,16,16,15,14,13,11])),(x+1,y+11),0,.4,(255,255,255) if ev or r.random()<.25 else (255,225,60),1,cv2.LINE_AA)
def one(a):
    name,seed=a; r=np.random.default_rng(seed); kind,U=F[name]; ev=r.random()<.12
    im,(tx,ty)=None,(0,0); B=BGS[r.integers(len(BGS))]; tx=r.uniform(.5,17.5); ty=r.choice([r.uniform(1.5,17),r.uniform(1.5,17),r.uniform(14,31)]); cx=6+tx*TW; cy=64+ty*TH; P=SIZE; im=cv2.copyMakeBorder(B,140,140,140,140,cv2.BORDER_CONSTANT)
    x0=int(cx+140-P/2); y0=int(cy+140-125*SC); im=im[y0:y0+P+2,x0:x0+P].copy(); ox=P/2; oy=125*SC
    if r.random()<.35: im=np.clip(im.astype(np.float32)*.75+np.array((255,90,70))*.25*r.uniform(.6,1.3),0,255).astype(np.uint8)
    t=r.uniform(.3,2.2); side=1 if r.random()<.85 else 0
    if r.random()<.45:
        for _ in range(r.integers(1,3)): gen.paste(im,gen.tint(gen.pick(gen.SP[ALL[r.integers(len(ALL))]],r),r),ox+r.normal(0,60),oy+r.normal(0,50),.93*r.uniform(.9,1.1))
    k=1. if t<.45 else max(0,1-(t-.45)/.55) if t<1. else 0.; mv=max(0,t-1.1)*r.uniform(0,1.6); L=[]
    for u,dx,dy,fly in U:
        if u not in gen.SP: return None
        sp=gen.pick(gen.SP[u+'_evolution' if ev and u+'_evolution' in gen.SP else u],r); sp=sp[:,::-1] if r.random()<.5 else sp; sp=gen.tint(sp,r) if r.random()<.3 else sp
        if k>0: sp=glow(sp,k*r.uniform(.8,1.),ev)
        sc=r.uniform(.9,1.08); x=ox+(dx+r.normal(0,.12))*TW; y=oy+(dy+r.uniform(.1,.5)+mv*(1 if side else -1)*.8-(r.uniform(.8,2.) if fly else 0))*TH; L.append((y,x,sp,sc))
    for y,x,sp,sc in sorted(L,key=lambda q:q[0]): gen.paste(im,sp,x,y,sc)
    clock(im,ox,oy,t,r,side)
    for y,x,sp,sc in L:
        top=y-sp.shape[0]*sc-2; 
        if kind=='BUILDING': w=int(r.uniform(38,46)); yy=int(top-6); xx=int(x-w/2+8); im[max(0,yy):max(0,yy+5),max(0,xx):max(0,xx+w)]=(215,40,85); badge(im,xx-6,yy+9,r,ev)
        else: badge(im,x+r.normal(0,2),top,r,ev)
    if ev and t<.9: im=np.clip(im*(1-.35)+np.array((225,170,255))*.35,0,255).astype(np.uint8) if r.random()<.5 else im
    z=cv2.warpAffine(im,np.float32([[ZM,0,64-ox*ZM],[0,ZM,64*125/95.-oy*ZM]]),(128,128),flags=cv2.INTER_AREA); return z[...,::-1],name,t
def init():
    global BGS,ALL,SPB; gen.init(0); m=[x for x in gen.MED]; m+=[np.load(f) for f in glob.glob('/home/claude/w/tw/bg/*.npy')]; BGS=m; ALL=[k for k in F2 if k in gen.SP]; SPB=gen.SP['bar_level']
F2=sorted({u for k,(a,U) in F.items() for u,_,_,_ in U})
if __name__=='__main__':
    n=int(sys.argv[1]); J=[(c,1000003*i+j) for i,c in enumerate(sorted(F)) for j in range(n)]
    with Pool(2,init) as p: R=[q for q in p.imap(one,J,64) if q]
    X=np.stack([q[0] for q in R]); Y=np.array([q[1] for q in R]); np.save('/home/claude/w/tw/SX.npy',X); np.save('/home/claude/w/tw/SY.npy',Y); print(X.shape,len(set(Y)),'карт; нет картинок:',sorted(set(F)-set(Y)))
    r=np.random.default_rng(0); I=r.choice(len(X),84,False); S_=[cv2.putText(X[i].copy(),Y[i][:14],(2,124),0,.42,(255,255,255),1) for i in I]; cv2.imwrite('/tmp/syn.jpg',np.vstack([np.hstack(S_[i:i+14]) for i in range(0,84,14)]))
