# export.py сеть.pt имя — drop.onnx (вход uint8 RGB n×112×112×3) и список карт
import sys,torch,numpy as np
from train import *
d=torch.load(sys.argv[1],weights_only=False); n=len(d['cls']); e=Net(n); e.load_state_dict(d['m']); e.eval()
class W(nn.Module):
    def __init__(s): super().__init__(); s.e=e
    def forward(s,images): return F.log_softmax(s.e(images.permute(0,3,1,2).float()/255),1)
o=sys.argv[2]; torch.onnx.export(W(),torch.zeros(2,112,112,3,dtype=torch.uint8),o+'.onnx',input_names=['images'],output_names=['cards'],dynamic_axes={'images':{0:'n'},'cards':{0:'n'}},opset_version=17,**({'dynamo':False} if 'dynamo' in torch.onnx.export.__code__.co_varnames else {}))
open(o+'.txt','w').write(' '.join(map(str,d['cls']))+'\n'); import onnxruntime as ort,os; s=ort.InferenceSession(o+'.onnx'); x=np.random.randint(0,255,(3,112,112,3),np.uint8); a=s.run(None,{'images':x})[0]; e.eval(); b=W()(torch.from_numpy(x)).detach().numpy(); print('разница',abs(a-b).max(),os.path.getsize(o+'.onnx')//1024,'КБ',n,'карт')
