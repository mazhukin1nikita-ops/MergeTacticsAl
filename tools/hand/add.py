import io,contextlib,sys
with contextlib.redirect_stdout(io.StringIO()): from h import *
NEW={(0,2,2):'barbarian_king',(6,1,1):'ronin',(4,0,1):'minion_giant'}
top=s.argmax(1); real=lambda i: NEW.get(k[i]) or N[top[i]]
W=[]
for i,q in enumerate(k):
    if q==(0,3,1) or N[top[i]]=='blank' and q not in NEW: continue
    if q in NEW or s[i].max()<.80: W.append(i)
E=[]
for i in W:
    p=o[i].copy()
    if k[i]==(0,2,2):
        # Розовый значок «усилено» закрывает угол карты: закрашиваем его соседними цветами.
        m=np.zeros(p.shape[:2],np.uint8); m[0:150,168:]=255; p=cv2.inpaint(p,m,7,cv2.INPAINT_TELEA); cv2.imwrite('/tmp/bk.png',p[:,:,::-1])
    e=emb([p])[0]; E.append(e); v=np.array([emb([x])[0]@e for j,x in enumerate(o) if j!=i]); near=int(np.argsort(-v)[0]); near=near if near<i else near+1
    print(real(i),'было %.2f'%s[i].max(),'ближайшая чужая карта',real(near),'%.2f'%v.max(),'| ближайшая чужая картинка',max(((float(M[j]@e),N[j]) for j in range(len(N)) if N[j].replace('_ev1','').replace('_hero','')!=real(i))))
if len(sys.argv)>1:
    L=open(A+'cards_vec.txt').read().rstrip('\n'); L+=''.join('\n'+real(i)+' '+' '.join('%.4f'%x for x in e) for i,e in zip(W,E)); open(A+'cards_vec.txt','w').write(L+'\n')
