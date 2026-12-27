from t2 import *
Ws,Bs,mu,sd,W,bi,mu2,sd2=pickle.load(open('head_f.pkl','rb')); lam=.3
R={}
for e in F1+['WTY_20240306/1']:
    ix=idx[(ep==e)&(idx%A==0)][::4]
    for i in ix:
        f=ctx(Fe[i]); h=np.maximum((f-mu)/sd@Ws[0]+Bs[0],0)@Ws[1]+Bs[1]; P=sig(h).T.reshape(2,32,18); dl=((f-mu2)/sd2@W+bi).T.reshape(110,32,18)*lam; p=np.asarray(Lo[i],np.float32).clip(1e-6,1-1e-6); l=np.log(p/(1-p)).reshape(220,32,18)
        d=peaks(P,.35); m=match(d,T[i])
        for a,b in m:
            s,x,y,_=d[a]; x=int(x);y=int(y); c=T[i][b][0]; Y=slice(max(0,y-1),y+2);X=slice(max(0,x-1),x+2); al,en=l[0::2],l[1::2]; big=np.maximum(al,en)
            c0=big[:,y,x]; c3=big[:,Y,X].max((1,2)); v3=big[:,min(31,y+1),x]; d0=dl[:,y,x]; d3=dl[:,Y,X].mean((1,2)); own=(en if s else al); s3=own[:,Y,X].max((1,2)); lse=np.log(np.exp(big[:,Y,X]).sum((1,2)))
            dk=np.full(110,-99.); dk[list(DK[e][s])]=0
            for nm,z in dict(центр=c0+d0,соседи=c3+d0,соседи2=c3+d3,пополам=(c0+c3)/2+d0,сторона=np.maximum(c3,s3+.5)+d0,сумма=lse+d0,макс_без=c3).items():
                R.setdefault(nm,[]).append(((z.argmax()==c),((z+dk).argmax()==c),e))
for nm,v in R.items(): print('%-9s'%nm,'любая карта %.3f'%np.mean([a for a,_,_ in v]),'колода известна %.3f'%np.mean([b for _,b,_ in v]),' '.join('%.2f'%np.mean([a for a,_,q in v if q==e]) for e in F1),len(v))
