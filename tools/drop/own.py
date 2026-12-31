# own.py видео часики.txt вид выход_без_расширения — свои карты: место в руке, которое опустело к моменту часиков; лист кучек для подписи
import sys,subprocess,cv2,numpy as np,collections,pickle
from plays import LAY,cluster,cut; from hand import Hand
v,dl,lay,out=sys.argv[1:5]; L=LAY[lay]; fps=L['fps']; W,H=L['raw']; Q=cluster(dl,fps); h=Hand(L['slots'],L['w']); w=L['w']
a=subprocess.Popen(['ffmpeg','-loglevel','error','-i',v,'-vf','fps=%d'%fps,'-f','rawvideo','-pix_fmt','bgr24','-'],stdout=subprocess.PIPE); S=[]; E=[]; need=set(); fi=-1
for q in Q:
    if q['s']==0: f0=int(q['on']*fps); need|=set(range(f0-20,f0+9))
while True:
    b=a.stdout.read(W*H*3)
    if len(b)<W*H*3: break
    fi+=1
    if fi not in need: S.append([-1]*4); E.append([False]*4); continue
    im=np.frombuffer(b,np.uint8).reshape(H,W,3); g=cv2.cvtColor(im,cv2.COLOR_BGR2GRAY); r=[]; e=[]
    k=h.read(g,im)
    for (x,y),c in zip(L['slots'],k):
        z=im[y-int(w*.45):y+int(w*.2),x-int(w*.3):x+int(w*.3)].reshape(-1,3).astype(int); m=z.mean(0); sat=(z.max(1)-z.min(1)).mean(); empty=m[0]>105 and m[2]<45 and m[0]-m[2]>85 and z[:,0].std()<32
        e.append(bool(empty)); r.append(-2 if empty else c)   # -2 пусто, -3 серая
    S.append(r); E.append(e)
a.wait(); E=np.array(E); S=np.array(S); n=len(S); iv=[]
for s in range(4):
    i=0
    while i<n:
        if E[i,s]:
            j=i
            while j+1<n and (E[j+1,s] or (j+2<n and E[j+2,s])): j+=1
            pre=[c for c in S[max(0,i-int(2.5*fps)):i,s] if c>=0]; iv.append([s,i,j,collections.Counter(pre).most_common(1)[0][0] if pre else -1,None]); i=j+1
        else: i+=1
own=0; ok=0
for q in sorted((q for q in Q if q['s']==0),key=lambda q:q['on']):
    f=q['on']*fps; own+=1; c=[z for z in iv if z[4] is None and z[1]-1.2<=f+.35*fps and z[2]+1.5>=f-.3*fps and z[2]-f<2.6*fps]
    c.sort(key=lambda z:abs(z[2]-(f+.4*fps)))
    q['card']=-1
    if c: c[0][4]=1; q['card']=int(c[0][3]); ok+=q['card']>=0
use=collections.Counter(q['card'] for q in Q if q['s']==0 and q['card']>=0); N=h.names(); o=[]
for i,k in use.most_common(): z=cv2.resize(h.im[i],(130,138)); cv2.putText(z,'%s %.2f'%(N[i][0][:13],N[i][1]),(1,12),0,.42,(0,255,255),1); cv2.putText(z,'%d:%d'%(i,k),(1,134),0,.5,(255,255,0),2); o.append(z)
while len(o)%12 or not o: o.append(np.zeros((138,130,3),np.uint8))
cv2.imwrite(out+'_cards.jpg',np.vstack([np.hstack(o[i:i+12]) for i in range(0,len(o),12)])); pickle.dump(dict(Q=Q,use=use,names=N,im={i:h.im[i] for i in use},vec={i:h.C[i] for i in use}),open(out+'.pkl','wb')); print(out,'кадров',n,'розыгрышей',len(Q),'своих',own,'с картой',ok,'картинок',len(use),'соперника',len(Q)-own)
if len(sys.argv)>5:
    for q in sorted((q for q in Q if q['s']==0),key=lambda q:q['on']): f=int(round(q['on']*fps)); print('%.1f f%d карта %d'%(q['on'],f,q['card']),[' '.join('%3d'%S[i,s] if 0<=i<n else '  .' for i in range(f-7,f+6)) for s in range(4)])
