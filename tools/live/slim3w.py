import pickle,sys,time,numpy as np
from slim import *
def ten(name,a): a=np.asarray(a,np.float32); return ld(5,b''.join(vi(8)+vi(int(d)) for d in a.shape)+vi(2<<3)+vi(1)+ld(8,name.encode())+ld(9,a.tobytes()))
def ld(f,b): return vi(f<<3|2)+vi(len(b))+b
def attr(k,v): return ld(5,ld(1,k.encode())+b''.join(vi(8<<3)+vi(x) for x in v)+vi(20<<3)+vi(7))
def node(op,i,o,**k): return ld(1,b''.join(ld(1,x.encode()) for x in i)+b''.join(ld(2,x.encode()) for x in o)+ld(3,('mt_'+o[0]).encode())+ld(4,op.encode())+b''.join(attr(a,b) for a,b in k.items()))
def build(dst,B1,A1,c1,B2,A2,c2):
    b,g,rest=model(A); C1='/model/fuse/fuse.0/Conv_output_0'; O=b''; r1,r2=B1.shape[1],B2.shape[1]; dead={'onnx::Conv_708','onnx::Conv_709','model.fuse.3.weight','model.fuse.3.bias'}; dead|={x+'__fp16' for x in dead}
    def two(x,o,t): return node('Conv',[x,t+'a'],[t+'m'],kernel_shape=[3,3],pads=[1,1,1,1],strides=[1,1])+node('Conv',[t+'m',t+'b',t+'c'],[o],kernel_shape=[1,1])
    for f,w,v,r in fields(g):
        if f==1:
            d={}; [d.setdefault(a,[]).append(c) for a,_,c,_ in fields(v)]; o=d[2][0].decode()
            if o==C1: O+=two(Xn,C1,'mt_s1'); continue
            if o==Yn: O+=two(Hn,Yn,'mt_s2'); continue
            if o in dead: continue
        if f==5:
            nm=[c for a,_,c,_ in fields(v) if a==8][0].decode()
            if nm in dead: continue
        O+=r
    for t,B_,A_,c in(('mt_s1',B1,A1,c1),('mt_s2',B2,A2,c2)): O+=ten(t+'a',B_.T.reshape(-1,192,3,3))+ten(t+'b',A_.T[:,:,None,None])+ten(t+'c',c)
    open(dst,'wb').write(b''.join(ld(7,O) if f==7 else r for f,r in rest))
def peaks(P,t):
    q=np.pad(P,((0,0),(1,1),(1,1)),constant_values=-1); mx=np.max([q[:,1+a:33+a,1+b:19+b] for a in(-1,0,1) for b in(-1,0,1)],0); return [(s,x+.5,y+.5,x,y) for s,y,x in zip(*np.nonzero((P>=mx)&(P>=t)))]
def ev(f,im):
    o=ort.SessionOptions(); o.intra_op_num_threads=1; s=ort.InferenceSession(f,o); tp=fp=fn=ok=0; dt=0
    for j,v in im:
        t=time.time(); tpb,pr,nm=s.run(['tile_probs','pres','names'],{'images':v[None]}); dt+=time.time()-t
        L=[(U.index(q[0]),q[1],*tile(q)) for q in labels(j)]; L=[l for l in L if 0<=l[2]<=18 and 0<=l[3]<=32]; D_=peaks(pr[0],.35); c=sorted((((d[1]-l[2])**2+(d[2]-(l[3]-.65))**2)**.5,i,k) for i,d in enumerate(D_) for k,l in enumerate(L) if d[0]==l[1]); ui=set();uk=set()
        p=np.clip(tpb[0].astype(np.float32),1e-6,1-1e-6); lg=np.log(p/(1-p)); big=np.maximum(lg[0::2],lg[1::2])
        for q,i,k in c:
            if q>1.8 or i in ui or k in uk: continue
            ui.add(i);uk.add(k); x,y=D_[i][3:]; z=(big[:,y,x]+big[:,max(0,y-1):y+2,max(0,x-1):x+2].max((1,2)))/2+nm[0][:,y,x]; ok+=z.argmax()==L[k][0]
        tp+=len(uk);fp+=len(D_)-len(ui);fn+=len(L)-len(uk)
    return 'находит %.3f, верных %.3f, имя %.3f, %.0f мс'%(tp/(tp+fn),tp/(tp+fp),ok/tp,dt/len(im)*1000)
if __name__=='__main__':
    P=pickle.load(open('/tmp/slimw.pkl','rb')); im=list(images(5,int(sys.argv[1]),True)); print(len(im),'кадров из боёв, которых при подборе не было'); print('исходная      ',ev(A,im),flush=True)
    for k,v in P.items(): f='slimw_%d_%d.onnx'%k; build(f,*v); print(k,os.path.getsize(f)//1024,'КБ',ev(f,im),flush=True)
