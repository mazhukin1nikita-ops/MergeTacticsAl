# вырезки войск из стримов → X20s.npy; имена проверяем сетью: где она уверенно видит другое, показываем
import numpy as np,sys,glob,torch; from bench_m import *; from gen import IX,NONE
N="archer archer_queen balloon bandit barbarian barbarian_hut bat battle_healer battle_ram bomb_tower bomber bowler brawler cannon cannon_cart dark_prince dart_goblin electro_dragon electro_giant electro_spirit electro_wizard elite_barbarian elixir_collector elixir_golem_large elixir_golem_medium"
import re
s=open('/home/claude/w/MergeTacticsAI/app/src/main/java/com/mergetacticsai/live/Names.kt',encoding='utf8').read(); U=re.search(r'val UNITS = "(.*?)"\.split',s,re.S)
u=U[1] if U else ''; u=re.sub(r'"\s*\+\s*"','',u); U=u.split(' ')
IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103)
R=[];X=[]
for f in sys.argv[1:]:
    b=np.fromfile(f,np.uint8); n=len(b)//(20+72*72*3); b=b[:n*(20+15552)].reshape(n,-1); R.append(b[:,:20].copy().view('>i4')); X.append(b[:,20:].reshape(n,72,72,3)); print(f,n)
R=np.concatenate(R);X=np.concatenate(X); Y=np.array([IX.get(U[i],-1) for i in R[:,0]]); k=Y>=0; print('без класса',sorted({U[i] for i in R[~k,0]})); R,X,Y=R[k],X[k],Y[k]
m=Plain(104); m.load_state_dict(torch.load('n19f.pt')); m.eval(); o=[]
with torch.no_grad():
    for i in range(0,len(X),256): o.append(torch.log_softmax(m(torch.from_numpy(X[i:i+256].copy()).permute(0,3,1,2).float()/255),1))
p=torch.cat(o).numpy(); inv={v:k for k,v in IX.items()}; a=p.argmax(1); print('сеть 19 права: %.3f из %d'%((a==Y).mean(),len(Y)))
from collections import Counter
for c,n in Counter(Y.tolist()).most_common(): q=Y==c; w=Counter(inv.get(int(z),'?') for z in a[q] if z!=c).most_common(3); print('%-18s %4d верно %.2f  %s'%(inv[c],n,(a[q]==c).mean(),w))
np.save('X20s.npy',X); np.save('Y20s.npy',Y); np.save('R20s.npy',R); np.save('P20s.npy',p)
