import sys,torch,torch.nn as nn,numpy as np,onnxruntime as ort
from bench_m import *; from det import Det
class NOut(nn.Module):
    def __init__(s,m): super().__init__(); s.m=m
    def forward(s,x): return torch.log_softmax(s.m(x.permute(0,3,1,2).float()/255),1)
class DOut(nn.Module):
    def __init__(s,m,sh=0.): super().__init__(); s.m=m; s.sh=sh
    def forward(s,x): return torch.sigmoid(s.m(x.permute(0,3,1,2).float()/255)+s.sh)
def save(kind,src,dst,sh=0.):
    if kind=='names': m=Plain(); m.load_state_dict(torch.load(src)); w=NOut(m).eval(); x=torch.zeros(2,72,72,3,dtype=torch.uint8); dyn={'images':{0:'n'},'names':{0:'n'}}; o='names'
    else: m=Det(); m.load_state_dict(torch.load(src)); w=DOut(m,sh).eval(); x=torch.zeros(1,489,368,3,dtype=torch.uint8); dyn={}; o='pres'
    torch.onnx.export(w,(x,),dst,input_names=['images'],output_names=[o],dynamic_axes=dyn,opset_version=17,dynamo=False)
    s=ort.InferenceSession(dst,providers=['CPUExecutionProvider']); y=np.random.default_rng(0).integers(0,255,x.shape,dtype=np.uint8)
    with torch.no_grad(): a=w(torch.from_numpy(y)).numpy()
    b=s.run(None,{'images':y})[0]; print(dst,'расхождение',np.abs(a-b).max(),b.shape); import os; print(os.path.getsize(dst)//1024,'КБ')
if __name__=='__main__': save(sys.argv[1],sys.argv[2],sys.argv[3],float(sys.argv[4]) if len(sys.argv)>4 else 0.)
