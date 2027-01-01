# вырезки с настоящим фоном: обучение/проверка/тест по роликам; класс нашей сети имён. Новые: 104 ronin, 105 minion_giant, 106 goblinstein
import json,csv,numpy as np,pyarrow.parquet as pq,sys
from gen import IX,NONE
IX=dict(IX,berserker=100,barbarian_king=101,goblin_demolisher=102,suspicious_bush=103,ronin=104,minion_giant=105,goblinstein=106); R='/home/claude/w/cr/out/'; D='/home/claude/w/MergeTacticsAI/tools/data/'
CL=list(csv.DictReader(open(D+'classes.csv'))); SP=json.load(open(D+'split.json'))
def cls(c):
    if c['kind'] in('none','tower') or c['kind']=='spell' and c['base'] not in('barbarian-barrel','giant-snowball','goblin-barrel','axe','royal-delivery'): return NONE
    if c['base'] in('ronin','minion-giant'): return IX[c['base'].replace('-','_')]
    return IX.get(c['unit'],-1) if c['unit'] else -1
MAP=np.array([cls(c) for c in CL])
def load(good=('user','auto','trusted')):
    T=pq.read_table(R+'index.parquet',columns=['source','video','track','cls','how','best','x0','y0','x1','y1'],filters=[('source','=','hf_tracks'),('best','=',True)]).to_pylist(); L={(r['video'],r['track']):r for r in T}; A=[];Y=[];S=[];O=[];H=[]
    for k in(0,1):
        I=json.load(open(R+'fr/idx_%d.json'%k))['patch']; A.append(np.memmap(R+'fr/patch_%d.bin'%k,np.uint8,'r').reshape(-1,98,98,3))
        for i,x in enumerate(I):
            r=L.get((x[0],x[1])); y=MAP[r['cls']] if r and r['how'] in good else -1
            if y<0: continue
            O.append((k,i)); Y.append(y); S.append(SP[x[0]]); H.append(r['cls'])
    return A,np.array(O),np.array(Y),np.array(S),np.array(H)
def mid(A,O,idx,jit=None):
    o=np.empty((len(idx),72,72,3),np.uint8)
    for q,i in enumerate(idx):
        k,j=O[i]; dx,dy=(13,13) if jit is None else (int(np.clip(13+jit.normal(0,4.2),0,26)),int(np.clip(13+jit.normal(0,4.2),0,26))); o[q]=A[k][j,dy:dy+72,dx:dx+72]
    return o
