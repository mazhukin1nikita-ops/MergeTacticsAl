import re,sys,statistics as st
A=[]
for b in sys.argv[1:]:
    D='/home/claude/w/%s/'%b; g={}; put=[]
    for l in open(D+'battle.txt',errors='ignore'):
        m=re.match(r'\[(\d+):(\d+):([\d.]+)\] f(\d+) \| (.*)',l)
        if not m: continue
        t=int(m[1])*3600+int(m[2])*60+float(m[3]); f=int(m[4]); x=m[5]
        if x.startswith('ВИЖУ') and f not in g:
            e=re.search(r'"eyes":(\d+)',x); k=re.search(r'"think":(\d+)',x); g[f]=t-(int(e[1])+int(k[1]))/1000 if e and k else t-.3
        q=re.match(r'Ставлю «(.+?)» в клетку (\d+), (\d+)',x)
        if q: put.append((t,f,q[1],int(q[2]),int(q[3])))
    d=[]
    for l in open('/tmp/dial_%s.txt'%b):
        f=int(l[:4]); 
        for m in re.finditer(r'm\(([\d.-]+),([\d.-]+)\)([\d.]+)',l):
            if f in g: d.append((g[f],f,float(m[1]),float(m[2]),float(m[3])))
    R=[]
    for t,f,n,x,y in put:
        q=[z for z in d if t<z[0]<t+3.2 and abs(z[2]-x)<2 and abs(z[3]-y)<2.6 and .03<z[4]<.97]
        if q: z=min(q); s=z[0]-z[4]; R.append(s-t); A.append((n,s-t,s-g.get(f,t)))
    print(b,'ходов',len(put),'часики у',len(R),'от решения до часиков, с:',sorted(round(r,2) for r in R))
print('все: медиана от решения %.2f, от кадра %.2f, n=%d'%(st.median(a[1] for a in A),st.median(a[2] for a in A),len(A))); q=sorted(a[1] for a in A); print('10%% %.2f 90%% %.2f'%(q[len(q)//10],q[len(q)*9//10]))
