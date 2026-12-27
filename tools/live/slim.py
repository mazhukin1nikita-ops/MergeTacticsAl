import sys,numpy as np,time,random,glob
from ext import *; from gr import *
A='/home/claude/w/MergeTacticsAI/app/src/main/assets/live/units.onnx'
Xn='/model/Add_1_output_0'; Hn='/model/fuse/fuse.2/Relu_output_0'; Yn='/model/fuse/fuse.3/Conv_output_0'
def out(src,dst,names):
    patch(src,'/tmp/_t.onnx',names[0])
    for n in names[1:]: patch('/tmp/_t.onnx','/tmp/_t.onnx',n)
    import shutil; shutil.copy('/tmp/_t.onnx',dst)
PG=(11.594,150.48,528.41,887.92)
def phone(rec,i): return warp(cv2.cvtColor(cv2.imread(f'../{rec}/f_{i:04d}.jpg'),cv2.COLOR_BGR2RGB),G=PG)
def images(seed,n,test=False):
    rng=np.random.default_rng(seed); fl=[f for f in sorted(glob.glob(D+'*/**/*.json',recursive=True)) if 'background' not in f]
    eps=sorted({os.path.dirname(f) for f in fl}); te=set(eps[::4]); fl=[f for f in fl if (os.path.dirname(f) in te)==test]; rng.shuffle(fl)
    for f in fl[:n]:
        im=load(f); yield f,warp(im,*(rng.uniform(-3,3,2) if not test else (0,0)))
if __name__=='__main__':
    out(A,'/tmp/mid.onnx',[Xn,Hn,Yn]); o=ort.SessionOptions(); o.intra_op_num_threads=2; s=ort.InferenceSession('/tmp/mid.onnx',o)
    rng=np.random.default_rng(1); N1=int(sys.argv[1]); XS=[];YS=[];HS=[]
    P=np.lib.stride_tricks.sliding_window_view
    src=[v for _,v in images(1,N1)]+[phone(r,i) for r,n,k in(('b1',120,2),('b2',82,2),('rec3',118,2)) for i in range(2,n,k)]
    n=len(src); print(n,'кадров'); t=time.time(); MM={k:np.lib.format.open_memmap(f'/home/claude/w/eye/act_{k}.npy','w+','float16',(n,192,64,48)) for k in 'xy'}; ps=[]
    for i,v in enumerate(src):
        x,y,p=s.run([Xn,Yn,'pres'],{'images':v[None]}); MM['x'][i]=x[0]; MM['y'][i]=y[0]; ps.append(p[0].max(0))
    for m in MM.values(): m.flush()
    np.save('/home/claude/w/eye/act_p.npy',np.stack(ps)); print('%.0f с'%(time.time()-t))
