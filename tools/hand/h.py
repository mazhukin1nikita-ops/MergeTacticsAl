from g import *
best=[]
for w in (212,220,228,236):
    for h in (268,280,292,300):
        for dy in (-12,-6,0,6): o,k=crops((224-w)//2,dy,w,h); s=emb(o)@M.T; best.append((float(np.sort(s.max(1))[::-1][:110].mean()),w,h,dy))
best.sort(reverse=True); print(best[:4]); _,w,h,dy=best[0]
o,k=crops((224-w)//2,dy,w,h); s=emb(o)@M.T
for i,(a,r,c) in enumerate(k):
    j=np.argsort(-s[i])[:2]; print('%d/%d/%d %s %.2f (%s %.2f)'%(a,r,c,N[j[0]],s[i][j[0]],N[j[1]],s[i][j[1]]),end='; ')
    if c==3: print()
