import sys; ARG=sys.argv[1:]; sys.argv=['ppo.py','act','--name','tst','--init','k2s.pt']
from srch import *
class Noisy:
    def __init__(s,p,power): s.p=p; s.power=power; s.ph=None
class G2(GolemT):
    def act(s,envs,seats,o,m,rng): return Golem.act(s,o,m,rng,envs[0].buff_names)
class P2(Player):
    def act(s,envs,seats,o,m,rng): return Player.act(s,o,m,rng)
torch.set_num_threads(2); n=int(ARG[0]); foe=GolemT() if ARG[1]=='golem' else Player(load('h1.pt')[0],.5); base=None
for w in ARG[2:]:
    q=w.split(','); me=G2() if q[0]=='golem' else P2(load(q[0])[0],float(q[1]) if len(q)>1 else 1.); R,t=match(me,foe,n,32,int(os.environ.get('SEED','900'))); base=R if base is None else base; a,b=ci(R[:,0]); c,e=ci(R[:,1]); x,z=ci(R[:,1]-base[:,1]); print('%-12s против %s: побед %.0f%% ±%.0f, башни %+.2f ±%.2f (к первой %+.2f ±%.2f) %.0f с'%(w,ARG[1],100*a,100*b,c,e,x,z,t),flush=True)
