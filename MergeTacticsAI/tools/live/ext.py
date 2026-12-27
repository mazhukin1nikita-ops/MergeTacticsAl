from ev import *
import os,sys
def vi(n):
    o=b''
    while 1:
        c=n&127; n>>=7
        if n: o+=bytes([c|128])
        else: return o+bytes([c])
def rd(b,i):
    r=s=0
    while 1:
        c=b[i]; i+=1; r|=(c&127)<<s; s+=7
        if c<128: return r,i
def patch(src,dst,name):
    b=open(src,'rb').read(); i=0; out=b''
    while i<len(b):
        st=i; k,i=rd(b,i); w=k&7
        if w==0: _,i=rd(b,i); out+=b[st:i]
        elif w==2:
            n,i=rd(b,i); v=b[i:i+n]; i+=n
            if k>>3==7:
                nm=name.encode(); vi_=b'\x0a'+vi(len(nm))+nm; v=v+b'\x62'+vi(len(vi_))+vi_; out+=b'\x3a'+vi(len(v))+v
            else: out+=b[st:i]
    open(dst,'wb').write(out)
if __name__=='__main__':
    patch(N+'models/units_tiles.onnx','feat.onnx','/model/norm/LayerNormalization_output_0')
    o=ort.SessionOptions(); o.intra_op_num_threads=2; s=ort.InferenceSession('feat.onnx',o,providers=['CPUExecutionProvider']); print([(x.name,x.shape) for x in s.get_outputs()])
    fl=sorted(glob.glob(D+'*/**/*.json',recursive=True)); fl=[f for f in fl if 'background' not in f]; rng=np.random.default_rng(0)
    # соседние кадры почти одинаковые: берём каждый второй из длинных эпизодов
    n=len(fl); A=int(sys.argv[1]); Fe=np.lib.format.open_memmap('feat.npy','w+','float16',(n*A,576,192)); Lo=np.lib.format.open_memmap('prob.npy','w+','float16',(n*A,220,576)); meta=[]
    for i,f in enumerate(fl):
        im=load(f); l=labels(f)
        for a in range(A):
            dx=dy=0.; sx=sy=1.; v=im
            if a:
                dx,dy=rng.uniform(-4,4),rng.uniform(-3.5,3.5); sx=rng.uniform(.98,1.02); sy=rng.uniform(.98,1.02); v=np.clip(im.astype(np.float32)*rng.uniform(.85,1.15,3)*rng.uniform(.85,1.15)+rng.uniform(-12,12),0,255).astype(np.uint8)
                if rng.random()<.3: v=cv2.GaussianBlur(v,(3,3),0)
            p,h=s.run(None,{'images':warp(v,dx,dy,sx,sy)[None]}); Fe[i*A+a]=h.reshape(576,192); Lo[i*A+a]=p[0].reshape(220,576)
            meta.append((f,dx,dy,sx,sy,[(q[0],q[1],*map(float,tile(q)),float((q[4]-q[2])/30.9),float((q[5]-q[3])/25)) for q in l]))
        if i%500==0: print(i,n,flush=True)
    import pickle; pickle.dump(meta,open('meta.pkl','wb')); print('готово',n)
