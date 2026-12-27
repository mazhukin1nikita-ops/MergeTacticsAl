exec(open('fitcard.py').read().split("print('сейчас'")[0])
from itertools import product
best=(score(119,102,94,1036,120)[0],119,102,94,1036,120); print(best)
# спуск по координатам
for step in (3,1.5):
    go=True
    while go:
        go=False
        for j in range(1,6):
            for d in (-step,step):
                c=list(best); c[j]+=d; r=score(*c[1:])[0]
                if r>best[0]+1e-4: c[0]=r; best=tuple(c); go=True
print(best,flush=True)
def sn(x0,y0,w,h):
    q=(emb([crop(m,x0,y0,w,h) for m in F])@M.T).max(1); return np.sort(q)[3:].mean()
b=(sn(29.6,1138.4,41,51.4),29.6,1138.4,41,51.4); print(b)
for step in (3,1.5):
    go=True
    while go:
        go=False
        for j in range(1,5):
            for d in (-step,step):
                c=list(b); c[j]+=d; r=sn(*c[1:])
                if r>b[0]+1e-4: c[0]=r; b=tuple(c); go=True
print(b)
