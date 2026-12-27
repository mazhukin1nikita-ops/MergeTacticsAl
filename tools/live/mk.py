# кадры телефона из настоящих вырезок: поле — как в KataCR для экрана 2,22; панель и часы — из проверочных картинок BuildABot
from ev import *; import os
T='/home/claude/pbatch/nov/tests/data/'; rd=lambda f:cv2.cvtColor(cv2.imread(f),cv2.COLOR_BGR2RGB)
def phone(arena,cards,el,clock,W=1080,H=2400,rect=(0.020,0.070,0.960,0.690),hud=18,clk=40,half=True):
    im=np.full((H,W,3),(40,60,90),np.uint8); k=W/368
    x,y,w,h=rect; a=cv2.resize(arena,(round(w*W),round(h*H)),interpolation=cv2.INTER_CUBIC); X=round(x*W);Y=round(y*H); im[Y:Y+a.shape[0],X:X+a.shape[1]]=a
    P=lambda l,t,r,b:(round(l*k),round(H-(652-t)*k-hud),round(r*k),round(H-(652-b)*k-hud))
    im[P(0,535,368,652)[1]:]=(20,110,200)
    def put(i,box): x0,y0,x1,y1=box; im[y0:y1,x0:x1]=cv2.resize(i,(x1-x0,y1-y0),interpolation=cv2.INTER_AREA)[:im.shape[0]-y0]
    put(rd(T+'cards/%s.jpg'%cards[0]),P(27,610,55,645))
    for i,c in enumerate(cards[1:]): put(rd(T+'cards/%s.jpg'%c),P(87+i*66,546,87+i*66+61,622))
    put(rd(T+'elixir/elixir_%d.png'%el),P(100,618,360,646))
    put(rd(T+'numbers/%s.png'%clock),(round(304*k),round(31*k+clk),W,round(68*k+clk)))
    return cv2.resize(im,(W//2,H//2),interpolation=cv2.INTER_LINEAR) if half else im
def save(im,f): cv2.imwrite(f+'.png',cv2.cvtColor(im,cv2.COLOR_RGB2BGR)); a=im.astype(np.uint32); open(f+'.raw','wb').write(struct.pack('>ii',im.shape[1],im.shape[0])+((255<<24)|(a[...,0]<<16)|(a[...,1]<<8)|a[...,2]).astype('>u4').tobytes())
import struct
if __name__=='__main__':
    os.makedirs('ph',exist_ok=True); r=random.Random(5); F=[f for f in frames(6939,3,'*') if len(labels(f))>=3 and 'WTY' in f]+[f for f in frames(6939,4,'OYASSU*') if len(labels(f))>=3][:40]; r.shuffle(F); info=[]
    A=['archers','cannon','goblin_barrel','knight','minipekka','musketeer','witch']
    for i,f in enumerate(F[:40]):
        c=r.sample(A,5); el=r.choice([0,1,3,7,10]); ck=r.choice(['timer_1_01','timer_2_29','timer_overtime_1_59']); hud=r.choice([0,18,40,70]); clk=r.choice([0,40,75]); 
        rect=[(0.020,0.070,0.960,0.690),(0.021,0.073,0.960,0.700)][i%2]; W,H=[(1080,2400),(1080,2338)][i%2]
        save(phone(load(f),c,el,ck,W,H,rect,hud,clk),'ph/%02d'%i); info.append('%02d|%s|%d|%s|%d|%d|%s|%s'%(i,' '.join(c),el,ck,hud,clk,' '.join('%s:%d:%.2f:%.2f'%(l[0],l[1],*tile(l)) for l in labels(f)),'%f %f'%((556/568*rect[2])/18, rect[1]+64/896*rect[3])))
    open('ph/info.txt','w').write('\n'.join(info))
