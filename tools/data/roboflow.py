"""Наборы Roboflow (выгрузка YOLOv8 или COCO, zip) → строки того же индекса. roboflow.py файл.zip имя_набора выход_папка
Сайт отдаёт zip только вошедшему в аккаунт, поэтому файл скачивает человек. Из каждой тройки «размноженных» картинок (имя до «.rf.» одно) берём одну.
Сторона (ally/enemy) — отдельный столбец side, исходный номер и имя класса сохраняются. Класс без пары в общей таблице печатаем, а не выбрасываем молча."""
import sys,os,re,io,csv,json,zipfile
from collections import Counter,defaultdict
HERE=os.path.dirname(os.path.abspath(__file__)); CL=list(csv.DictReader(open(HERE+'/classes.csv',encoding='utf8'))); BY={c['name']:c for c in CL}
ALIAS={'ewiz':'electro-wizard','e-wiz':'electro-wizard','edrag':'electro-dragon','pekka':'pekka','p-e-k-k-a':'pekka','mini-p-e-k-k-a':'mini-pekka','minipekka':'mini-pekka','log':'the-log','xbow':'x-bow','hog':'hog-rider','ice-wiz':'ice-wizard','mk':'mega-knight','wall-breakers':'wall-breaker','archers':'archer','goblins':'goblin','skeletons':'skeleton','barbarians':'barbarian','minions':'minion','bats':'bat','guards':'guard','zappies':'zappy','spear-goblins':'spear-goblin','royal-hogs':'royal-hog','royal-recruits':'royal-recruit','elite-barbarians':'elite-barbarian','elixir-pump':'elixir-collector','barb-barrel':'barbarian-barrel','phoenix':'phoenix-big','elixir-golem':'elixir-golem-big','princess-tower':'queen-tower','collector':'elixir-collector'}
def name(n):
    """имя класса источника → (имя общей таблицы или None, сторона)"""
    s=re.sub(r'[\s_]+','-',n.strip().lower()).strip('-').replace('.','-').replace('--','-').strip('-'); side=''
    m=re.match(r'(ally|own|friendly|blue|enemy|opponent|red)-(.+)',s) or None
    if m: side='own' if m[1] in('ally','own','friendly','blue') else 'enemy'; s=m[2]
    else:
        m=re.match(r'(.+)-(ally|own|friendly|blue|enemy|opponent|red)$',s)
        if m: side='own' if m[2] in('ally','own','friendly','blue') else 'enemy'; s=m[1]
    f=''; m=re.match(r'(?:evo|evolution|evolved)-(.+)|(.+)-(?:evo|evolution|evolved)$',s)
    if m: f='-evolution'; s=m[1] or m[2]
    m=re.match(r'hero-(.+)|(.+)-hero$',s)
    if m: f='-hero'; s=m[1] or m[2]
    s=ALIAS.get(s,s); s=s if s in BY else s.rstrip('s') if s.rstrip('s') in BY else s
    return (s+f if s+f in BY else s if s in BY else None),side
def read(zp):
    """выдаёт (часть, имя картинки, ширина, высота, [(номер, имя, x0, y0, x1, y1 в долях кадра)])"""
    Z=zipfile.ZipFile(zp); N=[n for n in Z.namelist() if '..' not in n.split('/')]; js=[n for n in N if n.endswith('_annotations.coco.json')]
    if js:
        for j in js:
            d=json.loads(Z.read(j)); c={x['id']:x['name'] for x in d['categories']}; A=defaultdict(list)
            for a in d['annotations']: A[a['image_id']].append(a)
            for i in d['images']: w,h=i['width'],i['height']; yield j.split('/')[-2] if '/' in j else '',i['file_name'],w,h,[(a['category_id'],c[a['category_id']],a['bbox'][0]/w,a['bbox'][1]/h,(a['bbox'][0]+a['bbox'][2])/w,(a['bbox'][1]+a['bbox'][3])/h) for a in A[i['id']]]
        return
    y=next(n for n in N if n.endswith('data.yaml')); t=Z.read(y).decode('utf8'); m=re.search(r'names:\s*\[(.*?)\]',t,re.S); names=[a or b for a,b in re.findall(r"'([^']*)'|\"([^\"]*)\"",m[1])] if m else [x.strip().strip('\'"') for x in re.findall(r'^\s*(?:-|\d+:)\s+(.+)$',t[t.index('names:'):],re.M)]
    for n in N:
        if '/labels/' not in '/'+n or not n.endswith('.txt'): continue
        L=[]
        for l in Z.read(n).decode('utf8').splitlines():
            z=l.split()
            if len(z)<5: continue
            v=list(map(float,z[1:])); c=int(float(z[0]))
            if len(v)>4: xs,ys=v[0::2],v[1::2]; b=(min(xs),min(ys),max(xs),max(ys))   # многоугольник вместо рамки
            else: b=(v[0]-v[2]/2,v[1]-v[3]/2,v[0]+v[2]/2,v[1]+v[3]/2)
            L.append((c,names[c],*b))
        yield n.split('/')[-3] if n.count('/')>=2 else '',os.path.basename(n)[:-4],0,0,L
def main(zp,src,O):
    seen=set(); miss=Counter(); rows=[]; dup=0; img=0
    for part,f,w,h,L in read(zp):
        k=re.split(r'\.rf\.',f)[0]
        if k in seen: dup+=1; continue
        seen.add(k); img+=1
        for c,n,x0,y0,x1,y1 in L:
            u,s=name(n)
            if u is None: miss[n]+=1; continue
            rows.append((src,'real',k,part,f,c,n,BY[u]['id'],u,s,round(x0,5),round(y0,5),round(x1,5),round(y1,5)))
    os.makedirs(O,exist_ok=True); w=csv.writer(open('%s/%s.csv'%(O,src),'w',newline='',encoding='utf8')); w.writerow('source kind image split_src file orig_id orig_name cls name side x0 y0 x1 y1'.split()); w.writerows(rows); print(src,'картинок',img,'размноженных копий убрано',dup,'рамок',len(rows),'без пары в таблице',dict(miss.most_common(30))); return rows,miss,dup
if __name__=='__main__': main(*sys.argv[1:4])
