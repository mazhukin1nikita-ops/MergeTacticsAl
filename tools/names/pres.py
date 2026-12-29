# Где на кадрах телефона точно нет войск: ответ нынешней сети и следы бота
from base import *; import json,pickle
o=ort.SessionOptions(); o.intra_op_num_threads=2; T=ort.InferenceSession('/home/claude/w/eye/units.onnx',o); R={}
for r,n in REC.items():
    tr={}
    for l in open(f'/tmp/r_{r}.jsonl'): d=json.loads(l); tr[d['f']]=[(q[2],q[3]) for q in d['tracks']]
    for i in range(1,n+1):
        im=phone(r,i); p=T.run(['pres'],{'images':warp(im)[None]})[0][0]; q=p.max(0); q=cv2.dilate(q,np.ones((3,3),np.uint8)); free=q<.12
        for k in (i-1,i,i+1):
            for x,y in tr.get(k,[]): free[max(0,int(y)-2):int(y)+3,max(0,int(x)-2):int(x)+3]=0 if q[min(31,max(0,int(y))),min(17,max(0,int(x)))]>.12 else free[max(0,int(y)-2):int(y)+3,max(0,int(x)-2):int(x)+3]
        R[(r,i)]=free
pickle.dump(R,open('free.pkl','wb')); print(len(R),np.mean([v.mean() for v in R.values()]))
