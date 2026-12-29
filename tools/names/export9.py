import sys,torch,torch.nn as nn; from gen import CL; from base import U; import export as X; from bench_m import *
NEW={'bomb','boss_bandit','goblin_demolisher','goblin_machine','goblinstein','goblinstein_doctor','rune_giant','spirit_empress','spirit_empress_mounted','suspicious_bush'}
order=[u for u in U if u not in NEW]; ix=[CL.index(u) if u in CL else 100 for u in order]+[101,99]; assert len(ix)==102 and ix.count(100)==1; print(order.index('berserker'),len(ix))
d=torch.load(sys.argv[1]); d['o.weight']=d['o.weight'][ix]; d['o.bias']=d['o.bias'][ix]; torch.save(d,'/tmp/n9p.pt')
class P(Plain):
    def __init__(s): super().__init__(102)
X.Plain=P; X.save('names','/tmp/n9p.pt',sys.argv[2])
