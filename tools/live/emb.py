import pickle,struct,numpy as np
from ext import vi,rd,N
Ws,Bs,mu,sd,W,bi,mu2,sd2=pickle.load(open('head.pkl','rb')); lam=.3
def ld(f,b): return vi(f<<3|2)+vi(len(b))+b
def st(f,s): return ld(f,s.encode())
def iv(f,v): return vi(f<<3)+vi(v)
def ten(name,a):
    a=np.asarray(a); t=7 if a.dtype==np.int64 else 1
    if t==1: a=a.astype(np.float32)
    return ld(5,b''.join(iv(1,int(d)) for d in a.shape)+iv(2,t)+st(8,name)+ld(9,a.tobytes()))
def attr(k,v):
    if isinstance(v,str): return ld(5,st(1,k)+ld(4,v.encode())+iv(20,3))
    if isinstance(v,int): return ld(5,st(1,k)+iv(3,v)+iv(20,2))
    return ld(5,st(1,k)+b''.join(iv(8,x) for x in v)+iv(20,7))
def node(op,i,o,**k): return ld(1,b''.join(st(1,x) for x in i)+b''.join(st(2,x) for x in o)+st(3,'mt_'+o[0])+st(4,op)+b''.join(attr(a,b) for a,b in k.items()))
F='/model/norm/LayerNormalization_output_0'
def conv(w,b,mu=None,sd=None):
    w=w.astype(np.float64); b=b.astype(np.float64)
    if mu is not None: b=b-(mu/sd)@w; w=w/sd[:,None]
    return w.T[:,:,None,None],b
w0,b0=conv(Ws[0],Bs[0],mu,sd); w1,b1=conv(Ws[1],Bs[1]); w2,b2=conv(W*lam,bi*lam,mu2,sd2)
add=ten('mt_shape',np.array([1,32,18,192],np.int64))+ten('mt_pads',np.array([0,0,1,1,0,0,1,1],np.int64))
for k,v in dict(mt_w0=w0,mt_b0=b0,mt_w1=w1,mt_b1=b1,mt_w2=w2,mt_b2=b2).items(): add+=ten(k,v)
add+=node('Reshape',[F,'mt_shape'],['mt_r'])+node('Transpose',['mt_r'],['mt_t'],perm=[0,3,1,2])+node('Pad',['mt_t','mt_pads'],['mt_p'],mode='edge')+node('AveragePool',['mt_p'],['mt_a'],kernel_shape=[3,3])+node('Concat',['mt_t','mt_a'],['mt_c'],axis=1)
add+=node('Conv',['mt_c','mt_w0','mt_b0'],['mt_h'])+node('Relu',['mt_h'],['mt_h2'])+node('Conv',['mt_h2','mt_w1','mt_b1'],['mt_l'])+node('Sigmoid',['mt_l'],['pres'])+node('Conv',['mt_c','mt_w2','mt_b2'],['names'])
def out(nm,sh): return ld(12,st(1,nm)+ld(2,ld(1,iv(1,1)+ld(2,b''.join(ld(1,iv(1,d)) for d in sh)))))
add+=out('pres',[1,2,32,18])+out('names',[1,110,32,18])
b=open(N+'models/units_tiles.onnx','rb').read(); i=0; o=b''
while i<len(b):
    s=i; k,i=rd(b,i)
    if k&7==0: _,i=rd(b,i); o+=b[s:i]
    else:
        m,i=rd(b,i); v=b[i:i+m]; i+=m; o+=ld(7,v+add) if k>>3==7 else b[s:i]
open('units.onnx','wb').write(o); print(len(o))
