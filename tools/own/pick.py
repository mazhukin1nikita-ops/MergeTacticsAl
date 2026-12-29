import numpy as np
V=open('/home/claude/w/relog/vocab.txt').read().split('\n'); I={n:i for i,n in enumerate(V)}
H26=[I[x] for x in 'HogRider Musketeer IceGolemite IceSpirits Skeletons Cannon Fireball Log'.split()]
def only(h,k):
    if not k: return np.ones(len(h),bool)
    c=np.concatenate([h['hand'],h['next'][:,None],h['queue']],1)
    if k=='26': return np.isin(c,H26+[65535]).all(1)&(np.isin(c,H26).sum(1)>=5)
    if k=='hog': return (c==I['HogRider']).any(1)|only(h,'26')
