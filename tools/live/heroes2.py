exec(open('heroes.py').read().split("real=")[0])
R={k:emb([crop(cv2.imread(f'../{r}/f_{f:04d}.jpg'),119+102*s_,1036,94,118.5)])[0] for k,(r,f,s_) in {'barbarian-barrel-hero':('rec3',24,2),'skeletons-ev1':('rec3',100,1)}.items()}
G=emb([crop(cv2.imread('../rec3/f_0030.jpg'),323,1036,94,118.5)])[0]
def cut(k,t,b,l,r): 
    m=icon(k); h,w,_=m.shape; return m[int(h*t):int(h*(1-b)),int(w*l):int(w*(1-r))]
for k in R:
    best=max(((float(E1(cut(k,t,b,s_,s_))@R[k]),t,b,s_) for t in np.arange(.06,.24,.02) for b in np.arange(0,.1,.02) for s_ in np.arange(0,.1,.02)),default=None); print(k,best)
t,b,s_=.1,.02,.04
H=[f[:-4] for f in sorted(os.listdir(D)) if 'hero' in f]
EV=np.stack([E1(cut(k,t,b,s_,s_)) for k in H]); print('ближайшие чужие:')
for k,e in zip(H,EV): q=M@e; o=np.argsort(-q)[:2]; print('  ',k,[(n[j],round(float(q[j]),2)) for j in o])
C=EV@EV.T; np.fill_diagonal(C,0); 
for i,k in enumerate(H): j=np.argsort(-C[i])[:2]; print('  ',k,[(H[x],round(float(C[i,x]),2)) for x in j])
np.save('hero_ev.npy',EV); open('hero_names.txt','w').write('\n'.join(H)); print(t,b,s_)

A2=A+'cards_vec.txt'; L=[l for l in open(A2) if '_hero' not in l.split(' ')[0]]; fx={'mini_pekka':'minipekka'}
def ln(k,e): return k+' '+' '.join('%.4f'%x for x in e)+'\n'
for k,e in zip(H,EV):
    k=k.replace('-','_').replace('_ev1',''); base=k[:-5]; L.append(ln(fx.get(base,base)+'_hero',e))
L.append(ln('barbarian_barrel_hero',R['barbarian-barrel-hero'])); L.append(ln('barbarian_barrel_hero',G))
open(A2,'w').writelines(L); print(len(L)); assert all(x.split(' ')[0][:-5] in n for x in L if '_hero ' in x[:40])
