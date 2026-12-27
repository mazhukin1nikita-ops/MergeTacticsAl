import socket,struct,numpy as np,onnxruntime as ort,sys,threading
o=ort.SessionOptions(); o.intra_op_num_threads=1; F=sys.argv[1]; P=int(sys.argv[2])
s=socket.socket(); s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); s.bind(('127.0.0.1',P)); s.listen(8); S=ort.InferenceSession(F,o,providers=['CPUExecutionProvider'])
def rx(c,n):
    b=bytearray()
    while len(b)<n:
        q=c.recv(n-len(b))
        if not q: raise EOFError
        b+=q
    return bytes(b)
def cl(c):
    c.setsockopt(socket.IPPROTO_TCP,socket.TCP_NODELAY,1)
    try:
        while 1:
            d=rx(c,7024*4+2307); a=np.frombuffer(d,'>i4',7024).astype(np.int32)[None]; m=np.frombuffer(d,np.uint8,2307,7024*4)[None]!=0
            r=S.run(['first_logp','tile_logp'],{'observations':a,'masks':m}); c.sendall(np.concatenate([x.ravel() for x in r]).astype('>f4').tobytes())
    except EOFError: pass
while 1: threading.Thread(target=cl,args=(s.accept()[0],),daemon=True).start()
