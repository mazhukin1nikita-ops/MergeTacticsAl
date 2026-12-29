# Склеивает две сети оценки в одну: ответ — их среднее. python3 duo.py а.txt б.txt выход.txt
import sys,numpy as np
def rd(f):
    t=open(f).read().split(); l=int(t[0]); z=[int(x) for x in t[1:1+l]]; p=1+l; dr=float(t[p]); p+=1; a=np.array(t[p:],float); m=a[:90]; s=a[90:180]; p=180; W=[];B=[]
    for i in range(l-1): n=z[i]*z[i+1]; W.append(a[p:p+n].reshape(z[i],z[i+1])); p+=n; B.append(a[p:p+z[i+1]]); p+=z[i+1]
    # нормировку прячем в первый слой
    B[0]=B[0]-(m*s)@W[0]; W[0]=W[0]*s[:,None]; return z,dr,W,B
za,da,A,Ba=rd(sys.argv[1]); zb,db,C,Bb=rd(sys.argv[2]); n=len(A); W=[];B=[]
for i in range(n):
    if i==0: w=np.concatenate([A[0],C[0]],1)
    else: w=np.zeros((A[i].shape[0]+C[i].shape[0],A[i].shape[1]+C[i].shape[1])); w[:A[i].shape[0],:A[i].shape[1]]=A[i]; w[A[i].shape[0]:,A[i].shape[1]:]=C[i]
    b=np.concatenate([Ba[i],Bb[i]])
    if i==n-1: w=w.sum(1,keepdims=True)*.5; b=np.array([b.mean()])
    W.append(w);B.append(b)
z=[90]+[w.shape[1] for w in W]; f=lambda a:' '.join('%.6g'%v for v in np.ravel(a)); open(sys.argv[3],'w').write(' '.join(map(str,[len(z)]+z))+'\n%.5f\n'%((da+db)/2)+f(np.zeros(90))+'\n'+f(np.ones(90))+'\n'+'\n'.join(f(W[i])+'\n'+f(B[i]) for i in range(n))+'\n'); print(z,(da+db)/2)
