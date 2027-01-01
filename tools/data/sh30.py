import sys,cv2,numpy as np; sys.path.insert(0,'/tmp')
from lab30 import *
def crop(im,x,y,r=46):
    X=int(6.588+x*29.268); Y=int(138.6+y*23.4934); im=cv2.copyMakeBorder(im,60,60,60,60,cv2.BORDER_REPLICATE); return im[Y+60-r-12:Y+60+r-12,X+60-r:X+60+r]
def sheet(R,out,n=14):
    T=[]
    for i,(b,f,t,s,x,y,mk,nn,lb) in enumerate(R):
        c=crop(cv2.imread('/home/claude/w/%s/f_%04d.jpg'%(b,f)),x,y); c=cv2.resize(c,(138,138)); 
        for k,(tx,col) in enumerate(((nn[:12],(0,0,255) if s else (255,80,0)),(lb[:12],(0,255,255)))): cv2.putText(c,tx,(2,12 if k==0 else 134),0,.42,(0,0,0),3); cv2.putText(c,tx,(2,12 if k==0 else 134),0,.42,col,1)
        cv2.putText(c,str(i),(108,26),0,.45,(0,0,0),3); cv2.putText(c,str(i),(108,26),0,.45,(255,255,255),1); T.append(c)
    T+=[np.zeros((138,138,3),np.uint8)]*(-len(T)%n); cv2.imwrite(out,np.vstack([np.hstack(T[i:i+n]) for i in range(0,len(T),n)]),[1,88])
if __name__=='__main__':
    A=[(b,)+r for b in LIM for r in label(b)]; W=[r for r in A if r[8]!='none' and r[7]!=r[8]]; N=[r for r in A if r[8]=='none']
    import pickle; pickle.dump((A,W,N),open('/tmp/lab30.pkl','wb')); print(len(W),len(N)); sheet(W,'/tmp/w30.jpg'); sheet(N[:154],'/tmp/n30a.jpg'); sheet(N[154:308],'/tmp/n30b.jpg'); sheet(N[308:],'/tmp/n30c.jpg')
