# patch.py видео вид имя — вырезки 128x128 вокруг часиков для каждого розыгрыша (jpg в pickle)
import sys,subprocess,cv2,numpy as np,pickle
from plays import LAY,cut
v,lay,nm=sys.argv[1:4]; L=LAY[lay]; fps=L['fps']; D=pickle.load(open('o/%s.pkl'%nm,'rb')); Q=D['Q']; need={}
for k,q in enumerate(Q):
    q['p']=[]; q['tau']=[]
    for i in range(int(np.ceil((q['on']+.3)*fps)),int((q['on']+2.35)*fps)+1): need.setdefault(i,[]).append(k)
a=subprocess.Popen(['ffmpeg','-loglevel','error','-i',v,'-vf','fps=%d,%s'%(fps,L['vf']),'-f','rawvideo','-pix_fmt','bgr24','-'],stdout=subprocess.PIPE); i=0; N=540*1200*3
while True:
    b=a.stdout.read(N)
    if len(b)<N: break
    if i in need:
        im=np.frombuffer(b,np.uint8).reshape(1200,540,3)
        for k in need[i]: q=Q[k]; q['p'].append(cv2.imencode('.jpg',cut(im,q['x'],q['y']),[1,92])[1].tobytes()); q['tau'].append(i/fps-q['on'])
    i+=1
pickle.dump(dict(Q=Q,use=D['use'],names=D['names']),open('p/%s.pkl'%nm,'wb')); print(nm,len(Q),'вырезок',sum(len(q['p']) for q in Q))
