"""Из пакетов роликов — чистые кадры поля (284x448, без жёлтой рамки) и вырезки войск с настоящим фоном. frames.py папка_набора папка_выхода [часть всего]
Снимок «best» покрывает квадрат 1,8*(большая сторона рамки + 16) точек кадра 568x896: им закрываем рамку, нарисованную на кадре."""
import sys,os,json,glob,tarfile,numpy as np,cv2
P=98; WIN=72/110.; dec=lambda b:cv2.imdecode(np.frombuffer(b,np.uint8),1); cv2.setNumThreads(1)
def dhash(g): s=cv2.resize(g,(9,8),interpolation=cv2.INTER_AREA).astype(int); return int(''.join('1' if v else '0' for v in (s[:,1:]>s[:,:-1]).ravel()),2)
def paste(z,c,b):
    """Вклеивает снимок c в кадр z (568x896); возвращает, насколько края совпали."""
    m=max(b[2]-b[0],b[3]-b[1]); s=int(round(1.8*(m+16))); x=int(round((b[0]+b[2])/2-s/2)); y=int(round((b[1]+b[3])/2-s/2)); q=cv2.resize(c,(s,s),interpolation=cv2.INTER_AREA if s<c.shape[0] else cv2.INTER_LINEAR)
    X0,Y0,X1,Y1=max(0,x),max(0,y),min(568,x+s),min(896,y+s)
    if X1-X0<8 or Y1-Y0<8: return -1.
    a=z[Y0:Y1,X0:X1]; n=q[Y0-y:Y1-y,X0-x:X1-x]; k=np.zeros(a.shape[:2],bool); k[:6]=k[-6:]=True; k[:,:6]=k[:,-6:]=True; u,w=a[k].astype(np.float32).ravel(),n[k].astype(np.float32).ravel(); r=float(np.corrcoef(u,w)[0,1]) if u.std()>1 and w.std()>1 else 1.
    if r>.6: z[Y0:Y1,X0:X1]=n
    return r
def inpaint(z,b):
    m=np.zeros(z.shape[:2],np.uint8); cv2.rectangle(m,(int(b[0]),int(b[1])),(int(b[2]),int(b[3])),255,7); return cv2.inpaint(z,m,4,cv2.INPAINT_TELEA)
def main(R,O,part,parts):
    os.makedirs(O,exist_ok=True); F=open(O+'/frames_%d.bin'%part,'wb'); X=open(O+'/patch_%d.bin'%part,'wb'); FI=[];XI=[]; st=dict(вклеено=0,закрашено=0,пусто=0)
    for f in sorted(glob.glob(R+'/bundles/*.tar'))[part::parts]:
        v=os.path.basename(f)[:-4]; T=tarfile.open(f); tr=json.load(T.extractfile(v+'/tracks.json'))['tracks']; done={}
        for x in tr:
            q=x['boxes'][x['best']]; b=q['xyxy']; p=q['path'].split('/'); fr=p[-2]+'_'+p[-1].rsplit('.',1)[0]
            try: z=dec(T.extractfile('%s/ctx/%d.jpg'%(v,x['id'])).read()); c=dec(T.extractfile('%s/crops/%d_best.jpg'%(v,x['id'])).read())
            except KeyError: st['пусто']+=1; continue
            z=cv2.resize(z,(568,896),interpolation=cv2.INTER_CUBIC); r=paste(z,c,b)
            if r<=.6: z=inpaint(z,b); st['закрашено']+=1
            else: st['вклеено']+=1
            cx,cy=(b[0]+b[2])/2,b[3]-42.25; h=P/WIN/2; M=np.float32([[WIN,0,P/2-cx*WIN],[0,WIN,P/2-cy*WIN]]); X.write(cv2.warpAffine(cv2.GaussianBlur(z,(0,0),.55),M,(P,P),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT)[:,:,::-1].tobytes())
            w=cv2.getRectSubPix(z,(max(8,int(b[2]-b[0])),max(8,int(b[3]-b[1]))),((b[0]+b[2])/2,(b[1]+b[3])/2)); XI.append((v,x['id'],fr,round(r,3),dhash(cv2.cvtColor(w,cv2.COLOR_BGR2GRAY))))
            if fr not in done:
                e=cv2.imencode('.jpg',cv2.resize(z,(284,448),interpolation=cv2.INTER_AREA),[1,93])[1].tobytes(); done[fr]=1; FI.append((v,fr,F.tell(),len(e),dhash(cv2.cvtColor(z,cv2.COLOR_BGR2GRAY)))); F.write(e)
        print(v,len(tr),'кадров',len(done),flush=True)
    F.close(); X.close(); json.dump(dict(frames=FI,patch=XI),open(O+'/idx_%d.json'%part,'w')); print('готово',st,len(FI),len(XI))
if __name__=='__main__': main(sys.argv[1].rstrip('/'),sys.argv[2],int(sys.argv[3]) if len(sys.argv)>3 else 0,int(sys.argv[4]) if len(sys.argv)>4 else 1)
