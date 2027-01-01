import re,pickle,sys,glob
from collections import defaultdict
lab=sys.argv[1]; G=float(sys.argv[2]); S=float(sys.argv[3]); H=int(sys.argv[4])
R=[]
for f in sorted(glob.glob('/tmp/r4_b*%s.txt'%lab)):
    nm=re.search(r'r4_(b\d+)',f)[1]
    try: Q=pickle.load(open('/home/claude/w/tw/p/%s.pkl'%nm,'rb'))['Q']; L={}; exec(open('/home/claude/w/tw/l/%s.py'%nm).read(),L)
    except Exception: continue
    I=sorted((k for k,q in enumerate(Q) if q['s']==1),key=lambda k:Q[k]['on']); T={}
    for l in L['RED'].split('\n'):
        z=l.split()
        for j in z[1:]: T[I[int(j)]]=z[0]
    P=[]
    for l in open(f,encoding='utf-8'):
        m=re.match(r'PUT (-?[\d.]+) \((-?[\d.]+) (-?[\d.]+)\) .*card (\S+)',l)
        if m: P.append((float(m[1]),float(m[2]),float(m[3]),m[4]))
    D=[(q['on'],q['x'],q['y']) for q in Q if q['s']==1]
    if not P: continue
    s=max((sum(any(abs(t+s-a)<1 and abs(x-b)<1 and abs(y-c)<1 for a,b,c in D) for t,x,y,_ in P),-abs(s),s) for s in [k*.25 for k in range(-60,60)])[2]
    # время спора — время боя; PUT — время тика: сдвиг ищем так же
    Z=defaultdict(list)
    for l in open(f,encoding='utf-8'):
        m=re.search(r'спор ([\d.]+) часики (\S+) перевес (\S+) ответ (\S+) взглядов (\d+) \| глаза (\S+) перевес (\S+) кадров (\d+) значков (\d+) след (\d+), через (\S+) с',l)
        if m: Z[round(float(m[1])*2)/2].append((m[2],float(m[3]),float(m[4]),int(m[5]),m[6],float(m[7]),int(m[8]),int(m[9]),float(m[11])))
    R.append((nm,Z,T,Q,s,P))
good=bad=0
for nm,Z,T,Q,s,P in R:
    # сдвиг времени боя к Q: подбираем по PUT (они в тике), считаем Δ=тик−время боя по совпадению мест не нужно — берём ближайшую карту по времени с поправкой
    best=None
    for d in [k*.25 for k in range(-80,80)]:
        c=sum(any(abs(t+d-(p[0]))<.6 for p in P) for t in Z)
        if best is None or (c,-abs(d))>(best[0],-abs(best[1])): best=(c,d)
    d=best[1]
    for t,l in sorted(Z.items()):
        q=next((x for x in l if x[5]>=G and x[2]<=S and x[6]>=H and x[7]>=min(3,H)),None)
        if not q: continue
        n=min(P,key=lambda p:abs(p[0]-t-d)); k=[k for k in T if abs(Q[k]['x']-n[1])<1 and abs(Q[k]['y']-n[2])<1 and abs(Q[k]['on']-n[0]-s)<2.2]; tr=T[k[0]] if k else '('+n[3]+')'
        ok=tr.strip('()')==q[4]; good+=ok; bad+=not ok; print('да ' if ok else 'НЕТ',nm,t,'часики',q[0],q[2],'глаза',q[4],q[5],'через',q[8],'| на деле',tr)
print('глаза правы',good,'нет',bad)
