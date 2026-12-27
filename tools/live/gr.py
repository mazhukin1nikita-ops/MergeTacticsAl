from ext import vi,rd
import numpy as np
def fields(b):
    i=0
    while i<len(b):
        st=i; k,i=rd(b,i); w=k&7
        if w==0: v,i=rd(b,i)
        elif w==2: n,i=rd(b,i); v=b[i:i+n]; i+=n
        elif w==5: v=b[i:i+4]; i+=4
        else: v=b[i:i+8]; i+=8
        yield k>>3,w,v,b[st:i]
def model(p):
    b=open(p,'rb').read(); g=[v for f,w,v,r in fields(b) if f==7][0]; rest=[(f,r) for f,w,v,r in fields(b)]; return b,g,rest
def nodes(g):
    o=[]
    for f,w,v,r in fields(g):
        if f==1:
            d={1:[],2:[],3:[],4:[],5:[]}; [d.setdefault(a,[]).append(c) for a,_,c,_ in fields(v)]; o.append(([x.decode() for x in d[1]],[x.decode() for x in d[2]],d[4][0].decode(),d[5]))
    return o
def inits(g):
    o={}
    for f,w,v,r in fields(g):
        if f==5:
            d={}; dims=[]
            for a,w2,c,_ in fields(v):
                if a==1:
                    if w2==0: dims.append(c)
                    else:
                        i=0
                        while i<len(c): z,i=rd(c,i); dims.append(z)
                else: d[a]=c
            o[d[8].decode()]=(dims,d.get(2),d.get(9))
    return o
