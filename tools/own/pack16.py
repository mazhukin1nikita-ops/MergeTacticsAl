"""Собирает smash.onnx с доученными весами; веса хранятся вполовину короче (float16) и разворачиваются при загрузке. args: веса.pt выход.onnx [16|32]"""
import onnx,torch,sys,numpy as np; from onnx import numpy_helper as H,helper as h
SRC='/home/claude/w/s/v0400/app/src/main/assets/live/smash.onnx'
def pack(pt,out,half=True):
    m=onnx.load(SRC); g=m.graph; d=torch.load(pt) if pt!='-' else {}; new=[];cast=[]
    for t in g.initializer:
        a=H.to_array(t)
        if t.name in d: a=d[t.name].float().numpy().reshape(a.shape)
        if half and a.dtype==np.float32 and a.size>512 and np.abs(a).max()<6e4: new.append(H.from_array(a.astype(np.float16),t.name+'_h')); cast.append(h.make_node('Cast',[t.name+'_h'],[t.name],to=1))
        else: new.append(H.from_array(a,t.name))
    del g.initializer[:]; g.initializer.extend(new); n=list(g.node); del g.node[:]; g.node.extend(cast+n); onnx.save(m,out)
if __name__=='__main__': pack(sys.argv[1],sys.argv[2],(sys.argv[3] if len(sys.argv)>3 else '16')=='16')
