import numpy as np
D=np.dtype([('id','<u4'),('off','<u4'),('t','<u2'),('n','u1'),('side','u1'),('act','u1'),('slot','u1'),('tile','<u2'),('d','u1'),('res','u1'),('q','u1'),('lg','u1'),('pw','u1'),('can','u1'),('hand','<u2',4),('cost','u1',4),('next','<u2'),('queue','<u2',3),('free','<u2'),('foe','<u2'),('cr','u1',2),('tow','u1',6),('p01','u1',8),('seen','<u2',8),('plays','u1',30),('p2','u1',4),('pad','u1',48)])
E=np.dtype([('c','<u2'),('f','u1'),('hp','u1'),('x','<u2'),('y','<u2'),('dx','u1'),('left','u1')])
V=open('/home/claude/w/relog/vocab.txt').read().split('\n')
