import sys; sys.path.insert(0,'/home/claude/w/fly'); import torch,numpy as np,onnxruntime as ort; from train import Net
class W(torch.nn.Module):
    def __init__(s,m): super().__init__(); s.m=m
    def forward(s,images): return s.m(images.permute(0,3,1,2).float()/255.)
m=Net(); m.load_state_dict(torch.load(sys.argv[1])); m.eval(); w=W(m); x=torch.zeros(1,489,368,3,dtype=torch.uint8); torch.onnx.export(w,x,sys.argv[2],input_names=['images'],output_names=['fly'],opset_version=17,dynamo=False)
s=ort.InferenceSession(sys.argv[2]); a=np.random.randint(0,255,(1,489,368,3),dtype=np.uint8); q=s.run(None,{'images':a})[0]; print(q.shape,abs(q-w(torch.from_numpy(a)).detach().numpy()).max())
