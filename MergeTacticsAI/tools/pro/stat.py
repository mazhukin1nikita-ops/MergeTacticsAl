import pickle,cv2,numpy as np,collections,sys
sys.path.insert(0,'/home/claude/w/eye')
import ev; from ev import ort,N,U,decode
so=ort.SessionOptions(); so.intra_op_num_threads=2; E=ort.InferenceSession(N+'models/elixir_digits.onnx',so); G=ort.InferenceSession('/home/claude/w/eye/units.onnx',so)
M=ev.M; TOP=33
def dig(p):
    a=p.argmax(-1);s='';q=0
    for c in a:
        if c!=q and c:s+=str(c-1)
        q=c
    return int(s) if s and int(s)<=10 else -1
def units(f):
    A=np.float32([[(M[2]-M[0])/342,0,M[0]-(M[2]-M[0])/342*151],[0,(M[3]-M[1])/486.4,M[1]-(M[3]-M[1])/486.4*57-TOP]]); v=cv2.warpAffine(cv2.cvtColor(f,cv2.COLOR_BGR2RGB),A,(368,489),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
    pr,tp,nm=G.run(['pres','tile_probs','names'],{'images':v[None]}); P=pr[0]; q=np.pad(P,((0,0),(1,1),(1,1)),constant_values=-1); mx=np.max([q[:,1+a:33+a,1+b:19+b] for a in(-1,0,1) for b in(-1,0,1)],0); out=[]
    for s,y,x in zip(*np.nonzero((P>=mx)&(P>.35))):
        l=np.log(np.clip(tp[0][:,y,x],1e-6,1-1e-6)/(1-np.clip(tp[0][:,y,x],1e-6,1-1e-6))); z=np.maximum(l[0::2],l[1::2])+nm[0][:,y,x]; out.append((int(s),x+.5,y+.5,U[int(z.argmax())],float(P[s,y,x])))
    return out
for v in 'ab':
    R=pickle.load(open(v+'_pl.pkl','rb')); cap=cv2.VideoCapture(v+'.mp4'); D=[]
    for t,tm,c,x,y,i,j in R:
        cap.set(0,max(0,t-.25)*1000); ok,f=cap.read(); g=cv2.cvtColor(f[668:709,225:271],cv2.COLOR_BGR2RGB); a=np.zeros((1,32,32,3),np.uint8); a[0,:28]=cv2.resize(g,(32,28),interpolation=cv2.INTER_AREA); D.append(dict(t=t,clock=tm,card=c,x=round(((x-151)/19+.1)*2)/2,y=round(((y-57)/15.2+2.1)*2)/2,el=dig(E.run(None,{'images':a})[0][0]),units=units(f),j=j))
    pickle.dump(D,open(v+'_full.pkl','wb')); print(v,len(D),'эликсир прочитан',sum(d['el']>=0 for d in D))
    by=collections.defaultdict(list)
    for d in D: by[d['card']].append(d)
    for c,l in by.items():
        el=[d['el'] for d in l if d['el']>=0]; m=collections.Counter((min(d['x'],18-d['x']),d['y']) for d in l); att=np.mean([d['y']<16 for d in l]); print('%-17s %d  эликсир перед ходом %.1f  на чужой половине %.0f%%  глубоко сзади %.0f%% '%(c,len(l),np.mean(el) if el else -1,100*att,100*np.mean([d['y']>=28 for d in l])),m.most_common(7))
    nx=collections.defaultdict(collections.Counter)
    for a,b in zip(D,D[1:]):
        if 0<b['t']-a['t']<4 and a['card'] in('goblin_drill','graveyard'): nx[a['card']][b['card']]+=1
    print({k:dict(q.most_common(8)) for k,q in nx.items()}, 'пауза между ходами %.1f с'%np.median([b['t']-a['t'] for a,b in zip(D,D[1:]) if b['t']-a['t']<25]))
