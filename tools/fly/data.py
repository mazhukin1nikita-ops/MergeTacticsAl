import cv2,numpy as np,glob
W='/home/claude/w/'
B21={32:[(112,30)],33:[(83,95)],66:[(115,28)],67:[(85,92)],109:[(96,45),(153,45)],110:[(65,173),(183,176)],144:[(150,42)],145:[(174,119)],165:[(130,30)],166:[(155,58)],167:[(190,205)]}
R4={10:[(102,40)],11:[(66,168)],61:[(128,27)],62:[(160,70)],63:[(183,228)],110:[(137,28)],111:[(172,108)],134:[(132,30)],135:[(147,32)],136:[(180,150)]}
def full(p): return p[0]*540/250,110+p[1]*690/320
S=.5687; X0=-52.; Y0=57.
def view(im):
    M=np.float32([[S,0,-X0*S],[0,S,-Y0*S]])
    im=cv2.copyMakeBorder(im,0,0,60,60,cv2.BORDER_REPLICATE)
    c=im[57:917, 8:655]; return cv2.resize(c,(368,489),interpolation=cv2.INTER_AREA)
def v(p): x,y=full(p); return (x-X0)*S,(y-Y0)*S
def real(rec,D):
    out=[]
    for f,l in D.items(): out.append((view(cv2.imread(W+'%s/f_%04d.jpg'%(rec,f))),[v(p) for p in l],f))
    return out
