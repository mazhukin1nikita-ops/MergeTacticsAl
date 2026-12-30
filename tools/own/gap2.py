import numpy as np,torch,sys; from onx import Graph
torch.set_num_threads(int(__import__("os").environ.get("TH","2"))); f=sys.argv[1]; N=int(sys.argv[2]) if len(sys.argv)>2 else 1024
R=7024*8+2307*2; mm=np.memmap(f,np.uint8,'r'); n=len(mm)//R; rng=np.random.default_rng(0); ix=np.sort(rng.choice(n,min(N,n),False)); A=np.stack([mm[i*R:(i+1)*R] for i in ix]); O=A[:,:7024*8].copy().view(np.int32).reshape(len(ix),2,7024); M=A[:,7024*8:].reshape(len(ix),2,2307)>0
Oe,Ob,Me,Mb=O[:,0].copy(),O[:,1].copy(),M[:,0].copy(),M[:,1].copy(); g=Graph('/home/claude/w/MergeTacticsAI/app/src/main/assets/live/smash.onnx')
def run(o,m):
    F=[];T=[]
    for i in range(0,len(o),64): r=g.run(dict(observations=torch.from_numpy(o[i:i+64].copy()),masks=torch.from_numpy(m[i:i+64].copy()))); F.append(r[0].float()); T.append(r[1].float())
    return torch.cat(F),torch.cat(T).reshape(len(o),4,576)
def dist(m,F,T):
    can=torch.from_numpy(m[:,1:2305].reshape(len(m),4,576)).any(2); go=1-torch.exp(F[:,0].clamp(max=0)); c=torch.softmax((F[:,1:5]/.25).masked_fill(~can,-1e9),1); return go,c,T
Fe,Te=run(Oe,Me); ge,ce,_=dist(Me,Fe,Te)
def kl(o,m,tag):
    F,T=run(o,m); go,c,_=dist(m,F,T); p,q=ge.clamp(1e-6,1-1e-6),go.clamp(1e-6,1-1e-6); k=(p*(p/q).log()+(1-p)*((1-p)/(1-q)).log()); w=ge; same=(ce.argmax(1)==c.argmax(1)).float(); s=ce.argmax(1); r=torch.arange(len(s)); te=Te[r,s].argmax(1); tb=T[r,s].argmax(1); d=torch.sqrt(((te%18-tb%18)**2+(te//18-tb//18)**2).float()); print('%-34s ход: точная %.3f, эта %.3f, расхождение %.4f | та же карта %.0f%% | клетка в среднем дальше на %.1f, рядом %.0f%%'%(tag,ge.mean(),go.mean(),k.mean(),100*(same*w).sum()/w.sum(),(d*w).sum()/w.sum(),100*((d<=2.1).float()*w).sum()/w.sum()),flush=True); return go
if __name__=='__main__':
    print('пар',n,'взято',len(ix)); kl(Oe,Me,'точная сама'); kl(Ob,Mb,'телефон'); kl(Ob,Me,'телефон, точная маска')
    G={'время, эликсир, короны 0-6':(0,7),'рука и колода 7-27':(7,28),'виденные карты 28-35':(28,36),'башни 36-47':(36,48),'служебное 49-64':(49,65),'карты в пути 65-80':(65,81),'81-113':(81,114),'число ходов, эликсир соп. 114-115':(114,116),'последние ходы 116-187':(116,188),'188-223':(188,224)}
    for k,(a,b) in G.items(): o=Ob.copy(); o[:,a:b]=Oe[:,a:b]; kl(o,Me,'+ '+k)
    o=Ob.copy(); o[:,224:]=Oe[:,224:]; o[:,48]=Oe[:,48]; kl(o,Me,'+ все войска'); o=Oe.copy(); o[:,224:]=Ob[:,224:]; o[:,48]=Ob[:,48]; kl(o,Me,'точная, но войска телефона')
