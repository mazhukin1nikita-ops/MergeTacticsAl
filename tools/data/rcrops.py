"""Вырезки войск из наборов Roboflow в том же виде, что и у общего набора: окно 110 точек кадра 568×896 → 98×98 (серединка 72×72 — вход сети имён).
Кадры у авторов растянуты, поэтому у каждой раскладки свой масштаб [SC]: сколько точек картинки в одной точке кадра 568×896. Начальное значение — по расстоянию между башнями, точное — где сеть имён ошибается реже.
Из «размноженных» копий берём ту, где рамки мельче всего: её меньше всех увеличивали обрезкой. rcrops.py файл.zip разметка.csv выход"""
import sys,os,csv,json,zipfile,re; import numpy as np,cv2; from collections import defaultdict
P=98; WIN=72/110.; cv2.setNumThreads(1)
SC={'rf_char':lambda im:(.82,.8),'rf_enemy':lambda im:(.88,.47),'rf_crai':lambda im:(640/568,640/896)}
def patch(im,cx,by,sx,sy):
    """(cx, by) — середина низа рамки в точках картинки"""
    h=P/WIN/2; kx,ky=WIN/sx,WIN/sy; z=im; M=np.float32([[kx,0,P/2-cx*kx],[0,ky,P/2-(by-42.25*sy)*ky]]); return cv2.warpAffine(z,M,(P,P),flags=cv2.INTER_CUBIC,borderMode=cv2.BORDER_CONSTANT)
def boxes(Z,n): return [list(map(float,l.split())) for l in Z.read(re.sub(r'(^|/)images/',r'\1labels/',n).rsplit('.',1)[0]+'.txt').decode().splitlines() if l.strip()]
def pick(Z,L):
    if len(L)==1: return L[0]
    return min(L,key=lambda n:np.mean([b[3]*b[4] for b in boxes(Z,n)] or [1]))
def main(zp,cs,O,scale=None):
    Z=zipfile.ZipFile(zp); R=list(csv.DictReader(open(cs,encoding='utf8'))); nm={int(r['orig_id']):r for r in R}; src=R[0]['source']; G=defaultdict(list)
    for n in Z.namelist():
        if re.search(r'images/[^/]+\.(jpe?g|png|webp)$',n,re.I): G[os.path.basename(n).split('.rf.')[0]].append(n)
    X=[];I=[]
    for g in sorted(G):
        n=pick(Z,G[g]); B=boxes(Z,n)
        if not B: continue
        im=cv2.imdecode(np.frombuffer(Z.read(n),np.uint8),1); H,W=im.shape[:2]; sx,sy=(scale or SC[src])(im)
        for b in B:
            r=nm.get(int(b[0]))
            if not r: continue
            X.append(patch(im,b[1]*W,(b[2]+b[4]/2)*H,sx,sy)[:,:,::-1]); I.append((g,len(G[g]),int(r['cls']),r['name'],r['side'],round(b[1],4),round(b[2],4),round(b[3],4),round(b[4],4)))
    os.makedirs(O,exist_ok=True); np.save('%s/%s_X.npy'%(O,src),np.array(X,np.uint8)); json.dump(I,open('%s/%s_I.json'%(O,src),'w')); print(src,'вырезок',len(X),'картинок',len({i[0] for i in I}))
if __name__=='__main__': main(*sys.argv[1:4])
