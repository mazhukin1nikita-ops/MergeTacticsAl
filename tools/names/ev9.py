import json,sys; from truth9 import truth; from collections import defaultdict,Counter
T=defaultdict(list); [T[f].append((s,x,y,n)) for f,s,x,y,n,_ in truth()]
def add():
    # Отметки телефона: лужи, башни и надписи — «пусто», остальные вырезки — настоящие войска.
    src=open('/home/claude/w/net/lab9.py').read(); i=src.index('def a('); j=src.index('L=[('); g={'M':{}}; exec(src[i:j],g); E=json.load(open('ex9.json'))
    for i,n in g['M'].items(): T[E[i][2]].append((E[i][1],E[i][3],E[i][4],n))
add()
def sc(fr,lo):
    ok=tot=miss=junk=jt=0; by=defaultdict(Counter)
    for f,L in T.items():
        if f<=lo: continue
        q=fr.get(f,[]); used=set()
        for s,x,y,n in sorted(L,key=lambda z:z[3]=='none'):
            c=sorted((((t[1]-x)**2+(t[2]-y)**2)**.5,i) for i,t in enumerate(q) if i not in used)
            if n=='none': jt+=1; junk+=bool(c and c[0][0]<1.); continue
            if not c or c[0][0]>1.6: miss+=1; continue
            i=c[0][1]; used.add(i); tot+=1; ok+=q[i][3]==n; by[n][q[i][3]]+=1
    return 'имя %.3f из %d, не видно %d, призраков %d из %d'%(ok/max(1,tot),tot,miss,junk,jt),by
if __name__=='__main__':
    for m in sys.argv[1:]:
        fr={}
        for l in open('/tmp/q_%s_b9.jsonl'%m): d=json.loads(l); fr[d['f']]=[(t[1],t[2],t[3],t[5]) for t in d['tracks'] if t[4] and t[7]<.3]
        for lo in (0,92): a,by=sc(fr,lo); print(m,'весь бой' if lo==0 else 'кадры 93+',a)
        print('  ',' '.join('%s:%s'%(n,by[n].most_common(2)) for n in ('barbarian_king','giant_skeleton','dart_goblin','tombstone','baby_dragon','firecracker','royal_recruit')))
        print('   список карт:',d['seen'])
