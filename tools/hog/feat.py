# 90 признаков сети «Мастера» из записанных боёв: по снимку на решение, итог — как в настоящем бою. python3 feat.py часть… 
import sys,os,numpy as np; sys.path.insert(0,'/home/claude/w/relog'); from dt import D,E,V
R='/home/claude/w/relog/out2/'; O='/home/claude/w/hog/f/'; os.makedirs(O,exist_ok=True)
U={l.split()[0]:[float(x) for x in l.split()[1:]] for l in open('/home/claude/w/hog/units.txt')}
IX={'U':{},'S':{}}; T=np.zeros((len(V)+1,9),np.float32); T[:,0]=-1; AREA=np.zeros(len(V)+1,np.int8)
for l in open('/home/claude/w/own/names_own.txt'):
    z=l.split()
    if z[0]=='U' and z[1] in U: T[int(z[2])]=U[z[1]]
    if z[0]=='S': AREA[int(z[2])]=2 if z[1]=='graveyard' else 1
H26=[V.index(x) for x in 'HogRider Musketeer IceGolemite IceSpirits Skeletons Cannon Fireball Log'.split()]
def feats(h,e):
    B=len(h); F=np.zeros((B,90),np.float32); n=h['n'].astype(np.int64); bi=np.repeat(np.arange(B),n); st=np.cumsum(n)-n; ix=np.arange(n.sum())-np.repeat(st,n)+np.repeat(h['off'].astype(np.int64),n); r=e[ix]
    tw=h['tow']/255.  # король, левая, правая: свои, потом чужие
    for k in (0,1): o=k*3; F[:,k*5]=tw[:,o+1]; F[:,k*5+1]=tw[:,o+2]; F[:,k*5+2]=tw[:,o+1]>0; F[:,k*5+3]=tw[:,o+2]>0; F[:,k*5+4]=tw[:,o]
    t=h['t']/20.; F[:,10]=np.clip(h['free']/1000.,0,10)/10; F[:,11]=np.clip(h['foe']/1000.,0,10)/10; F[:,12]=t/300; F[:,13]=t>=120; F[:,14]=t>=180; F[:,15]=(h['cr'][:,0].astype(float)-h['cr'][:,1])/3; F[:,16]=np.maximum(0,(t-240)/60)
    kind=r['f']&7; side=(r['f']>>3)&1; c=np.minimum(r['c'].astype(np.int64),len(V)); a=T[c]; ok=(kind==1)&(a[:,0]>=0); q=ok; i=bi[q]; a=a[q]; s=side[q].astype(np.int64); x=r['x'][q]/1000.; y=32-r['y'][q]/1000.; hp=r['hp'][q]/255.
    v=a[:,0]*(.3+.7*hp)/5; lane=(x>=9).astype(np.int64); bd=a[:,1]>0; add=lambda j,m,w: np.add.at(F,(i[m],j[m] if np.ndim(j) else np.full(m.sum(),j)),w[m])
    add(66+s,bd,v); add(68+s*2+lane,bd,v); add(72+s,bd&(a[:,2]>0),v); m=~bd
    z=np.where(y<10,0,np.where(y<16,1,np.where(y<22,2,3))); cl=np.where(a[:,4]>0,0,np.where(a[:,5]>0,1,2)); add(17+s*24+lane*12+z*3+cl,m,v); add(74+s*2+lane,m&(a[:,3]>0),v); add(78+s*2+lane,m&(a[:,2]>0),v); add(84+s,m&(a[:,6]>0),v)
    ar=AREA[c]; q=kind==4; g=q&(ar==2); np.add.at(F,(bi[g],86+side[g]),np.clip(r['left'][g]/90.,0,1)); g=q&(ar==1); np.add.at(F,(bi[g],88+side[g]),.5)
    return F
if __name__=='__main__':
    for k in map(int,sys.argv[1:]):
        h=np.memmap(R+'%d.h'%k,D,'r'); e=np.memmap(R+'%d.e'%k,E,'r'); rng=np.random.default_rng(k)
        own=np.concatenate([h['hand'],h['next'][:,None],h['queue']],1); hog=(np.isin(own,H26).sum(1)>=7)
        keep=(h['q']>=1)&(hog|(rng.random(len(h))<.22)); I=np.nonzero(keep)[0]; X=[]
        for a in range(0,len(I),40000): X.append(feats(np.asarray(h[I[a:a+40000]]),e).astype(np.float16))
        X=np.concatenate(X); y=np.sign(h['res'][I].astype(int)-4)*.5+.5; np.savez(O+'%d.npz'%k,X=X,y=y.astype(np.float32),id=h['id'][I],hog=hog[I],act=h['act'][I]); print(k,len(I),'Хог',int(hog[I].sum()),'побед %.3f'%y.mean(),flush=True)
