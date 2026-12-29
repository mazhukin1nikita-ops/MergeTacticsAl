"""Свой исполнитель графа ONNX на PyTorch: нужен, чтобы считать GolemSmash большими пачками и вполовину точнее, но быстрее."""
import onnx,torch,numpy as np,torch.nn.functional as F
from onnx import numpy_helper as H
DT={1:torch.float32,6:torch.int32,7:torch.int64,9:torch.bool,2:torch.uint8,11:torch.float64,10:torch.float32,3:torch.int8}
class Graph:
    def __init__(s,path,bf=True):
        m=onnx.load(path); g=m.graph; s.bf=bf; s.w={t.name:torch.from_numpy(H.to_array(t).copy()) for t in g.initializer}; s.nodes=[]
        for n in g.node:
            a={x.name:onnx.helper.get_attribute_value(x) for x in n.attribute}
            if n.op_type=='Constant': s.w[n.output[0]]=torch.from_numpy(np.array(H.to_array(a['value']))); continue
            s.nodes.append((n.op_type,list(n.input),list(n.output),a))
        s.big={}; last={}
        for i,(t,ip,op,a) in enumerate(s.nodes):
            for x in ip: last[x]=i
        s.outs=[o.name for o in g.output]; s.free=[[x for x in set(ip) if x and last[x]==i and x not in s.w and x not in s.outs] for i,(t,ip,op,a) in enumerate(s.nodes)]
    @torch.no_grad()
    def run(s,feed):
        v=dict(feed); w=s.w; S={}
        def g(x): return v[x] if x in v else w[x]
        L=lambda x:[int(q) for q in g(x).tolist()]
        for (t,ip,op,a),fr in zip(s.nodes,s.free):
            i=[g(x) if x else None for x in ip]
            if t=='MatMul':
                x,y=i
                if s.bf and x.dtype==torch.float32 and x.ndim>=2:
                    if ip[1] in w and y.ndim==2:
                        k=s.big.get(ip[1]); 
                        if k is None: k=s.big[ip[1]]=y.t().contiguous().bfloat16()
                        o=F.linear(x.bfloat16(),k).float()
                    else: o=torch.matmul(x.bfloat16(),y.bfloat16()).float()
                else: o=torch.matmul(x,y)
            elif t=='Gemm': o=F.linear(i[0].bfloat16(),i[1].bfloat16() if a.get('transB') else i[1].t().bfloat16(),i[2].bfloat16()).float() if s.bf else F.linear(i[0],i[1] if a.get('transB') else i[1].t(),i[2])
            elif t=='Conv':
                p=a['pads']; o=F.conv2d(i[0].bfloat16(),i[1].bfloat16(),i[2].bfloat16() if len(i)>2 else None,a['strides'],p[:2],a['dilations'],a.get('group',1)).float() if s.bf else F.conv2d(i[0],i[1],i[2] if len(i)>2 else None,a['strides'],p[:2],a['dilations'],a.get('group',1))
            elif t=='Add': o=i[0]+i[1]
            elif t=='Sub': o=i[0]-i[1]
            elif t=='Mul': o=i[0]*i[1]
            elif t=='Div': o=i[0]/i[1] if i[0].is_floating_point() else torch.div(i[0],i[1],rounding_mode='trunc')
            elif t=='Mod': o=torch.fmod(i[0],i[1]) if a.get('fmod') else torch.remainder(i[0],i[1])
            elif t=='Unsqueeze':
                o=i[0]; r=o.ndim+i[1].numel()
                for d in sorted(d%r for d in i[1].tolist()): o=o.unsqueeze(d)
            elif t=='Squeeze':
                o=i[0]
                for d in sorted((d%o.ndim for d in i[1].tolist()),reverse=True): o=o.squeeze(d)
            elif t=='Cast': o=i[0].to(DT[a['to']])
            elif t=='Gather':
                ax=a.get('axis',0); q=i[1]; q=torch.where(q<0,q+i[0].shape[ax],q) if q.numel()<9 else q
                if q.ndim==0: o=i[0].select(ax,int(q))
                else: o=i[0].index_select(ax,q.reshape(-1).long()); sh=list(i[0].shape); o=o.reshape(sh[:ax]+list(q.shape)+sh[ax+1:])
            elif t=='Shape': o=torch.tensor(i[0].shape,dtype=torch.int64); o=o[a.get('start',0):a.get('end',None)]
            elif t=='Concat': o=torch.cat(i,a['axis'])
            elif t=='Reshape':
                sh=i[1].tolist(); sh=[i[0].shape[k] if q==0 and not a.get('allowzero') else q for k,q in enumerate(sh)]; o=i[0].reshape(sh)
            elif t=='Transpose': o=i[0].permute(a['perm'])
            elif t=='Equal': o=i[0]==i[1]
            elif t=='Where': o=torch.where(i[0],i[1],i[2])
            elif t=='Slice':
                o=i[0]; ax=i[3].tolist() if len(i)>3 and i[3] is not None else range(len(i[1])); st=i[4].tolist() if len(i)>4 and i[4] is not None else [1]*len(i[1])
                for b,e,d,k in zip(i[1].tolist(),i[2].tolist(),ax,st):
                    n=o.shape[d]
                    if k<0: o=o.flip(d); b,e=(0 if b>=n or b==-1 else n-1-(b%n)),n; k=-k
                    b=max(0,b+n) if b<0 else min(b,n); e=max(0,e+n) if e<0 else min(e,n); o=o.narrow(d,b,max(0,e-b)); o=o[(slice(None),)*(d%o.ndim)+(slice(None,None,k),)] if k!=1 else o
            elif t=='Clip': o=torch.clamp(i[0],i[1] if len(i)>1 else None,i[2] if len(i)>2 else None)
            elif t=='ConstantOfShape': c=a.get('value'); c=torch.from_numpy(np.array(H.to_array(c))) if c is not None else torch.zeros(1); o=torch.full(i[0].tolist(),c.reshape(-1)[0].item(),dtype=c.dtype)
            elif t=='LayerNormalization': o=F.layer_norm(i[0],i[1].shape,i[1],i[2],a['epsilon'])
            elif t=='InstanceNormalization': o=F.instance_norm(i[0],weight=i[1],bias=i[2],eps=a.get('epsilon',1e-5))
            elif t=='And': o=i[0]&i[1]
            elif t=='Xor': o=i[0]^i[1]
            elif t=='Not': o=~i[0]
            elif t=='Erf': o=torch.erf(i[0])
            elif t=='GreaterOrEqual': o=i[0]>=i[1]
            elif t=='Greater': o=i[0]>i[1]
            elif t=='Less': o=i[0]<i[1]
            elif t=='Softmax': o=torch.softmax(i[0],a.get('axis',-1))
            elif t=='LogSoftmax': o=torch.log_softmax(i[0],a.get('axis',-1))
            elif t=='Expand': o=i[0].expand(torch.broadcast_shapes(i[0].shape,tuple(i[1].tolist())))
            elif t in('ReduceSum','ReduceMax','ReduceMin'):
                ax=i[1].tolist() if len(i)>1 and i[1] is not None else a.get('axes'); kd=bool(a.get('keepdims',1)); ax=list(range(i[0].ndim)) if ax is None else list(ax); o=i[0].sum(ax,keepdim=kd) if t=='ReduceSum' else (i[0].amax if t=='ReduceMax' else i[0].amin)(ax,keepdim=kd)
            elif t=='Min': o=i[0]; 
            elif t=='Log': o=torch.log(i[0])
            elif t=='Sqrt': o=torch.sqrt(i[0])
            elif t=='Neg': o=-i[0]
            elif t=='Sigmoid': o=torch.sigmoid(i[0])
            elif t=='Range': o=torch.arange(i[0].item(),i[1].item(),i[2].item(),dtype=i[0].dtype)
            elif t=='ScatterElements': o=i[0].scatter_add(a['axis'],i[1].long(),i[2]) if a.get('reduction')==b'add' else i[0].scatter(a['axis'],i[1].long(),i[2])
            elif t=='ScatterND': o=i[0].clone(); o[tuple(i[1].long().unbind(-1))]=i[2]
            elif t=='Identity': o=i[0]
            elif t=='Reciprocal': o=1/i[0]
            elif t=='Floor': o=torch.floor(i[0])
            elif t=='Or': o=i[0]|i[1]
            elif t=='LessOrEqual': o=i[0]<=i[1]
            elif t=='Max': o=torch.maximum(i[0],i[1])
            elif t=='Abs': o=i[0].abs()
            elif t=='Tanh': o=torch.tanh(i[0])
            elif t=='Exp': o=torch.exp(i[0])
            else: raise Exception(t)
            if t=='Min':
                for q in i[1:]: o=torch.minimum(o,q)
            v[op[0]]=o
            for x in fr: v.pop(x,None)
        return [v[x] for x in s.outs]
