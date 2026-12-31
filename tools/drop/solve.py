# solve.py сеть.pt поток… — сеть под часиками + разбор колоды (то же, что Guess.kt) на вырезках; бои делим по паузам
import sys,re; from train import *
K=[]; COST={}; ZONE=set(); SPELL=set()
for f in ('duel/cards.txt','live/cards_extra.txt'):
    for l in open('/home/claude/w/MergeTacticsAI/app/src/main/assets/'+f,encoding='utf-8'):
        if l[:2]=='C ':
            z=l[2:].split('|'); K.append(z[0]); COST[z[0]]=int(z[3]); 
            if z[4]=='spell': SPELL.add(z[0]); 
            if z[4]=='spell' and 't=zone' in l: ZONE.add(z[0])
SOON=[7,4,2,.8]
def guess(s,room=8,no=-6.,card=2.,price=None,beam=12):
    n,m=s.shape; price=np.zeros(m) if price is None else price; deck=[]; 
    def top(): return np.maximum(no,s[:,deck].max(1)) if deck else np.full(n,no)
    def add():
        g=np.maximum(0,s-top()[:,None]).sum(0)-card-price; 
        if deck: g[deck]=-9
        j=int(g.argmax())
        if g[j]>0: deck.append(j); return True
        return False
    while len(deck)<room and add(): pass
    for _ in range(2):
        for i in list(deck): deck.remove(i); add()
        while len(deck)<room and add(): pass
    W=[([],0.)]
    for p in range(n):
        N=[]
        for w,v in W:
            N.append((w+[-1],v+no))
            for c in deck:
                x=s[p,c]
                if x<no-4: continue
                q=next((i for i in range(len(w)-1,-1,-1) if w[i]==c),None); b=9 if q is None else p-1-q; N.append((w+[c],v+x-(SOON[b] if b<4 else 0)))
        W=sorted(N,key=lambda z:-z[1])[:beam]
    return W[0][0]
def run(pt,nm,W=.55,no=-6.,card=2.,show=False):
    d=torch.load(pt,weights_only=False); cls=list(d['cls']); e=Net(len(cls)); e.load_state_dict(d['m']); e.eval(); import pickle
    Q=pickle.load(open('/home/claude/w/tw/p/%s.pkl'%nm,'rb'))['Q']; L={}; exec(open(('/home/claude/w/tw/l/%s.py' if __import__('os').path.exists('/home/claude/w/tw/l/%s.py'%nm) else '/home/claude/w/tw/lt/%s.py')%nm).read(),L); I=sorted((k for k,q in enumerate(Q) if q['s']==1),key=lambda k:Q[k]['on']); lab={}
    for key in ('RED','SK'):
        for l in L.get(key,'').split('\n'):
            z=l.split()
            for j in z[1:]: lab[I[int(j)]]=z[0]
    X=[];J=[]
    for k in I:
        for p,t in zip(Q[k]['p'],Q[k]['tau']):
            if t>=.4: X.append(cv2.imdecode(np.frombuffer(p,np.uint8),1)); J.append(k)
    P=logp(e,np.stack(X)); J=np.array(J); S={}
    ci=[K.index(c) if c in K else -1 for c in cls]
    for k in I:
        v=P[J==k]
        if not len(v): continue
        a=np.full(len(K)+1,-6.); m=np.maximum(v,-6.).mean(0)
        for i,c in enumerate(ci): a[c if c>=0 else len(K)]=m[i]
        S[k]=a*W*min(4,len(v))
        for c in SPELL-ZONE: S[k][K.index(c)]=-99
    # бои: пауза в картах обеих сторон дольше 14 с
    T=sorted(q['on'] for q in Q); cuts=[b for a,b in zip(T,T[1:]) if b-a>14]; g={}
    for k in S: g.setdefault(sum(Q[k]['on']>=c for c in cuts),[]).append(k)
    ok1=ok2=no2=n=0; bad=[]
    for ks in g.values():
        ks=[k for k in ks if S[k][-1]<S[k][:-1].max()+1]; r=guess(np.stack([S[k][:-1] for k in ks]),no=no,card=card) if ks else []
        for k,c in zip(ks,r):
            if k not in lab: continue
            n+=1; a=K[int(S[k][:-1].argmax())]; b=K[c] if c>=0 else '?'; ok1+=a==lab[k]; ok2+=b==lab[k]; no2+=b=='?'
            if b!=lab[k]: bad.append((lab[k],a,b))
    print('%s %s: сеть %d из %d (%.0f%%), с разбором колоды %d (%.0f%%), не узнал %d'%(pt,nm,ok1,n,100*ok1/n,ok2,100*ok2/n,no2),flush=True)
    if show: import collections; print(collections.Counter(bad).most_common(25))
if __name__=='__main__':
    for nm in sys.argv[2:]: run(sys.argv[1],nm,show=True)
