# набор: (вырезка, карта, сторона, розыгрыш, доля секунды, бой)
import pickle,glob,os,cv2,numpy as np,collections
def load(names=None):
    X=[];Y=[];S=[];P=[];T=[];B=[]; n=0; C=collections.Counter()
    for f in sorted(glob.glob('/home/claude/w/tw/l/*.py')):
        nm=os.path.basename(f)[:-3]
        if names and nm not in names: continue
        L={}; exec(open(f).read(),L); Q=pickle.load(open('/home/claude/w/tw/p/%s.pkl'%nm,'rb'))['Q']; I=sorted((k for k,q in enumerate(Q) if q['s']==1),key=lambda k:Q[k]['on']); lab={}
        for key in ('RED','SK'):
            for l in L.get(key,'').split('\n'):
                z=l.split()
                for j in z[1:]: lab[I[int(j)]]=z[0]
        own={int(j):l.split()[0] for l in L.get('OWN','').split('\n') if l.strip() for j in l.split()[1:]}
        for k,q in enumerate(Q):
            c=lab.get(k) if q['s']==1 else (q['ownname'] or None) if 'ownname' in q else own.get(q.get('card',-1))
            if c in ('log','fireball','zap','arrows','snowball','barb_barrel','rocket','poison'): c=None
            if c is None or not q['p']: continue
            C[(c,q['s'])]+=1
            for p,t in zip(q['p'],q['tau']): X.append(cv2.imdecode(np.frombuffer(p,np.uint8),1)); Y.append(c); S.append(q['s']); P.append(n); T.append(t); B.append((nm,q['on']))
            n+=1
    return np.stack(X),np.array(Y),np.array(S),np.array(P),np.array(T,np.float32),B,C
if __name__=='__main__':
    X,Y,S,P,T,B,C=load(); print(X.shape,'розыгрышей',P.max()+1,'карт',len(set(Y))); print(sorted(((n,c) for c,n in C.items()),reverse=True))
