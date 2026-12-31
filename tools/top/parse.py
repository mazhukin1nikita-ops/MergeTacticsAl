import csv,glob,re,sys,collections as C
U='/mnt/user-data/uploads/'
def rd(n):
    p=glob.glob(U+'*'+n)[0]
    return list(csv.DictReader(open(p,encoding='utf-8-sig'),delimiter=';'))
B={'1':rd('boj1_SoTired_vs_Sultan_Majed.csv'),'2':rd('boj2_YersonCz_vs_Digio.csv'),'3':rd('boj3_YersonCz_vs_Ardentoas19.csv')}
H=rd('ataki_vsadnikom.csv')
def clock(s):
    m=re.search(r'(\d+):(\d+)',s)
    if not m: return None
    v=int(m[1])*60+int(m[2])
    return ('ot',120-v+180) if 'доп' in s else ('m',180-v)
if __name__=='__main__':
    for k,b in B.items():
        print('бой',k,'строк',len(b))
        prev=None;bad=0;dmg=0;off=[]
        for r in b:
            m=re.match(r'(\d+):(\d+)',r['время_видео']);v=int(m[1])*60+int(m[2])
            u=int(re.search(r't=(\d+)s',r['ссылка'])[1])
            if u!=v: bad+=1
            c=clock(r['время_на_часах_боя'])
            if c: off.append(v-c[1])
            d=r['сколько_здоровья_потеряла_башня']; dmg+=int(d) if d.isdigit() else 0
        print(' ссылка!=время',bad,' сдвиг видео-часы',sorted(C.Counter(off).items()),' урон башне',dmg)
        print(' карты',C.Counter(r['карта_соперника'] for r in b).most_common())
        print(' эликсир',C.Counter(r['эликсир_игрока'] for r in b))
