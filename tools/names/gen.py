from base import *; import os,pickle,sys
from multiprocessing import Pool
rng=None
CL=[u for u in U if u not in('bomb','berserker','boss_bandit','goblin_demolisher','goblin_machine','goblinstein','goblinstein_doctor','rune_giant','spirit_empress','spirit_empress_mounted','suspicious_bush')]; NONE=len(CL); IX={u:i for i,u in enumerate(CL)}
def sprites():
    s={}
    for d in sorted(os.listdir(SEG)):
        n=norm(d); L=[cv2.cvtColor(cv2.imread(f,-1),cv2.COLOR_BGRA2RGBA) for f in sorted(glob.glob(SEG+d+'/*.png'))]
        L=[a for a in L if a.ndim==3 and a.shape[2]==4 and (max(a.shape)<330 or n in('tornado','poison','freeze','earthquake','lightning'))]
        if L: s.setdefault(n,[]).extend(L)
    return s
def files():
    f=[x for x in sorted(glob.glob(D+'*/**/*.json',recursive=True)) if 'background' not in x]; ep=[os.path.dirname(x) for x in f]; e=sorted(set(ep)); v=set(e[3::9]); return [a for a,b in zip(f,ep) if b not in v],[a for a,b in zip(f,ep) if b in v]
def paste(im,sp,cx,by,sc,al=1.):
    h,w=sp.shape[:2]; h2=max(3,int(h*sc)); w2=max(3,int(w*sc)); s=cv2.resize(sp,(w2,h2),interpolation=cv2.INTER_AREA if sc<1 else cv2.INTER_LINEAR); x=int(cx-w2/2); y=int(by-h2); H,W=im.shape[:2]; x0=max(0,x);y0=max(0,y);x1=min(W,x+w2);y1=min(H,y+h2)
    if x1<=x0 or y1<=y0: return
    s=s[y0-y:y1-y,x0-x:x1-x]; a=s[...,3:4].astype(np.float32)/255*al; im[y0:y1,x0:x1]=(im[y0:y1,x0:x1]*(1-a)+s[...,:3]*a).astype(np.uint8)
def tint(sp,r):
    sp=sp.copy(); k=r.random(); c=sp[...,:3].astype(np.float32)
    if k<.10: c=c*.45+np.array(r.choice([(255,90,70),(255,120,200),(255,255,255)]))*.55
    elif k<.18: c=c*.5+np.array((90,150,255))*.5
    elif k<.24: c=c*.65+np.array((190,80,230))*.35
    else: c=c*r.uniform(.85,1.15)+r.uniform(-12,12)
    sp[...,:3]=np.clip(c,0,255); return sp
def pick(L,r): return L[r.integers(len(L))]
def bars(im,cx,top,r,big):
    side=r.integers(2); col=[(220,40,90),(70,170,235)][side]; dk=[(95,40,68),(45,65,105)][side]; k=r.random(); y=int(top-r.uniform(4,14))
    if k<.12: return
    lv=pick(SP['bar_level'],r)
    if k<.45: paste(im,lv,cx,y+6,r.uniform(.8,1.),1); return
    w=int(r.uniform(30,50 if big else 40)); x=int(cx-w/2+6); f=r.uniform(.05,1); im_=im[max(0,y-3):y+4,max(0,x):x+w]
    if im_.size: im_[:]=dk; im[max(0,y-3):y+4,max(0,x):int(x+w*f)]=col
    paste(im,lv,x-8,y+8,r.uniform(.8,1.),1)
