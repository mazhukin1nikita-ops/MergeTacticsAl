import numpy as np
M=np.load('metaG.npy',allow_pickle=True)
C={'magic_archer':'13','mega_knight':'12 19 101 109 114 120 126','knight':'20 79 94','firecracker':'29 118','dark_prince':'37 80 89 90 95','musketeer':'42 43 87','boss_bandit':'45 47 50 53 60 107 115','valkyrie':'58','royal_giant':'61 66 71 77 83 88','princess':'117 122','giant':'125'}
X_='8 11 15 24 30 31 49 55 56 57 91 96 98 100 102 104 105 121'
y=[m[5] if m[5]!='junk' else '' for m in M]
for k,v in C.items():
    for i in v.split(): y[int(i)]=k
for i in X_.split(): y[int(i)]=''
np.save('yG.npy',np.array(y))
ok=[(m[5]==v,m[6]>.85,m[2]) for m,v in zip(M,y) if v]
print('0.19-0.20 на новых записях:',len(ok),'верно %.3f'%np.mean([a for a,_,_ in ok]),'уверенные %.3f верно %.3f'%(np.mean([b for _,b,_ in ok]),np.mean([a for a,b,_ in ok if b])))
