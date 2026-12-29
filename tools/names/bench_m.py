import torch,torch.nn as nn,time,os
from model import *
class RB(nn.Module):
    def __init__(s,i,o,st=1,g=1): super().__init__(); s.a=cb(i,o,3,st); s.b=nn.Sequential(nn.Conv2d(o,o,3,1,1,bias=False),nn.BatchNorm2d(o)); s.s=None if st==1 and i==o else nn.Sequential(nn.Conv2d(i,o,1,st,bias=False),nn.BatchNorm2d(o))
    def forward(s,x): return F.relu(s.b(s.a(x))+(x if s.s is None else s.s(x)))
class Plain(nn.Module):
    def __init__(s,n=100,c=(24,48,96,160)): super().__init__(); s.f=nn.Sequential(cb(3,c[0],5,2),RB(c[0],c[1],2),RB(c[1],c[2],2),RB(c[2],c[2]),RB(c[2],c[3],2)); s.o=nn.Linear(c[3]*2,n)
    def forward(s,x): h=s.f(x); return s.o(torch.cat([h.mean((2,3)),h.amax((2,3))],1))