def effects(im,cx,cy,r):
    k=r.random()
    if k<.10: paste(im,pick(SP['clock'],r),cx+r.normal(0,8),cy+r.uniform(5,30),r.uniform(.8,1.1))
    if r.random()<.07: paste(im,pick(SP[r.choice(['small_text','big_text'])],r),cx+r.normal(0,40),cy+r.uniform(-45,45),r.uniform(.8,1.3))
    if r.random()<.08: paste(im,pick(SP[r.choice(['dirt','background_items','elixir','axe'])],r),cx+r.normal(0,30),cy+r.uniform(-30,45),r.uniform(.6,1.2),r.uniform(.5,1))
    if r.random()<.07:
        z=pick(SP[EF[r.integers(len(EF))]],r); paste(im,z,cx+r.normal(0,35),cy+r.uniform(-10,80),min(1.2,260/max(z.shape))*r.uniform(.7,1.),r.uniform(.3,1))
    if r.random()<.05:
        o=im.astype(np.float32); m=np.zeros(im.shape[:2],np.float32); cv2.circle(m,(int(cx+r.normal(0,40)),int(cy+r.normal(0,40))),int(r.uniform(40,110)),1,-1); c=np.array(r.choice([(220,60,220),(255,140,60),(120,60,230),(80,160,255)])); a=r.uniform(.2,.5); im[:]=(o*(1-m[...,None]*a)+c*m[...,None]*a).astype(np.uint8)
def place(im,name,x,y,r,flip=True):
    sp=pick(SP[name],r); sp=sp[:,::-1] if flip and r.random()<.5 else sp; sp=tint(sp,r); sc=r.uniform(.88,1.1); cx=6+x*TW; by=64+y*TH; paste(im,sp,cx,by,sc,1 if r.random()>.05 else r.uniform(.45,.8)); return cx,by-sp.shape[0]*sc,sp.shape[0]*sc
