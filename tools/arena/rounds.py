import re,sys
import os
W=os.environ.get('RECS','.')+'/'  # папка с записями
C=dict(re.findall(r'Troop\("(\w+)", (\d)',open('app/src/main/java/com/mergetacticsai/map/Simulator.kt').read()))
out=[]
for m in ('m9','m10','m11','m13','m14'):
    R={}; mod='NONE'; ev=[]
    for l in open(W+m+'/timeline.txt'):
        t=re.match(r'\[(\d+):(\d+):([\d.]+)\]',l)
        if not t: continue
        s=int(t[1])*3600+int(t[2])*60+float(t[3])
        z=re.search(r'Модификатор «(.*?)»',l)
        if z: mod=z[1]
        q=re.search(r'ВИЖУ р(\d) здоровье=(\S+).*?слияний=(\d+).*?эликсир=(\S+).*?время=([\d,]+) поле=(\S+).*?магазин: (.*?) \| руки: (.*?) \|',l)
        if q:
            u=[]
            for x in q[8].split(', '):
                a=re.match(r'(\S+)=(\w+?)(\*+)(!?)$',x)
                if a and a[1]!='летит': u.append(('b' if a[1][0]=='с' else 'f',a[2],len(a[3])))
            R.setdefault(int(q[1]),[]).append((s,q[2],int(q[3]),q[4],float(q[5].replace(',','.')),q[7],u))
        z=re.search(r'\| Куплено: «(.*?)», цена (\d)',l)
        if z: ev.append((s,'b',int(z[2])))
        z=re.search(r'\| (Продан лишний|Продано с поля)',l)
        if z: ev.append((s,'s',0))
    for r,v in R.items():
        a=v[0]; b=v[-1]; L=10+5*r; t0,t1=a[0],b[0]
        nb=sum(1 for e in ev if e[1]=='b' and t0-.3<=e[0]<=t1+.8); ns=sum(1 for e in ev if e[1]=='s' and t0<=e[0]<=t1+.8)
        T=[e[0] for e in ev if e[1]=='b' and t0-.3<=e[0]<=t1+.8]; g=sorted(y-x for x,y in zip(T,T[1:])); med=g[len(g)//2] if g else 0
        shop=','.join(re.sub(r'\d?[+-]?↑?$','',x) for x in a[5].split(', '))
        f=lambda u:','.join(f'{p} {n}{z}' for p,n,z in u)
        out.append('|'.join([m,str(r),a[3],'%.1f'%(a[4]*L),str(a[2]),f(a[6]),shop,a[1],mod,f(b[6]),str(nb),str(ns),'%.2f'%med,str(b[2]-a[2]),b[3]]))
open(W+'rounds.txt','w').write('\n'.join(out)); print('\n'.join(out))
