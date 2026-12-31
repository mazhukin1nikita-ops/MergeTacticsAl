import numpy as np,torch,sys; from bench_m import *; from gen import IX,NONE
from collections import Counter,defaultdict
IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103); inv={v:k for k,v in IX.items()}
D={3:'bat electro_dragon skeleton knight barbarian cannon ice_wizard',1:'goblin wall_breaker skeleton electro_spirit bomb_tower mighty_miner magic_archer',2:'hunter goblin_hut spear_goblin baby_dragon barbarian bowler electro_giant'}
Y=np.load('Y21.npy');X=np.load('X21.npy');F=np.load('F21.npy');Z=np.load('Z21.npy'); te=np.nonzero((Z[:,0]==1)&(Z[:,1]==0)&(F>72)&(F<900))[0]; R={}
for net in sys.argv[1:]:
    m=Plain(104); m.load_state_dict(torch.load(net)); m.eval(); tot=[]
    def run(b):
        o=[]
        with torch.no_grad():
            for q in range(0,len(b),256): o.append(m(torch.from_numpy(b[q:q+256].copy()).permute(0,3,1,2).float()/255))
        return torch.cat(o).argmax(1).numpy()
    for k in (1,2,3):
        U=[l.split() for l in open('/home/claude/w/yt/w/o%d.txt'%k) if l[0]=='U']; b=np.fromfile('/home/claude/w/yt/w/o%d.bin'%k,np.uint8).reshape(-1,72,72,3); i=[j for j,z in enumerate(U) if z[3]=='1' and float(z[5])>2 and float(z[6])>=.45 and int(z[2])>72]; f={IX[n] for n in D[k].split()}; tot.append(np.array([c in f for c in run(b[i])]))
    a=np.concatenate(tot); p=run(X[te]); R[net]=(a,p); print(net,'все вырезки вторых половин: %d, имя из колоды %.3f; размеченные: %d верно %.3f'%(len(a),a.mean(),len(te),(p==Y[te]).mean()))
n=sys.argv[1:]; d=R[n[1]][0].astype(int)-R[n[0]][0]; print('прирост %+.3f ± %.3f'%(d.mean(),1.96*d.std()/len(d)**.5))
for c,q in Counter(Y[te].tolist()).most_common(): i=Y[te]==c; print('%-14s %3d  %.2f -> %.2f'%(inv[c] if c!=NONE else 'none',q,(R[n[0]][1][i]==c).mean(),(R[n[1]][1][i]==c).mean()))
