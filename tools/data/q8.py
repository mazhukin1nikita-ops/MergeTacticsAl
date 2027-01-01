# сжатие до int8 и скорость: q8.py имена.onnx поиск.onnx. Калибровка на обучающих роликах, проверка на проверочных
import sys,os,time,numpy as np,onnx,onnxruntime as ort; from onnxruntime.quantization import quantize_static,CalibrationDataReader,QuantFormat,QuantType,CalibrationMethod
from onnxruntime.quantization.shape_inference import quant_pre_process
class Rd(CalibrationDataReader):
    def __init__(s,x,b): s.i=iter([{'images':x[k:k+b]} for k in range(0,len(x),b)])
    def get_next(s): return next(s.i,None)
def go(src,dst,x,b,fmt=QuantFormat.QDQ,skip=()):
    quant_pre_process(src,'/tmp/pre.onnx',skip_symbolic_shape=True); quantize_static('/tmp/pre.onnx',dst,Rd(x,b),quant_format=fmt,per_channel=True,activation_type=QuantType.QUInt8,weight_type=QuantType.QInt8,calibrate_method=CalibrationMethod.MinMax,op_types_to_quantize=['Conv','MatMul','Gemm'],nodes_to_exclude=list(skip),extra_options={'ActivationSymmetric':False,'WeightSymmetric':True})
def ms(f,x,th,n=40):
    o=ort.SessionOptions(); o.intra_op_num_threads=th; s=ort.InferenceSession(f,o); s.run(None,{'images':x}); t=[]
    for _ in range(n): a=time.perf_counter(); s.run(None,{'images':x}); t.append(time.perf_counter()-a)
    return 1000*float(np.median(t))
from pdata import *; from fdata import frames,read,view; from fev import score as fs
A,O,Y,S,H=load(); r=np.random.default_rng(4); tr=np.nonzero(S=='train')[0]; te=np.nonzero(S=='test')[0]; cal=mid(A,O,r.choice(tr,384,False)); X=mid(A,O,te); import re
D='/home/claude/w/MergeTacticsAI/app/src/main/java/com/mergetacticsai/live/'; U=re.search(r'val UNITS = "(.*?)"\.split',open(D+'Names.kt',encoding='utf8').read(),re.S)[1].split(' '); NEW=set(re.findall(r'"(\w+)"',re.search(r'NEW = setOf\((.*?)\)',open(D+'Zoom.kt',encoding='utf8').read())[1])); ix=np.array([IX[u] for u in U if u not in NEW]+[NONE]); inv=np.full(200,-1); inv[ix]=np.arange(len(ix)); T=inv[Y[te]]; u=Y[te]!=NONE
def acc(f):
    s=ort.InferenceSession(f); a=np.concatenate([s.run(None,{'images':X[i:i+256]})[0].argmax(1) for i in range(0,len(X),256)]); return (a==T)[u].mean(),(a==T)[~u].mean()
go('names_25.onnx','names_25q.onnx',cal,32)
for f in ('names_25.onnx','names_25q.onnx'): print(f,'%.0f КБ'%(os.path.getsize(f)/1024),'войска %.3f не войско %.3f'%acc(f),'8 вырезок: 1 поток %.1f мс, 2 потока %.1f мс'%(ms(f,X[:8],1),ms(f,X[:8],2)),flush=True)
F=frames('train'); F=[F[i] for i in r.choice(len(F),200,False)]; cv=np.stack([view(read(z)) for z,_ in F]); go('find_4.onnx','find_4q.onnx',cv,1); V=frames('test'); V=[V[i] for i in r.choice(len(V),700,False)]; V=[(view(read(z)),L) for z,L in V]
for f in ('find_4.onnx','find_4q.onnx'): s=ort.InferenceSession(f); a,b,_=fs(lambda v:s.run(None,{'images':v[None]})[0].reshape(2,32,18),V,.22); print(f,'%.0f КБ'%(os.path.getsize(f)/1024),'найдено %.3f лишних %.2f'%(a,b),'1 поток %.1f мс, 2 потока %.1f мс'%(ms(f,cv[:1],1),ms(f,cv[:1],2)),flush=True)
