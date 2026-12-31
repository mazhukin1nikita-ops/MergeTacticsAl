# plays.py видео часики.txt вид выход.npz [с] — розыгрыши карт: вырезки вокруг часиков в разные доли секунды и карта из своей руки
import cv2,sys,glob,os,subprocess,numpy as np,collections
LAY={'pad':dict(vf='scale=941:1104:flags=bicubic,pad=941:1200:0:68,crop=540:1200:220:0',raw=(614,720),slots=[(245,636),(320,636),(395,636),(471,636)],w=70,fps=4),
     'phone':dict(vf='scale=540:1170:flags=bicubic,pad=540:1200:0:4,crop=540:1200',raw=(394,854),slots=[(122,762),(196,762),(271,762),(345,762)],w=67,fps=4)}
AX,AY,TW,TH=6.588,138.6,29.268,23.4934; P=128
def tpl(w):
    T=[]
    for f in sorted(glob.glob('/tmp/karty/*.jpg')+glob.glob('/home/claude/w/tw/arts/*.png')):
        a=cv2.imread(f); a=cv2.cvtColor(a,cv2.COLOR_BGR2GRAY); h0,w0=a.shape
        if '/karty/' in f: a=a[8:110,14:130]; k=w/150*1.0
        else: k=1.
        T.append((os.path.basename(f).split('.')[0].split('~')[0],a,k))
    return T
def cut(im,x,y):
    cx=AX+x*TW; cy=AY+y*TH; M=np.float32([[P/190,0,P/2-cx*P/190],[0,P/190,P*125/190-cy*P/190]]); return cv2.warpAffine(im,M,(P,P),flags=cv2.INTER_AREA,borderMode=cv2.BORDER_CONSTANT)
def cluster(fn,fps):
    L=[]
    for l in open(fn):
        i,s,x,y,d=l.split(); i=int(i); s=int(s); x=float(x); y=float(y); d=float(d)
        q=next((q for q in reversed(L) if q['s']==s and abs(q['x']-x)<.7 and abs(q['y']-y)<.7 and i-q['last']<=.8*fps and d>=q['d'][-1]-.12),None)
        if q: q['last']=i; q['d'].append(d); q['i'].append(i)
        else: L.append(dict(s=s,x=x,y=y,last=i,d=[d],i=[i]))
    o=[]
    for q in L:
        part=[(i,d) for i,d in zip(q['i'],q['d']) if d<.97]
        if not part or len(q['i'])<2 or (q['last']-q['i'][0])/fps>2.4: continue
        q['on']=float(np.median([i/fps-d*1.27 for i,d in part])); o.append(q)
    return o
if __name__=='__main__':
    v,dl,lay,out=sys.argv[1:5]; L=LAY[lay]; fps=L['fps']; Q=cluster(dl,fps); W,H=L['raw']; T=tpl(L['w']); need={}; hands={}
    for k,q in enumerate(Q):
        f0=q['on']*fps
        for i in range(int(np.ceil(f0+.3*fps)),int(f0+2.3*fps)+1): need.setdefault(i,[]).append(k)
        for i in list(range(int(f0-1.75*fps),int(f0+1.8*fps)+1)): hands[i]=None
        q['p']=[]; q['tau']=[]
    a=subprocess.Popen(['ffmpeg','-loglevel','error','-i',v]+(['-vf','fps=%d,%s'%(fps,L['vf'])])+['-f','rawvideo','-pix_fmt','bgr24','-'],stdout=subprocess.PIPE); i=0
    while True:
        b=a.stdout.read(540*1200*3)
        if len(b)<540*1200*3: break
        if i in need:
            im=np.frombuffer(b,np.uint8).reshape(1200,540,3)
            for k in need[i]: q=Q[k]; q['p'].append(cut(im,q['x'],q['y'])); q['tau'].append(i/fps-q['on'])
        i+=1
    a.wait(); a=subprocess.Popen(['ffmpeg','-loglevel','error','-i',v,'-vf','fps=%d'%fps,'-f','rawvideo','-pix_fmt','gray','-'],stdout=subprocess.PIPE); i=0; cache={}; w=L['w']
    TT=[(n,[cv2.resize(g,None,fx=k*z,fy=k*z,interpolation=cv2.INTER_AREA) for z in ((.94,1.,1.06) if k!=1. else (1.,))]) for n,g,k in T]; slots=[]
    while True:
        b=a.stdout.read(W*H)
        if len(b)<W*H: break
        if i in hands:
            g=np.frombuffer(b,np.uint8).reshape(H,W); r=[]
            for (x,y) in L['slots']:
                s=g[y-int(w*.85):y+int(w*.75),x-int(w*.62):x+int(w*.62)]; key=(cv2.resize(s,(9,9),interpolation=cv2.INTER_AREA)//10).tobytes()
                if key not in cache:
                    if s.std()<14: cache[key]=('',0.)
                    else:
                        m=[(max(cv2.matchTemplate(s,t,cv2.TM_CCOEFF_NORMED).max() for t in ts),n) for n,ts in TT]; m.sort(reverse=True); cache[key]=(m[0][1] if m[0][0]>.62 else '?',float(m[0][0]))
                        if m[0][0]<=.62: slots.append((i,x,y,s.copy()))
                r.append(cache[key][0])
            hands[i]=r
        i+=1
    out_=[]
    for q in Q:
        f0=q['on']*fps; pre=collections.Counter(n for i in range(int(f0-1.7*fps),int(f0-.2*fps)+1) for n in set(hands.get(i) or []) if n); post=collections.Counter(n for i in range(int(np.ceil(f0+.25*fps)),int(f0+1.5*fps)+1) for n in set(hands.get(i) or []) if n)
        gone=[n for n,c in pre.items() if c>=2 and post[n]<=1]; q['own']=gone[0] if q['s']==0 and len(gone)==1 else ('|'.join(gone) if q['s']==0 else ''); q['pre']=dict(pre); q['post']=dict(post)
    np.savez_compressed(out,p=np.array([np.stack(q['p']) if q['p'] else np.zeros((0,P,P,3),np.uint8) for q in Q],dtype=object),tau=np.array([np.array(q['tau']) for q in Q],dtype=object),meta=np.array([(q['s'],q['x'],q['y'],q['on'],q['own']) for q in Q],dtype=object),slots=np.array(slots[:400],dtype=object))
    print(out,'розыгрышей',len(Q),'своих',sum(q['s']==0 for q in Q),'с именем',sum(q['s']==0 and q['own']!='' and '|' not in q['own'] for q in Q),'неузнанных картинок',len(slots)); 
    for q in Q[:40]: print('%.1f %s %.1f,%.1f %s'%(q['on'],'соп' if q['s'] else 'мой',q['x'],q['y'],q['own']) if len(sys.argv)>5 else '',end='; ')
