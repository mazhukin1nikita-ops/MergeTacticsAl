"""GolemSmash (willyy5, MIT) на PyTorch, разрезанная надвое: глаза модели заморожены, решающие слои можно доучивать."""
import torch,numpy as np,json,textwrap,onx
from onx import Graph
M='/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx'
src=open('/home/claude/w/own/onx.py').read(); code=src[src.index('    def run(s,feed):'):]
code=code.replace('def run(s,feed):','def part(s,feed,NODES,OUTS,TR):').replace('for (t,ip,op,a),fr in zip(s.nodes,s.free):','for t,ip,op,a in NODES:').replace("k=s.big.get(ip[1]); ","k=None if ip[1] in TR else s.big.get(ip[1]); ")
code=code.replace("if k is None: k=s.big[ip[1]]=y.t().contiguous().bfloat16()","if k is None:\n                            k=y.t().contiguous().bfloat16()\n                            if ip[1] not in TR: s.big[ip[1]]=k").replace("            for x in fr: v.pop(x,None)\n","").replace("return [v[x] for x in s.outs]","return {x:v[x] for x in OUTS if x in v}")
ns=dict(torch=torch,np=np,F=torch.nn.functional,H=onx.H,DT=onx.DT); exec(textwrap.dedent(code),ns)
class GS(Graph):
    def __init__(s,path=M,tr=None):
        super().__init__(path); nd=s.nodes; lin=[i for i,n in enumerate(nd) if n[0]=='LayerNormalization']
        # Решающие слои: от первого слоя, где карты смотрят на поле, до выходов; без свёрток карты поля.
        cut=next(i for i,n in enumerate(nd) if n[0]=='MatMul' and i>1130 and n[1][1] in s.w); conv=[i for i,n in enumerate(nd) if n[0]=='Conv']; names=[]
        for i,(t,ip,op,a) in enumerate(nd):
            if i>=cut and (i<conv[0]-60 or i>conv[-1]):
                for x in ip:
                    if x in s.w and s.w[x].is_floating_point() and s.w[x].numel()>1 and x[0]=='w': names.append(x)
        used={x for i,(t,ip,op,a) in enumerate(nd) if i<cut or conv[0]-60<=i<=conv[-1] for x in ip}
        s.TR=[x for x in dict.fromkeys(names) if x not in used]; T=set(s.TR); dep=set(); s.front=[]; s.back=[]
        for n in nd:
            if any(x in T or x in dep for x in n[1]): dep|=set(n[2]); s.back.append(n)
            else: s.front.append(n)
        made={x for n in s.front for x in n[2]}|{'observations','masks'}; s.need=list(dict.fromkeys([x for n in s.back for x in n[1] if x in made]+[x for x in s.outs if x in made])); s.last=nd[max(i for i in lin if i<conv[0]-100 and nd[i][1][1] in s.w and s.w[nd[i][1][1]].shape[0]==288)][2][0]; s.T=T
        # Чтобы решить «ждать или ходить и какой картой», карта поля не нужна: этот путь вдвое короче.
        def back_from(outs):
            want=set(outs); keep=[]
            for n in reversed(nd):
                if any(x in want for x in n[2]): keep.append(n); want|={x for x in n[1] if x}
            return list(reversed(keep))
        L=back_from(['first_logp',s.last]); inA={id(n) for n in L}; s.frontA=[n for n in s.front if id(n) in inA]; s.backA=[n for n in s.back if id(n) in inA]; madeA={x for n in s.frontA for x in n[2]}|{'observations','masks'}; s.needA=list(dict.fromkeys(x for n in s.backA for x in n[1] if x in madeA)); s.outA=['first_logp',s.last]
    def eyes(s,o,m,tile=True):
        with torch.no_grad(): return ns['part'](s,dict(observations=torch.from_numpy(o),masks=torch.from_numpy(m.astype(bool))),s.front if tile else s.frontA,s.need if tile else s.needA,())
    def head(s,v,tile=True):
        r=ns['part'](s,v,s.back if tile else s.backA,['first_logp','tile_logp',s.last] if tile else s.outA,s.T); return r['first_logp'].float(),r['tile_logp'].float().reshape(-1,4,576) if tile else None,r[s.last].float()
if __name__=='__main__':
    import time; torch.set_num_threads(1); g=GS(); print('обучаемых %.2f млн в %d кусках'%(sum(g.w[x].numel() for x in g.TR)/1e6,len(g.TR)),len(g.front),len(g.back),len(g.need)); z=np.load('/tmp/o64.npz'); o,m=z['o'],z['m']
    r=Graph(M).run(dict(observations=torch.from_numpy(o),masks=torch.from_numpy(m))); v=g.eyes(o,m); f,t,h=g.head(v); f2,_,h2=g.head(g.eyes(o,m,False),False); print('совпадает',float((f-r[0]).abs().max()),float((t.exp()-r[1].reshape(t.shape).exp()).abs().max()),float((f2-f).abs().max()),float((h2-h).abs().max()),h.shape,'память на пример, КБ',sum(x.numel()*(4 if x.is_floating_point() else x.element_size()) for x in v.values())/64/1024)
    for tile in (True,False):
        for q in range(3):
            a=time.time(); v=g.eyes(o,m,tile); b=time.time(); [g.w[x].requires_grad_(True) for x in g.TR]; f,t,h=g.head(v,tile); c=time.time(); (f[:,0].mean()+(t.max(2)[0].mean() if tile else 0)).backward(); d=time.time()
        print('с клетками' if tile else 'без клеток','глаза %.2f решение %.2f обратно %.2f мс на пример'%tuple(x/64*1e3 for x in(b-a,c-b,d-c)))
