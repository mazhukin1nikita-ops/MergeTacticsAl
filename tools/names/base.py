import sys; sys.path.insert(0,'/home/claude/w/eye')
from ev import *            # labels, warp, D, G, U, norm
SEG='/tmp/crdseg/images/segment/'; SC=30.889/29.268   # кадр набора крупнее телефонного
TW,TH=30.889,25.0; S=72; WIN=110                     # окно вырезки в точках кадра набора: 3,56 клетки
REC={'b1':124,'b2':83,'rec3':158,'rec4':166,'rec5':237,'b6':92}
PH=(6.588,138.6,29.268,23.4934)
def phone(rec,n):
    im=cv2.cvtColor(cv2.imread(f'/home/claude/w/{rec}/f_{n:04d}.jpg'),cv2.COLOR_BGR2RGB)
    # в вид набора: клетка 30,889 x 25, поле с (6,64)
    A=np.float32([[TW/PH[2],0,6-PH[0]*TW/PH[2]],[0,TH/PH[3],64-PH[1]*TH/PH[3]]]); return cv2.warpAffine(im,A,(568,896),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
def load(j):
    b=j[:-5]+'.jpg'; im=cv2.imread(b); return cv2.cvtColor(im,cv2.COLOR_BGR2RGB)
# окно для войска, чья нижняя точка в клетке (x, y+0.65): как даёт сеть «где войско»
def window(x,y): cx=6+x*TW; cy=64+y*TH-26; return cx-WIN/2,cy-WIN/2
def crop(im,x,y,zoom=1.):
    a,b=window(x,y); w=WIN*zoom; c=(a+WIN/2,b+WIN/2); M=np.float32([[S/w,0,S/2-c[0]*S/w],[0,S/w,S/2-c[1]*S/w]]); return cv2.warpAffine(im,M,(S,S),flags=cv2.INTER_AREA if 0 else cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT)
