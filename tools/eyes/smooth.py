import numpy as np,collections
L=[]
for i in(10,11,12): L+=[[i]+l.split() for l in open(f'eye{i}.txt')]
seq=collections.defaultdict(list)
for j,l in enumerate(L):
    if l[2]=='own': seq[(l[0],int(l[3]))].append(j)
y=[None]*len(L); fix=[]
for k,v in seq.items():
    for q,j in enumerate(v):
        n=L[j][7]; p=float(L[j][8]); fr=int(L[j][1])
        w=[i for i in v[max(0,q-4):q+5] if abs(int(L[i][1])-fr)<=8]
        c=collections.Counter()
        for i in w: c[L[i][7]]+=float(L[i][8])
        a,s=c.most_common(1)[0]; t=sum(c.values())
        # прежнее и следующее войско то же самое -> кадр посередине тоже оно
        b=[L[i][7] for i in v[max(0,q-2):q] if fr-int(L[i][1])<=5]; e=[L[i][7] for i in v[q+1:q+3] if int(L[i][1])-fr<=5]
        if len(b)==2 and len(e)==2 and len(set(b+e))==1 and b[0]!='junk':
            y[j]=b[0]
            if b[0]!=n: fix.append((j,n,p,b[0]))
        elif p>.95 and a==n: y[j]=n
for j,l in enumerate(L):
    if l[2]!='own' and float(l[8])>.97: y[j]=l[7]
print('размечено',sum(v is not None for v in y),'из',len(y),'исправлено соседями',len(fix)); print(collections.Counter((a,b) for _,a,_,b in fix).most_common(25))
np.save('y12.npy',np.array([v or '' for v in y])); np.save('fix12.npy',np.array([f[0] for f in fix]))