EF=['poison','rage','tornado','graveyard','freeze','earthquake','giant_snowball','fireball','arrows','the_log','zap','lightning','rocket']
def medians():
    o=[]
    for r,n in REC.items():
        k=max(1,n//3)
        for a in range(3):
            ix=np.linspace(a*k+1,min(n,(a+1)*k),15).astype(int); o.append(np.median(np.stack([phone(r,int(i)) for i in ix]),0).astype(np.uint8))
    return o
def init(seed):
    global SP,FR,PK,TRF,FL,BG,CACHE,MED; MED=np.load('med.npy'); SP=sprites(); FR=pickle.load(open('free.pkl','rb')); PK=sorted(FR); FL,_=files(); TRF=None; CACHE={}
    EF[:]=[e for e in EF if e in SP]; BG=[cv2.cvtColor(cv2.imread(f),cv2.COLOR_BGR2RGB) for f in sorted(glob.glob(SEG+'backgrounds/*.jpg'))]
def bgspot(r,none):
    """Кадр и пустая клетка на нём."""
    k=r.random()
    if r.random()<.45: im=MED[r.integers(len(MED))]; fr=np.ones((32,18),bool)
    elif k<.6:
        key=PK[r.integers(len(PK))]
        if key not in CACHE:
            if len(CACHE)>260: CACHE.pop(next(iter(CACHE)))
            CACHE[key]=phone(*key)
        im=CACHE[key]; fr=FR[key]
    elif k<.85 or not none: im=BG[r.integers(len(BG))]; fr=np.ones((32,18),bool)
    else:
        f=FL[r.integers(len(FL))]; im=load(f); fr=np.ones((32,18),bool)
        for q in labels(f): x,y=tile(q); fr[max(0,int(y-.65)-2):int(y-.65)+3,max(0,int(x)-2):int(x)+3]=0
        if any(True for _ in ()): pass
    w=fr.astype(np.float32); w[14:18]*=2.5; w[2:8,1:6]*=2; w[2:8,12:17]*=2; w[0:5,6:12]*=2; w=w.ravel()
    if w.sum()<1: return bgspot(r,none)
    c=r.choice(576,p=w/w.sum()); return im,c%18+r.random(),c//18+r.random()
def synth(a):
    seed,kind=a; r=np.random.default_rng(seed); none=kind<0; im,x,y=bgspot(r,none); im=im.copy() if im.shape[0]<2 else im[:].copy() if 0 else im; 
    # Работаем с окном вокруг клетки: весь кадр копировать дорого.
    cx=6+x*TW; cy=64+(y+.65)*TH; X0=int(np.clip(cx-150,0,im.shape[1]-300)); Y0=int(np.clip(cy-190,0,max(0,im.shape[0]-300))); sub=im[Y0:Y0+300,X0:X0+300].copy(); ox,oy=X0,Y0
    def put(name,xx,yy): 
        sp=pick(SP[name],r); sp=sp[:,::-1] if r.random()<.5 else sp; sp=tint(sp,r); sc=r.uniform(.88,1.1); c=6+xx*TW-ox; b=64+yy*TH-oy; paste(sub,sp,c,b,sc,1 if r.random()>.05 else r.uniform(.45,.8)); 
        if r.random()<.8: bars(sub,c,b-sp.shape[0]*sc,r,sp.shape[0]>75)
        return sp
    small=['skeleton','bat','goblin','spear_goblin','minion','barbarian','guard','royal_recruit','royal_hog','archer','ice_spirit','elite_barbarian','goblin']
    nb=[]
    for _ in range(r.choice([0,0,0,1,1,2,3,4])):
        d=r.uniform(1.7 if none else .9,3.); t=r.uniform(0,2*np.pi); n=str(r.choice(small)) if r.random()<.55 else CL[r.integers(len(CL))]; nb.append((x+d*np.cos(t),y+.65+d*np.sin(t),n))
    for q in sorted(nb,key=lambda q:q[1]):
        if q[1]<=y+.65: put(q[2],q[0],q[1])
    if not none: put(CL[kind],x,y+.65)
    for q in sorted(nb,key=lambda q:q[1]):
        if q[1]>y+.65: put(q[2],q[0],q[1])
    effects(sub,cx-ox,cy-oy-25,r)
    jx=r.normal(0,.3); jy=r.normal(0,.35); a_,b_=window(x+jx,y+jy); w=WIN*r.uniform(.94,1.06); c=(a_+WIN/2-ox,b_+WIN/2-oy); M=np.float32([[S/w,0,S/2-c[0]*S/w],[0,S/w,S/2-c[1]*S/w]]); v=cv2.warpAffine(sub,M,(S,S),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT)
    if r.random()<.3: v=cv2.GaussianBlur(v,(3,3),0)
    if r.random()<.4: v=cv2.cvtColor(cv2.imdecode(cv2.imencode('.jpg',cv2.cvtColor(v,cv2.COLOR_RGB2BGR),[1,int(r.uniform(55,92))])[1],1),cv2.COLOR_BGR2RGB)
    return v
def real(a):
    f,seed,m=a; r=np.random.default_rng(seed); im=load(f); o=[]
    for q in labels(f):
        if q[0] not in IX: continue
        x,y=tile(q)
        for _ in range(m): o.append((crop(im,x+r.normal(0,.28),y-.65+r.normal(0,.32),r.uniform(.94,1.06)),IX[q[0]]))
    return o
if __name__=='__main__':
    np.save('med.npy',np.stack(medians())); per=int(sys.argv[1]); nn=int(sys.argv[2]); m=int(sys.argv[3]); fl,va=files(); print(len(fl),len(va),len(CL)); 
    N=27000*m+per*len(CL)+nn; X=np.lib.format.open_memmap('X.npy','w+','uint8',(N,S,S,3)); Y=np.full(N,-1,np.int16); n=0
    with Pool(2,init,(0,)) as p:
        for o in p.imap_unordered(real,[(f,i,m) for i,f in enumerate(fl)],chunksize=20):
            for a,b in o: X[n]=a;Y[n]=b;n+=1
        print('настоящих',n,flush=True); jobs=[(10**6+i,i%len(CL)) for i in range(per*len(CL))]+[(2*10**7+i,-1) for i in range(nn)]
        for v,(sd,k) in zip(p.imap(synth,jobs,chunksize=64),jobs): X[n]=v;Y[n]=k if k>=0 else NONE;n+=1
        np.save('Y.npy',Y); X.flush(); print('всего',n,flush=True)
        VX=[];VY=[]
        for o in p.imap(real,[(f,7,1) for f in va],chunksize=20):
            for a,b in o: VX.append(a);VY.append(b)
        np.save('VX.npy',np.stack(VX)); np.save('VY.npy',np.array(VY)); print('проверка',len(VY))
