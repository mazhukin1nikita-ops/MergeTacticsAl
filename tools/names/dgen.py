# Целые виды поля с разметкой «где войска» для лёгкой сети: кадры набора и свои сборки на полях записей
from gen import *; import gen,torch
from torch.utils.data import IterableDataset,DataLoader
SMALL=['skeleton','bat','goblin','spear_goblin','minion','barbarian','guard','royal_recruit','royal_hog','archer','ice_spirit','elite_barbarian']
def sided():
    s={}
    for d in sorted(os.listdir(SEG)):
        n=norm(d)
        for f in sorted(glob.glob(SEG+d+'/*.png')):
            a=cv2.imread(f,-1)
            if a is None or a.ndim!=3 or a.shape[2]!=4 or max(a.shape)>=330: continue
            m=re.search(r'_(\d)_',os.path.basename(f)); s.setdefault((n,int(m.group(1)) if m else -1),[]).append(cv2.cvtColor(a,cv2.COLOR_BGRA2RGBA))
    return s
def target(L):
    """L: (сторона, x, y) отметок -> мягкая карта 2x32x18 и вес."""
    t=np.zeros((2,32,18),np.float32)
    for s,x,y in L:
        ix=int(np.floor(x)); iy=int(np.floor(y))
        for b in range(iy-1,iy+2):
            for a in range(ix-1,ix+2):
                if 0<=a<18 and 0<=b<32: d=((a+.5-x)**2+(b+.5-y)**2); t[s,b,a]=max(t[s,b,a],np.exp(-d/.42) if (a,b)!=(ix,iy) else 1.)
    return t
class Views(IterableDataset):
    def __init__(s,seed): s.seed=seed
    def __iter__(s):
        global BG,MED,FL,SP
        w=torch.utils.data.get_worker_info(); r=np.random.default_rng(s.seed+(w.id if w else 0)*7919); init(0); BG,MED,FL,SP=gen.BG,gen.MED,gen.FL,gen.SP; SD=sided(); names=[n for n in CL if (n,0) in SD or (n,1) in SD]
        while 1:
            if r.random()<.5: yield s.real(r)
            else: yield s.made(r,SD,names)
    def out(s,im,L,r):
        im=np.clip(im.astype(np.float32)*r.uniform(.85,1.15,3)*r.uniform(.8,1.2)+r.uniform(-14,14),0,255).astype(np.uint8); fl=r.random()<.5; dx,dy=r.uniform(-6,6),r.uniform(-5,5); sx=r.uniform(.97,1.03); sy=r.uniform(.97,1.03)
        v=warp(im,dx,dy,sx,sy); cx=(M[0]+M[2])/2; cy=(M[1]+M[3])/2-TOP; Q=[]
        for sd,x,y in L:   # клетка до сдвига -> точка вида -> клетка сетки
            px=(x-9)*16.644*sx+cx+dx; py=(y-16)*13.359*sy+cy+dy; X=(px-33.5)/16.644; Y=(py-46.4)/13.359; Q.append((sd,18-X if fl else X,Y))
        if fl: A=np.float32([[-1,0,2*cx-0],[0,1,0]]); v=cv2.warpAffine(v,A,(368,489),borderMode=cv2.BORDER_REPLICATE)
        if r.random()<.25: v=cv2.GaussianBlur(v,(3,3),0)
        return torch.from_numpy(np.ascontiguousarray(v)),torch.from_numpy(target(Q))
    def real(s,r):
        f=FL[r.integers(len(FL))]; im=load(f); L=[(q[1] if q[1] in(0,1) else 1,tile(q)[0],tile(q)[1]-.65) for q in labels(f)]; return s.out(im,L,r)
    def made(s,r,SD,names):
        if r.random()<.75: im=MED[r.integers(len(MED))].copy()
        else: im=cv2.resize(BG[r.integers(len(BG))],(568,896)).copy()
        n=int(r.choice([0,1,2,4,6,8,11,15],p=[.04,.08,.12,.2,.2,.16,.12,.08])); L=[]; P=[]
        while len(P)<n:
            nm=str(r.choice(SMALL)) if r.random()<.45 else names[r.integers(len(names))]; sd=int(r.integers(2)); x,y=r.uniform(.4,17.6),r.uniform(1,31.6); k=int(r.choice([1,1,1,2,3])) if nm in SMALL else 1
            if P and r.random()<.35: x=np.clip(P[-1][2]+r.normal(0,1.3),.4,17.6); y=np.clip(P[-1][3]+r.normal(0,1.3),1,31.6)
            for _ in range(k): P.append((nm,sd,np.clip(x+(r.normal(0,.9) if k>1 else 0),.4,17.6),np.clip(y+(r.normal(0,.9) if k>1 else 0),1,31.7)))
        for nm,sd,x,y in sorted(P,key=lambda q:q[3]):
            pool=SD.get((nm,sd)) or SD.get((nm,1-sd)); sp=pool[r.integers(len(pool))]; sp=sp[:,::-1] if r.random()<.5 else sp; sp=tint(sp,r); sc=r.uniform(.88,1.1); cx=6+x*TW; by=64+y*TH; paste(im,sp,cx,by,sc,1 if r.random()>.05 else r.uniform(.45,.8)); top=by-sp.shape[0]*sc
            col=[(70,170,235),(220,40,90)][sd]; dk=[(45,65,105),(95,40,68)][sd]; k=r.random()
            if sd==1 or k<.6:   # над чужим значок всегда, над своим — после урона
                lv=np.zeros((17,15,4),np.uint8); lv[...,:3]=[(40,90,160),(150,15,45)][sd]; lv[1:-1,1:-1,:3]=[(60,130,205),(200,25,60)][sd]; lv[...,3]=255; cv2.putText(lv,str(int(r.integers(9,16))),(0,13),0,.42,(255,255,255,255),1); full=sd==1 and k<.4; wd=int(r.uniform(28,48)); fr=r.uniform(.03,1)
                X=int(cx if full else cx-wd/2); paste(im,lv,X,top-1,r.uniform(.95,1.1))
                if not full: a=im[max(0,int(top-14)):max(0,int(top-7)),max(0,X+8):X+8+wd]; a[:]=dk; im[max(0,int(top-14)):max(0,int(top-7)),max(0,X+8):int(X+8+wd*fr)]=col
            if r.random()<.10: paste(im,pick(SP['clock'],r),cx,by+r.uniform(-8,8),r.uniform(.8,1.1))
            L.append((sd,x,y-.65))
        for _ in range(int(r.choice([0,0,1,2]))): effects(im,r.uniform(30,540),r.uniform(80,850),r)
        return s.out(im,L,r)
if __name__=='__main__':
    import time; it=iter(Views(5)); t=time.time(); o=[next(it) for _ in range(40)]; print('мс на вид',(time.time()-t)/40*1000); W=[]
    for v,g in o[:10]:
        a=v.numpy().copy()
        for s_,b,c in zip(*np.nonzero(g.numpy()>=.999)): cv2.circle(a,(int(33.5+(c+.5)*16.644),int(46.4+(b+.5)*13.359)),7,[(0,255,255),(255,255,0)][s_],1)
        W.append(a)
    cv2.imwrite('/tmp/dv.png',cv2.cvtColor(np.vstack([np.hstack(W[:5]),np.hstack(W[5:])]),cv2.COLOR_RGB2BGR))
