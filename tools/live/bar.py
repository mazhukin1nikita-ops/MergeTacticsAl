import cv2,numpy as np,json,glob,sys
X={0:(88,154),1:(407,473),3:(88,154),4:(407,473)}
def strip(m,i):
    x0,x1=X[i]; y0,y1=((212,216) if i>=3 else (732,735)); return m[y0:y1,x0:x1].astype(int).mean(0)
def fill(m,i):
    s=strip(m,i); b,g,r=s[:,0],s[:,1],s[:,2]
    if i>=3: on=(r-g>105)&(r>180); off=(r<135)&(g<75)&(r>45)&(b<130)
    else: on=(b>195)&(g>150)&(b-r>50); off=(b<140)&(r<75)&(b-r>10)
    k=len(on); best=None
    # лучшая граница: слева включено, справа выключено
    c1=np.concatenate([[0],np.cumsum(on)]); c0=np.concatenate([[0],np.cumsum(off)]); sc=[c1[q]+(c0[k]-c0[q]) for q in range(k+1)]
    q=int(np.argmax(sc)); return q/k, sc[q]/k
if __name__=='__main__':
    for rec in ('rec3','b1','b2'):
        D={}
        for l in open(rec+'/battle.txt'):
            if 'ВИЖУ {' in l: D[int(l.split('] f')[1].split(' ')[0])]=json.loads(l.split('ВИЖУ ')[1])
        for i in X:
            o=[]; low=0
            for f,d in D.items():
                m=cv2.imread(f'{rec}/f_{f:04d}.jpg')
                if m is None: continue
                q,s=fill(m,i)
                if s<.85: low+=1; continue
                o.append((d['hp'][i],round(q*100)))
            u={}; [u.setdefault(a,[]).append(b) for a,b in o]
            print(rec,i,'не видно',low,{a:(min(b),int(np.median(b)),max(b),len(b)) for a,b in sorted(u.items())})
