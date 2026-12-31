from solve import *; import pickle,io,contextlib
def prep_(pt,nm,cache={}):
    d=torch.load(pt,weights_only=False); cls=list(d['cls']); e=Net(len(cls)); e.load_state_dict(d['m']); e.eval(); Q=pickle.load(open('/home/claude/w/tw/p/%s.pkl'%nm,'rb'))['Q']; L={}; exec(open(('/home/claude/w/tw/l/%s.py' if __import__('os').path.exists('/home/claude/w/tw/l/%s.py'%nm) else '/home/claude/w/tw/lt/%s.py')%nm).read(),L); I=sorted((k for k,q in enumerate(Q) if q['s']==1),key=lambda k:Q[k]['on']); lab={}
    for key in ('RED','SK'):
        for l in L.get(key,'').split('\n'):
            z=l.split()
            for j in z[1:]: lab[I[int(j)]]=z[0]
    X=[];J=[]
    for k in I:
        for p,t in zip(Q[k]['p'],Q[k]['tau']):
            if t>=.4: X.append(cv2.imdecode(np.frombuffer(p,np.uint8),1)); J.append(k)
    P=logp(e,np.stack(X)); J=np.array(J); S={}; ci=[K.index(c) if c in K else -1 for c in cls]
    for k in I:
        v=P[J==k]
        if not len(v): continue
        a=np.full(len(K)+1,-6.); m=np.maximum(v,-6.).mean(0)
        for i,c in enumerate(ci): a[c if c>=0 else len(K)]=m[i]
        S[k]=(a*min(4,len(v)),len(v))
    T=sorted(q['on'] for q in Q); cuts=[b for a,b in zip(T,T[1:]) if b-a>14]; g={}
    for k in S: g.setdefault(sum(Q[k]['on']>=c for c in cuts),[]).append(k)
    return S,lab,list(g.values())
def ev(D,W,no,card,soon):
    global SOON; import solve; solve.SOON=[x*soon for x in (7,4,2,.8)]; ok=n=un=0
    for S,lab,G in D:
        for ks in G:
            s=np.stack([S[k][0]*W for k in ks]); ks2=[k for k,x in zip(ks,s) if x[-1]<x[:-1].max()+1]; s=np.stack([S[k][0][:-1]*W for k in ks2]) if ks2 else None
            if s is None: continue
            for c in SPELL-ZONE: s[:,K.index(c)]=-99
            r=guess(s,no=no,card=card)
            for k,c in zip(ks2,r):
                if k in lab: n+=1; ok+=c>=0 and K[c]==lab[k]; un+=c<0
    return ok,n,un
if __name__=='__main__':
    A=[prep_(sys.argv[1],x) for x in sys.argv[2:]]
    for (W,no,card,soon) in [(.55,-6,2,1),(.55,-7.5,2,1),(.55,-9,2,1),(.55,-9,1,1),(.55,-9,3,1),(.55,-9,2,.5),(.55,-11,2,1),(.55,-9,1,.5),(.8,-12,2,1),(.8,-12,1,.5),(.4,-7,1,.5),(1.,-15,2,.5)]:
        r=[ev([a],W,no,card,soon) for a in A]; print(W,no,card,soon,' | '.join('%d/%d (?%d)'%x for x in r),' всего %.1f%%'%(100*sum(x[0] for x in r)/sum(x[1] for x in r)),flush=True)
