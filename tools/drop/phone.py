# phone.py запись… — часики на записях с телефона: вырезки, свои карты по журналу
import sys,re,cv2,numpy as np,pickle
from plays import cut
RU={}
for f in ('duel/cards.txt','live/cards_extra.txt'):
    for l in open('/home/claude/w/MergeTacticsAI/app/src/main/assets/'+f,encoding='utf-8'):
        if l[:2]=='C ': z=l[2:].split('|'); RU[z[1]]=z[0]
def tm(a,b,c): a=int(a); return (a+(24 if a<12 else 0))*3600+int(b)*60+float(c)
for r in sys.argv[1:]:
    T={}; M=[]
    for l in open('/home/claude/w/%s/battle.txt'%r,encoding='utf-8'):
        m=re.match(r'\[(\d+):(\d+):([\d.]+)\] f(\d+) \| ВИЖУ',l)
        if m: T.setdefault(int(m[4]),tm(*m.groups()[:3]))
        m=re.match(r'\[(\d+):(\d+):([\d.]+)\] f\d+ \| Ставлю «(.*?)» в клетку (\d+), (\d+)',l)
        if m: M.append((tm(m[1],m[2],m[3]),RU.get(m[4],'?'),int(m[5])+.5,int(m[6])+.95))
    t0=min(T.values()); L=[]
    for l in open('/home/claude/w/tw/d/%s.txt'%r):
        f,s,x,y,d=l.split(); f=int(f); 
        if f not in T: continue
        t=T[f]-t0; d=float(d); x=float(x); y=float(y); s=int(s)
        q=next((q for q in reversed(L) if q['s']==s and abs(q['x']-x)<.7 and abs(q['y']-y)<.7 and t-q['last']<1.9 and d>=q['d']-.1),None)
        if q: q['last']=t; q['d']=d; q['n']+=1; q['ons'].append((d,t-d*.95))
        else: L.append(dict(s=s,x=x,y=y,last=t,d=d,n=1,ons=[(d,t-d*.95)]))
    Q=[]
    for q in L:
        a=[o for d,o in q['ons'] if d<.96]
        if not a and q['n']<2: 
            if q['ons'][0][0]<.96: continue
        q['on']=float(np.median(a)) if a else q['ons'][0][1]-.25; q['p']=[];q['tau']=[];q['card']=-1
        for f,t in T.items():
            u=t-t0-q['on']
            if .3<=u<=2.4:
                im=cv2.imread('/home/claude/w/%s/f_%04d.jpg'%(r,f))
                if im is not None: q['p'].append(cv2.imencode('.jpg',cut(im,q['x'],q['y']),[1,93])[1].tobytes()); q['tau'].append(u)
        if q['s']==0:
            c=[(abs(m[0]-t0+.45-q['on'])+abs(m[2]-q['x'])+abs(m[3]-q['y']),m[1]) for m in M if -1.6<q['on']-(m[0]-t0)<2.6 and abs(m[2]-q['x'])<1.2 and abs(m[3]-q['y'])<1.2]; q['ownname']=min(c)[1] if c else ''
        if q['p']: Q.append(q)
    pickle.dump(dict(Q=Q),open('/home/claude/w/tw/p/%s.pkl'%r,'wb')); print(r,'розыгрышей',len(Q),'своих',sum(q['s']==0 for q in Q),'с именем',sum(q.get('ownname','')!='' for q in Q),'соперника',sum(q['s']==1 for q in Q),'вырезок',sum(len(q['p']) for q in Q))
