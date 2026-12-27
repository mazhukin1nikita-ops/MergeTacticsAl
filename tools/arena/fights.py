import numpy as np, collections
cost=dict(knight=2,giant=4,mega_knight=4,boss_bandit=5,giant_skeleton=3)
R=[l.rstrip('\n').split(';') for l in open(__file__.rsplit('/',1)[0]+'/fights.csv')]
y=np.array([int(r[1]) for r in R]); p=np.array([float(r[2]) for r in R]).clip(.02,.98)
def T(s): return [(x[:-1],int(x[-1])) for x in s.split()]
rng=dict.fromkeys('archer spear_goblin bomber firecracker dart_goblin magic_archer musketeer princess witch executioner archer_queen'.split())
def v(z): return 1.7**(z-1)
def f(s,sel): return sum(v(z) for x,z in T(s) if sel(x))
tank=np.array([f(r[3],lambda x:x in cost)-f(r[4],lambda x:x in cost) for r in R]); sh=np.array([f(r[3],lambda x:x in rng)-f(r[4],lambda x:x in rng) for r in R]); ot=np.array([f(r[3],lambda x:x not in cost and x not in rng)-f(r[4],lambda x:x not in cost and x not in rng) for r in R])
def fit(X,y,l2=.02):
    w=np.zeros(X.shape[1])
    for _ in range(50):
        q=1/(1+np.exp(-X@w)); H=(X*(q*(1-q))[:,None]).T@X+l2*np.eye(len(w)); g=X.T@(y-q)-l2*w; w+=np.linalg.solve(H,g)
    return w,np.sqrt(np.diag(np.linalg.inv(H)))
lo=np.log(p/(1-p)); 
ll=lambda q:-np.mean(np.log(np.where(y==1,q,1-q)))
print(len(R),'base ll',ll(p),'acc',((p>.5)==(y==1)).mean(),'win',y.mean(),'mean p',p.mean())
for nm,X in (('lo',[lo]),('+tank',[lo,tank]),('+tank sh ot',[lo,tank,sh,ot])):
    X=np.column_stack([np.ones(len(y))]+X); w,s=fit(X,y); q=1/(1+np.exp(-X@w)); print(nm,np.round(w,2),'±',np.round(s,2),ll(q))
for a in ('knight','giant','mega_knight','boss_bandit','pekka','musketeer','firecracker','archer','princess','magic_archer','bomber','golden_knight','dark_prince','valkyrie','mini_pekka'):
    d=np.array([f(r[3],lambda x:x==a)-f(r[4],lambda x:x==a) for r in R]); X=np.column_stack([np.ones(len(y)),lo,d]); w,s=fit(X,y); print('%-13s %.2f ±%.2f  боёв %d'%(a,w[2],s[2],(d!=0).sum()))
hi=(p>.9); print('прогноз>90: побед',y[hi].mean(),hi.sum(),' <10:',y[p<.1].mean(),(p<.1).sum())
rd=np.array([int(r[0]) for r in R]); 
for a,b in ((1,2),(3,4),(5,9)): k=(rd>=a)&(rd<=b); print(a,b,'ждали',p[k].mean().round(2),'вышло',y[k].mean().round(2),k.sum(),'разница танков',tank[k].mean().round(2))
