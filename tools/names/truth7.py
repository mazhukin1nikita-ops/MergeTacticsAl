# Правда о бое 28.12 22:53: какой след кем был на самом деле (по кадрам, глазами)
import json
A={1:[(7,8,'hog_rider')],2:[(7,8,'minipekka')],3:[(7,24,'none')],4:[(9,18,'bowler')],5:[(9,10,'minipekka'),(12,14,'none')],6:[(10,11,'none')],9:[(15,17,'none')],11:[(16,18,'none')],12:[(17,17,'none')],13:[(21,25,'ice_golem')],14:[(20,23,'cannon'),(27,36,'musketeer')],15:[(21,22,'bowler')],17:[(24,27,'bowler')],18:[(26,32,'minion')],21:[(32,38,'minion')],22:[(33,34,'bowler')],23:[(33,33,'minion'),(35,38,'minion')],24:[(37,38,'skeleton')],25:[(40,43,'skeleton')],26:[(43,43,'hog_rider')],28:[(43,44,'none')],29:[(44,45,'hog_rider')],30:[(46,49,'ice_spirit')],31:[(46,49,'hog_rider')],32:[(47,49,'witch')],34:[(49,51,'none')],35:[(51,53,'witch')],36:[(51,52,'none')],38:[(53,55,'giant')],39:[(54,54,'none'),(57,67,'giant')],41:[(56,64,'cannon')],42:[(58,63,'witch')],43:[(59,62,'none')],45:[(60,63,'ice_golem')],48:[(64,71,'witch')],49:[(64,71,'skeleton')],51:[(65,68,'skeleton')],52:[(65,70,'skeleton')],54:[(67,68,'none')],56:[(71,72,'ice_spirit')],57:[(69,71,'none')],58:[(69,72,'none')],59:[(69,75,'skeleton')],62:[(72,79,'witch')],64:[(73,76,'skeleton')],67:[(79,86,'minipekka')],68:[(80,102,'cannon')],72:[(102,108,'ice_golem')],76:[(104,106,'none')],77:[(105,107,'night_witch')],78:[(108,110,'musketeer')],79:[(106,108,'bowler')],80:[(107,108,'bat')],81:[(107,112,'bat')],82:[(107,109,'bat')],84:[(108,124,'night_witch'),(131,137,'bowler')],85:[(110,112,'bowler')],87:[(108,111,'hog_rider')],88:[(110,110,'ice_spirit'),(111,112,'none')],92:[(111,113,'minion')],94:[(113,113,'musketeer'),(116,118,'musketeer')],96:[(113,115,'bat')],98:[(114,121,'none')],99:[(114,117,'bowler'),(122,123,'bowler')],100:[(116,117,'none')],101:[(119,132,'giant')],102:[(122,124,'minipekka')],103:[(121,125,'cannon')],104:[(122,123,'giant')],105:[(125,131,'musketeer')],108:[(125,126,'none')],115:[(132,137,'night_witch')],117:[(135,137,'minion')]}
def truth(f='/home/claude/w/net/r7_base.jsonl'):
    o=[]
    for l in open(f):
        d=json.loads(l)
        for q in d['tracks']:
            if q[7]>=.05: continue
            for a,b,n in A.get(q[0],[]):
                if a<=d['f']<=b: o.append((d['f'],q[1],q[2],q[3],n,q[5]))
    return o
if __name__=='__main__':
    t=truth(); print(len(t),sum(x[4]!='none' for x in t)); ok=[x[4]==x[5] or {x[4],x[5]}=={'minion'} for x in t if x[4]!='none']; print('имя следа верно сейчас: %.3f'%(sum(ok)/len(ok))); print('не войска, но отмечены:',sum(x[4]=='none' for x in t))
