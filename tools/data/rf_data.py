import numpy as np,json; from pdata import MAP,NONE
SPL=json.load(open('/home/claude/w/cr/out/rf_split.json'))
def rf(src):
    d={'rf_char':'rf1','rf_enemy':'rf2','rf_crai':'rf3'}[src]; X=np.load('/home/claude/w/%s/o/%s_X.npy'%(d,src),mmap_mode='r'); I=json.load(open('/home/claude/w/%s/o/%s_I.json'%(d,src))); y=MAP[np.array([i[2] for i in I])]; s=np.array([SPL[src][i[0]][1] if src in SPL else '-' for i in I]); k=(y>=0)&(y!=NONE); return X,y,s,k,I
