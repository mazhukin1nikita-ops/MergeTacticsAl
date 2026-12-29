import cv2,numpy as np,onnxruntime as ort,json
U='/mnt/user-data/uploads/'; F=['c069be42','0d6fdff9','89260af2','8c87abe7','4a6027ca','11f62380','1c77ffae','406e787e']
A='/home/claude/w/MergeTacticsAI/app/src/main/assets/live/'
S=ort.InferenceSession(A+'cards.onnx',providers=['CPUExecutionProvider']); V=[l.split() for l in open(A+'cards_vec.txt') if l.strip()]; N=[v[0] for v in V]; M=np.array([[float(x) for x in v[1:]] for v in V],np.float32)
im=[cv2.cvtColor(cv2.imread(U+f+'-image.jpg'),cv2.COLOR_BGR2RGB) for f in F]; print([i.shape for i in im])
# ряды: верх рамки карты; столбцы: левый край
Y={0:[402,857,1312,1782],1:[262,717,1167,1617],2:[267,718,1170,1620],3:[295,750,1200,1650],4:[262,712,1165,1615],5:[287,752,1190,1645],6:[268,720,1172,1622],7:[452,902,1355,1808]}
X=[36,297,558,819]
def emb(c): b=np.stack([cv2.resize(x,(56,72),interpolation=cv2.INTER_AREA) for x in c]).astype(np.uint8); return S.run(None,{'images':b})[0]
def crops(dx,dy,w,h):
    o=[];k=[]
    for a in range(8):
        for r,y in enumerate(Y[a]):
            for c,x in enumerate(X):
                p=im[a][y+dy:y+dy+h,x+dx:x+dx+w]
                if p.shape[:2]!=(h,w): continue
                o.append(p); k.append((a,r,c))
    return o,k
if __name__=='__main__':
    best=[]
    for w in (190,205,220):
        for h in (200,215,230,245,260,275):
            for dy in (0,10,20,35):
                o,k=crops((224-w)//2,dy,w,h); e=emb(o); s=e@M.T; best.append((float(np.sort(s.max(1))[::-1][:110].mean()),w,h,dy))
    best.sort(reverse=True); print(best[:6])
