# want.py кусок — подписанные часики: сторона время x y карта
import pickle,sys,os
nm=sys.argv[1]; Q=pickle.load(open('/home/claude/w/tw/p/%s.pkl'%nm,'rb'))['Q']; L={}; exec(open('/home/claude/w/tw/l/%s.py'%nm).read(),L)
I=sorted((k for k,q in enumerate(Q) if q['s']==1),key=lambda k:Q[k]['on'])
for l in L.get('RED','').split('\n'):
    z=l.split()
    for j in z[1:]:
        if z[0]!='none': q=Q[I[int(j)]]; print(1,'%.2f'%q['on'],q['x'],q['y'],z[0])
M={int(j):z[0] for z in (l.split() for l in L.get('OWN','').split('\n')) if z for j in z[1:]}
for q in Q:
    if q['s']==0 and M.get(q.get('card',-1),'none')!='none': print(0,'%.2f'%q['on'],q['x'],q['y'],M[q['card']])
