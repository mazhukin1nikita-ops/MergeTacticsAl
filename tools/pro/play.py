# Ходы игрока из видео: рука по картинкам карт, место — по подписи с каплей эликсира над картой.
import cv2,numpy as np,sys,pickle,re,time
sys.path.insert(0,'/home/claude/w/eye')
from ev import N,ort
v=sys.argv[1]; FPS=10
so=ort.SessionOptions(); so.intra_op_num_threads=1; S=ort.InferenceSession(N+'models/card_embedder.onnx',so,providers=['CPUExecutionProvider']); z=np.load(N+'models/card_embeddings.npz'); names=[str(x) for x in z['names']]; V=z['vectors']
T=ort.InferenceSession(N+'models/timer_digits.onnx',so,providers=['CPUExecutionProvider'])
DK=dict(a=['goblin_drill','knight','giant_snowball','void','bomber','fire_spirit','skeletons','cannon'],b=['knight','little_prince','tesla','graveyard','poison','skeletons','ice_spirit','barbarian_barrel'])[v]+['blank']
I=[[i for i,n in enumerate(names) if n.replace('_ev1','')==c] for c in DK]
# панель: ширина карты 73, шаг 77.5, верх 592, низ 680 (кадр 1280x720)
SL=[(209+int(77.5*i),594,209+int(77.5*i)+72,678) for i in range(4)]; NX=(142,667,172,704)
def emb(cr): return S.run(None,{'images':np.stack([cv2.resize(c,(56,72),interpolation=cv2.INTER_AREA) for c in cr])})[0]
cap=cv2.VideoCapture('/home/claude/w/vid/%s.mp4'%v); out=[]; k=-1; t0=time.time()
while 1:
    k+=1
    if k%3: 
        if not cap.grab(): break
        continue
    ok,f=cap.read()
    if not ok: break
    g=cv2.cvtColor(f[:,:640],cv2.COLOR_BGR2RGB); e=emb([g[b:d,a:c] for a,b,c,d in SL+[NX]]); s=np.array([[max((V[i]@x) for i in ii) for ii in I] for x in e])
    tm=np.zeros((1,40,64,3),np.uint8); c=cv2.resize(g[1:43,522:588],(64,37),interpolation=cv2.INTER_AREA); tm[0,:37]=c; p=T.run(None,{'images':tm})[0][0]
    # капли: насыщенный пурпур на поле
    q=g[:560,130:510].astype(np.int16); m=((q[...,0]>150)&(q[...,2]>150)&(q[...,1]<70)&(abs(q[...,0]-q[...,2])<70)).astype(np.uint8); n,_,st,ce=cv2.connectedComponentsWithStats(m)
    bl=[(int(ce[i][0])+130,int(ce[i][1]),int(st[i][2]),int(st[i][3]),int(st[i][4])) for i in range(1,n) if st[i][4]>60]
    out.append((k/30,s.astype(np.float16),p.argmax(-1),bl))
    if len(out)%2000==0: print(len(out),'%.0f с'%(time.time()-t0),flush=True)
pickle.dump((DK,out),open('/home/claude/w/vid/%s.pkl'%v,'wb')); print('готово',len(out))
