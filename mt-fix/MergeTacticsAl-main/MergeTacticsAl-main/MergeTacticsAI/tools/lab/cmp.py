import statistics as st
R={l.split()[0]:l.split() for l in open('/tmp/solo_r.txt')}; K={l.split()[0]:l.split() for l in open('/tmp/solo_k.txt')}
o=[(k,float(R[k][1]),float(K[k][1]),int(R[k][2]),int(K[k][2])) for k in K if 'НЕТ' not in R[k]+K[k]]
g=[x for x in o if x[1]>0 and x[2]>0]; d=[x[2]-x[1] for x in g]; print('первый удар: медиана %.2f с, |разница|<0,5 с у %d, <1 с у %d из %d'%(st.median(d),sum(abs(a)<.5 for a in d),sum(abs(a)<1 for a in d),len(d)))
r=[(abs(x[4]-x[3])/max(300,x[3]),x) for x in o]; print('урон в пределах 20%% у %d, 10%% у %d из %d'%(sum(a<=.2 for a,_ in r),sum(a<=.1 for a,_ in r),len(r)))
for a,x in sorted(r,reverse=True)[:30]: print('%.0f%%'%(a*100),x)
