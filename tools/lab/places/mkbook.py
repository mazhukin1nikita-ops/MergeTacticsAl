# книга мест: для каждой атаки, мига и карты — сколько капель даёт каждая клетка своей половины по судье
import numpy as np,glob,struct,sys
from collections import defaultdict
UN=dict(royal_giant='RoyalGiant',mega_knight='MegaKnight',royal_hogs='RoyalHog',giant_skeleton='GiantSkeleton',valkyrie='Valkyrie',mini_pekka='MiniPekka',barbarian_king='BarbarianKing',firecracker='Firecracker',wizard='Wizard',witch='Witch',knight='Knight',princess='Princess',xbow='Xbow',goblin_gang='Goblin_Stab',skeleton_army='Skeleton',archers='Archer',bats='Bat',goblin_giant='GoblinGiant',sparky='ZapMachine',dark_prince='DarkPrince',elite_barbarians='AngryBarbarian',electro_wizard='ElectroWizard',hog='HogRider',balloon='Balloon',pekka='Pekka',goblin_barrel='BarrelGoblin')
CARDS='knight cannon musketeer ice_golem ice_spirit skeletons'.split()
B={};H=defaultdict(dict)
for f in glob.glob('/tmp/book_[01].txt'):
    for l in open(f):
        z=l.split()
        if len(z)<9: continue
        k=(z[0],z[1],int(z[2]))
        if z[3]=='-': B[k]=tuple(map(float,z[5:11]))
        else: H[k][(int(z[3]),int(z[4]))]=tuple(map(float,z[5:9]))
def val(v,b): return 10*((b[0]-v[0])+(v[1]-b[1]))+.5*v[2]-.5*(v[3]-b[3])
M={}
for k,h in H.items():
    a=np.full((17,18),np.nan)
    for (x,y),v in h.items(): a[y-15,x]=val(v,B[k])
    M[k]=a
if __name__=='__main__':
    T=[t for t in UN if any(k[0]==t for k in M)]; out=bytearray(); out+=struct.pack('>BBB',len(T),len(CARDS),6)
    for t in T: n=UN[t].encode(); out+=bytes([len(n)])+n
    for c in CARDS: n=c.encode(); out+=bytes([len(n)])+n
    miss=0
    for t in T:
        for p in range(6):
            b=B.get((t,CARDS[0],p)); out+=struct.pack('>bb',int(round(b[4]*5)) if b else -1,int(round(b[5]*4)) if b else -1)
            for c in CARDS:
                a=M.get((t,c,p))
                if a is None: miss+=1; out+=bytes([128])*306; continue
                # сглаживаем: попасть точно в клетку телефон не всегда может, и чужое войско стоит не ровно там
                q=np.where(np.isnan(a),-9,a); w=np.zeros_like(q); s=np.zeros_like(q)
                for dy in(-1,0,1):
                    for dx in(-1,0,1):
                        g=(1 if dy==0 else .5)*(1 if dx==0 else .5); S=np.full_like(q,np.nan); ys=slice(max(0,dy),17+min(0,dy)); yt=slice(max(0,-dy),17+min(0,-dy)); xs=slice(max(0,dx),18+min(0,dx)); xt=slice(max(0,-dx),18+min(0,-dx)); S[yt,xt]=a[ys,xs]; m=~np.isnan(S); s[m]+=g*S[m]; w[m]+=g
                r=np.where(np.isnan(a),np.nan,s/np.maximum(w,1e-6)); out+=bytes(int(np.clip(round(v*5),-126,126))&255 if v==v else 128 for v in r.ravel())
    open(sys.argv[1],'wb').write(out); import zlib; print('атак',len(T),'нет карт',miss,'байт',len(out),'в архиве',len(zlib.compress(bytes(out),9)))
