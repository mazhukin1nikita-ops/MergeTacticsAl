# grass.py — настоящие розыгрыши со стримов на полях телефона: фон стрима вычитаем, войска и часики переносим на другую арену
import pickle,cv2,glob,os,subprocess,sys,numpy as np
sys.path.insert(0,'/home/claude/w/tw'); from plays import cut,LAY; r=np.random.default_rng(5); W='/home/claude/w/tw/'
def frames(v,lay,n,a,b):
    o=[]
    for t in np.linspace(a,b,n):
        q=subprocess.run(['ffmpeg','-loglevel','error','-ss','%.2f'%t,'-i',v,'-frames:v','1','-vf',LAY[lay]['vf'],'-f','rawvideo','-pix_fmt','bgr24','-'],capture_output=True).stdout
        if len(q)==540*1200*3: o.append(np.frombuffer(q,np.uint8).reshape(1200,540,3))
    return np.stack(o)
def pair(F):
    # половина соперника подсвечена красным, пока игрок держит карту: два фона
    m=F[:,330:480,60:480].reshape(len(F),-1,3).mean(1); red=m[:,2]-m[:,1]; q=np.sort(red); cut_=(np.percentile(q,15)+np.percentile(q,90))/2; a=F[red<cut_]; b=F[red>=cut_]; return [np.median(x,0).astype(np.uint8) for x in (a,b) if len(x)>=9]
def bgs():
    f='/tmp/bgs.pkl'
    if os.path.exists(f): return pickle.load(open(f,'rb'))
    U='/mnt/user-data/uploads/'; B=[]
    for v,l,a,b in ((U+'BEST_HOG_2_6_TOP_LADDER__.mp4','phone',10,3300),(W+'v/2960590833_2000.mp4','pad',10,1780),(W+'keep/2948150896_3000.mp4','pad',45,1780)): B+=pair(frames(v,l,140,a,b)); print(v[-30:],len(B),flush=True)
    pickle.dump(B,open(f,'wb')); return B
def grounds():
    o=[]
    A=np.float32([[30.889/29.268,0,6-6.588*30.889/29.268],[0,25./23.4934,64-138.6*25./23.4934]]); I=cv2.invertAffineTransform(A)
    L=[np.load(f) for f in sorted(glob.glob(W+'bg/b*.npy'))]*2+[m for m in np.load('/home/claude/w/net/med.npy')]
    for m in L: o.append(cv2.warpAffine(m[...,::-1],I,(540,1200),borderMode=cv2.BORDER_REPLICATE))
    return o
if __name__=='__main__':
    B=bgs(); G=grounds(); cv2.imwrite('/tmp/bgp.jpg',cv2.resize(np.hstack(B+G[:4]),None,fx=.35,fy=.35)); from data import load
    n_own=int(sys.argv[1]) if len(sys.argv)>1 else 30; X=[];Y=[];Z=[];N_=[]; bad=0; import collections; cnt=collections.Counter()
    for f in sorted(glob.glob(W+'l/*.py')):
        nm=os.path.basename(f)[:-3]
        if nm[0]=='b': continue
        L={}; exec(open(f).read(),L); Q=pickle.load(open(W+'p/%s.pkl'%nm,'rb'))['Q']; I=sorted((k for k,q in enumerate(Q) if q['s']==1),key=lambda k:Q[k]['on']); lab={}
        for key in ('RED','SK'):
            for l in L.get(key,'').split('\n'):
                z=l.split()
                for j in z[1:]: lab[I[int(j)]]=z[0]
        own={int(j):l.split()[0] for l in L.get('OWN','').split('\n') if l.strip() for j in l.split()[1:]}
        for k in r.permutation(len(Q)):
            q=Q[k]; c=lab.get(k) if q['s']==1 else own.get(q.get('card',-1))
            if c is None: continue
            cnt[(c,q['s'])]+=1
            if q['s']==0 and cnt[(c,0)]>n_own: continue
            P=[cut(b,q['x'],q['y']).astype(np.int16) for b in B]
            for p,t in zip(q['p'],q['tau']):
                if q['s']==0 and r.random()<.4: continue
                im=cv2.imdecode(np.frombuffer(p,np.uint8),1).astype(np.int16); d=[np.abs(im-b).max(2) for b in P]; i=int(np.argmin([np.median(x) for x in d])); D=d[i].astype(np.float32)
                if np.median(D)>16: bad+=1; continue
                # поправка общей яркости: подсветка бывает разной
                e=np.median((im-P[i]).reshape(-1,3)[(D<20).ravel()],0); D=np.abs(im-P[i]-e).max(2).astype(np.float32); a=np.clip((cv2.GaussianBlur(D,(3,3),0)-18)/26,0,1); a=cv2.morphologyEx(a,cv2.MORPH_CLOSE,np.ones((5,5))); a=cv2.GaussianBlur(a,(3,3),0)[...,None]
                for _ in range(2 if q['s']==1 else 1):
                    g=G[r.integers(len(G))]; h=cut(g,q['x'],q['y']) if r.random()<.6 else cut(g,r.uniform(1,17),r.uniform(3,30)); h=h.astype(np.float32)
                    if r.random()<.25: h=h*.72+np.array((60,80,235))*.28*r.uniform(.5,1.2)
                    X.append(np.clip(im*a+h*(1-a),0,255).astype(np.uint8)); Y.append(c); Z.append(q['s']); N_.append(nm)
    X=np.stack(X); print(X.shape,'пропущено',bad,'карт',len(set(Y))); np.save(W+'GX.npy',X); np.save(W+'GY.npy',np.array(Y)); np.save(W+'GS.npy',np.array(Z)); np.save(W+'GN.npy',np.array(N_)); I=r.choice(len(X),98,False); S=[cv2.putText(X[i].copy(),Y[i][:14],(2,124),0,.42,(255,255,255),1) for i in I]; cv2.imwrite('/tmp/grass.jpg',np.vstack([np.hstack(S[i:i+14]) for i in range(0,98,14)]))
