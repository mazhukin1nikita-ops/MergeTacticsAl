import json,sys,re; from truth8 import truth; from collections import defaultdict,Counter
T=defaultdict(list); [T[f].append((s,x,y,n)) for f,s,x,y,n,_ in truth()]
def sc(fr):
    ok=tot=miss=junk=jt=0; by=defaultdict(Counter)
    for f,L in T.items():
        q=fr.get(f,[]); used=set()
        for s,x,y,n in L:
            c=sorted((((t[1]-x)**2+(t[2]-y)**2)**.5,i) for i,t in enumerate(q) if i not in used)
            if n=='none': jt+=1; junk+=bool(c and c[0][0]<1.); continue
            if not c or c[0][0]>1.6: miss+=1; continue
            i=c[0][1]; used.add(i); tot+=1; ok+=q[i][3]==n; by[n][q[i][3]]+=1
    return 'имя %.3f из %d, не видно %d, мусор %d/%d'%(ok/max(1,tot),tot,miss,junk,jt),by
for m in sys.argv[1:]:
    fr={}
    for l in open('/tmp/q_%s_b8.jsonl'%m): d=json.loads(l); fr[d['f']]=[(t[1],t[2],t[3],t[5]) for t in d['tracks'] if t[4] and t[7]<.3]
    a,by=sc(fr); print(m,a,'|',' '.join('%s:%s'%(n,by[n].most_common(2)) for n in ('furnace','berserker','valkyrie','barbarian')))
