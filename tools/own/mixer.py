from gap import *
class Mix:
    """Смесь: GolemSmash знает драку, человеческая модель — как топы ведут «Хога»."""
    def __init__(s,g,own,lam,lg=None): s.g=g; s.o=own; s.l=lam; s.lg=lam if lg is None else lg
    def act(s,o,m,rng,buffs=None):
        z=s.g.conv(o,buffs); A=[];B=[]
        for i in range(0,len(o),64): x=s.g.g.run(dict(observations=torch.from_numpy(z[i:i+64]),masks=torch.from_numpy(m[i:i+64].astype(bool)))); A.append(x[0]); B.append(x[1])
        l=torch.cat(A).float(); t=torch.cat(B).float(); N=len(o); t=t.reshape(N,4,576); tm=torch.from_numpy(m[:,1:2305].reshape(N,4,576).astype(bool)); can=tm.any(2); gate,cs,tl,_=s.o.logits(o,m); w=torch.clamp(l[:,0],max=-1e-6); lgG=torch.log1p(-torch.exp(w))-w
        g=(1-s.lg)*lgG+s.lg*gate; c=(1-s.l)*l[:,1:5].clamp(min=-30)/.25+s.l*torch.log_softmax(cs,1).clamp(min=-30)/.6; q=(1-s.l)*t.clamp(min=-30)/.25+s.l*torch.log_softmax(tl,2).clamp(min=-30)/.6
        go=rng.random(N)<torch.sigmoid(g).numpy(); sl=torch.multinomial(torch.softmax(c.masked_fill(~can,-1e9).double(),1),1)[:,0]; tt=torch.multinomial(torch.softmax(q.masked_fill(~tm,-1e9)[torch.arange(N),sl].double(),1),1)[:,0]; return np.where(go,1+sl.numpy()*576+tt.numpy(),0)
def match2(g,cfgs,n,mine='Хог 2.6',seed=5100,par=48,foelag=1,part='/tmp/mix_part.txt'):
    rng=np.random.default_rng(3); jobs=[(k,c) for k in range(n) for c in range(len(cfgs))]; names=sorted(DECKS); E=[VectorBattle(1,1,tables=TAB,config=LadderConfig()) for _ in range(par)]; [e._env.set_autoreset(False) for e in E]; J=[None]*par; H=[[],[]]; H=[[None]*par,[None]*par]; hold=np.zeros(par,int); nx=0; bn=E[0].buff_names; ph=Phone(par,5); open(part,'w').close()
    def begin(i):
        nonlocal nx
        if nx>=len(jobs): J[i]=None; return
        k,c=jobs[nx]; nx+=1; r=np.random.default_rng(seed*1000+k); fd=deck(names[r.integers(len(names))]); s=k%2; D=[fd,fd]; D[s]=deck(mine if mine else names[r.integers(len(names))]); E[i].reset([seed*1000+k],[D[0]],[D[1]]); J[i]=(k,c,s); H[0][i]=[];H[1][i]=[]; hold[i]=0; ph.reset(i)
    for i in range(par): begin(i)
    def back(i,s,lag):
        o=E[i].observations[0,s]; h=H[s][i]; z=h[max(0,len(h)-1-lag)].copy(); z[2:20]=o[2:20]; z[65:81]=o[65:81]; z[53]=o[53]; return z
    while any(J):
        act=np.zeros((par,2),np.int32); L=[i for i in range(par) if J[i]]; W=[];O=[];M=[]
        for i in L:
            k,c,s=J[i]
            for q in (0,1): H[q][i].append(E[i].observations[0,q].copy()); H[q][i]=H[q][i][-4:]
            mk=E[i].masks[0]
            if hold[i]<=0 and mk[s,1:2305].any(): W.append((i,s,c)); O.append(back(i,s,cfgs[c].get('lag',1))); M.append(mk[s].copy())
            hold[i]-=1
            if mk[1-s,1:2305].any(): W.append((i,1-s,-1)); O.append(back(i,1-s,foelag)); M.append(mk[1-s].copy())
        if O:
            O=np.stack(O); M=np.stack(M); C=np.array([w[2] for w in W]); mi=np.nonzero(C>=0)[0]
            if len(mi):
                for pw in sorted({cfgs[C[j]].get('noise',1) for j in mi}):
                    q=np.array([j for j in mi if cfgs[C[j]].get('noise',1)==pw]); ph.p=pw
                    if pw>0: O[q]=ph.see(np.array([W[j][0] for j in q]),O[q])
            kinds=[]; 
            for c in np.unique(C): kinds.append((c,np.nonzero(C==c)[0]))
            pure=np.concatenate([ix for c,ix in kinds if c<0 or cfgs[c].get('ag') is None] or [np.array([],int)])
            if len(pure):
                a=g.pol(O[pure],M[pure],rng,bn)
                for j,x in zip(pure,a): act[W[j][0],W[j][1]]=x
            for c,ix in kinds:
                if c>=0 and cfgs[c].get('ag') is not None:
                    ag=cfgs[c]['ag']; a=ag.act(O[ix],M[ix],rng,bn) if isinstance(ag,Mix) else ag.act(O[ix],M[ix],rng)
                    for j,x in zip(ix,a): act[W[j][0],W[j][1]]=x
            for j in mi:
                if act[W[j][0],W[j][1]]: hold[W[j][0]]=cfgs[C[j]].get('hold',2)
        for i in L:
            E[i].step(act[i:i+1])
            if E[i].dones[0]:
                k,c,s=J[i]; o=E[i].observations[0,s]; hp=lambda q:sum(o[q+2*z]/max(1,o[q+2*z+1]) for z in range(3))/3; open(part,'a').write('%d %d %.1f %.3f\n'%(k,c,(E[i].rewards[0,s]+1)/2,o[4]-o[5]+hp(36)-hp(42))); begin(i)
if __name__=='__main__':
    torch.set_num_threads(2); g=G2(); SETS=dict(noise=[dict(noise=0,hold=0),dict(noise=0,hold=2),dict(noise=.5,hold=0),dict(noise=1,hold=0)])
    if sys.argv[1]=='mix': own=Own(sys.argv[3],heat=.6); C=[{},dict(ag=Mix(g,own,.3)),dict(ag=Mix(g,own,.6)),dict(ag=own)]
    else: C=SETS[sys.argv[1]]
    match2(g,C,int(sys.argv[2])); print('готово')
