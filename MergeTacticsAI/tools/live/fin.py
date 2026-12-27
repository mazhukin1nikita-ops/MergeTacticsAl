from t3 import *
from ext import vi,rd
import struct
lam=.3
n,mu,sd=fit(idx,(192,),8,1,drop=.2); W,bi,mu2,sd2,a=fitname(idx,1.,E=8)
pickle.dump((n.W,n.B,mu,sd,W,bi,mu2,sd2),open('head.pkl','wb'))
