import socket,struct,numpy as np,onnxruntime as ort,sys
from ev import N
o=ort.SessionOptions(); o.intra_op_num_threads=1; mk=lambda f:ort.InferenceSession(f,o,providers=['CPUExecutionProvider'])
S=[mk('units.onnx'),mk(N+'models/card_embedder.onnx'),mk(N+'models/elixir_digits.onnx'),mk(N+'models/timer_digits.onnx'),mk(N+'models/tower_hp_digits.onnx')]; SH=[(489,368),(72,56),(32,32),(40,64),(32,80)]
s=socket.socket(); s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); s.bind(('127.0.0.1',9911)); s.listen(4)
import threading
def rx(c,n):
    b=bytearray()
    while len(b)<n:
        q=c.recv(min(1<<20,n-len(b)))
        if not q: raise EOFError
        b+=q
    return bytes(b)
def cl(c):
    try:
        while 1:
            k,n=struct.unpack('>ii',rx(c,8)); h,w=SH[k]; a=np.frombuffer(rx(c,n*h*w*3),np.uint8).reshape(n,h,w,3)
            if k==0:
                r=S[0].run(['pres','tile_probs','names'],{'images':a}); d=np.concatenate([x.ravel() for x in r])
            else: d=S[k].run(None,{'images':a})[0].ravel()
            d=d.astype('>f4').tobytes(); c.sendall(struct.pack('>i',len(d)//4)+d)
    except EOFError: pass
while 1:
    c,_=s.accept(); threading.Thread(target=cl,args=(c,),daemon=True).start()
