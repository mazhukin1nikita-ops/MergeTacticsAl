# Имена следов на всех размеченных записях. args: метка …  файлы /tmp/q_<метка>_<запись>.jsonl
import json,sys,io,contextlib; from collections import defaultdict,Counter; from truth7 import truth
from base import PH
with contextlib.redirect_stdout(io.StringIO()):
    from phone_lab import items; I=list(items())
T=defaultdict(lambda: defaultdict(list))
for r,f,x,y,s,n in I: T[r][f].append((s,x,y,n))
for f,s,x,y,n,_ in truth(): px=7.4628+x*29.1708; py=141+y*23.4134; T['b7'][f].append((s,(px-PH[0])/PH[2],(py-PH[1])/PH[3],n))
SM=('bat','skeleton')
def one(fn,tr):
    ok=tot=miss=junk=jt=0; seen=[]; by=defaultdict(Counter)
    for l in open(fn):
        d=json.loads(l); seen=d['seen']; q=[t for t in d['tracks'] if t[4] and t[7]<.3]; used=set()
        for s,x,y,n in tr.get(d['f'],[]):
            c=sorted((((t[2]-x)**2+(t[3]-y)**2)**.5,i) for i,t in enumerate(q) if i not in used and (n=='none' or t[1]==s)); g=lambda i:q[i][5]==n or n in SM and q[i][5] in SM
            if n=='none': jt+=1; junk+=bool(c and c[0][0]<1.0 and not any(((t[1]-q[c[0][1]][2])**2+(t[2]-q[c[0][1]][3])**2)**.5<1.2 for t in tr[d['f']] if t[3]!='none')); continue
            if not c or c[0][0]>1.9: miss+=1; continue
            near=[i for r,i in c if r<1.3] or [c[0][1]]; i=next((i for i in near if g(i)),near[0]); used.add(i); tot+=1; ok+=g(i); by[n][q[i][5]]+=1
    return ok,tot,miss,junk,jt,seen,by
if __name__=='__main__':
    for m in sys.argv[1:]:
        S=[0]*5; o=[]
        for r in ('b7','b6','rec4','rec5','b2','rec3','b1'):
            try: a=one('/tmp/q_%s_%s.jsonl'%(m.lstrip('+'),r),T[r])
            except FileNotFoundError: continue
            for i in range(5): S[i]+=a[i]
            o.append('%s %.2f(-%d,%d/%d)'%(r,a[0]/max(1,a[1]),a[2],a[3],a[4]))
            if m[0]=='+': print(r,a[5]); [print('    ',n,sum(c.values()),c.most_common(4)) for n,c in sorted(a[6].items(),key=lambda z:-sum(z[1].values()))[:9]]
        print(m,'имя %.3f из %d, не видно %d, мусор %d/%d | '%(S[0]/max(1,S[1]),S[1],S[2],S[3],S[4]),' '.join(o))
