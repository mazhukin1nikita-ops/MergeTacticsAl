# повторы: одинаковые картинки внутри набора и между наборами; согласие разметки с сетью
import numpy as np,json; from collections import Counter,defaultdict
for s,d in (('rf_char','rf1'),('rf_enemy','rf2')):
    X=np.load('/home/claude/w/%s/o/%s_X.npy'%(d,s),mmap_mode='r'); I=json.load(open('/home/claude/w/%s/o/%s_I.json'%(d,s))); B=Counter((i[0],i[2],tuple(i[5:])) for i in I); print(s,'повторных рамок',sum(v-1 for v in B.values())); g=np.array([x[20:78:4,20:78:4].mean(-1) for x in X],np.float32).reshape(len(X),-1); g-=g.mean(1,keepdims=True); g/=np.linalg.norm(g,axis=1,keepdims=True)+1e-6; n=0; ex=[]
    S=g@g.T; np.fill_diagonal(S,0); im=[i[0] for i in I]; c=np.array([i[2] for i in I]); a,b=np.nonzero(np.triu(S>.985)); k=[(x,y) for x,y in zip(a,b) if im[x]!=im[y]]; print('  почти одинаковых вырезок из разных кадров',len(k),'из них с разным именем',sum(c[x]!=c[y] for x,y in k))
    w=[i for i in I if not(0<=i[5]-i[7]/2+.003 and i[5]+i[7]/2<=1.003 and 0<=i[6]-i[8]/2+.003 and i[6]+i[8]/2<=1.003)]; z=[i for i in I if i[7]*i[8]<=1e-5]; print('  за краем',len(w),'пустых',len(z))
