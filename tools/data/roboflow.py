"""Наборы Roboflow (выгрузка YOLOv8 или COCO, zip) → строки того же индекса. roboflow.py файл.zip имя_набора выход_папка [real|synthetic]
Сайт отдаёт zip только вошедшему в аккаунт, поэтому файл скачивает человек. Из каждой тройки «размноженных» картинок (имя до «.rf.» одно) берём одну.
Сторона (ally/enemy) — отдельный столбец side, исходный номер и имя класса сохраняются. Класс без пары в общей таблице печатаем, а не выбрасываем молча."""
import sys,os,re,io,csv,json,zipfile
from collections import Counter,defaultdict
HERE=os.path.dirname(os.path.abspath(__file__)); CL=list(csv.DictReader(open(HERE+'/classes.csv',encoding='utf8'))); BY={c['name']:c for c in CL}
# Имена в наборах пишут слитно, сокращённо и с опечатками: сравниваем без дефисов и пробелов
FLAT={n.replace('-',''):n for n in BY}
ALIAS=dict(l.split() for l in """ewiz electro-wizard|edragon electro-dragon|edrag electro-dragon|egiant electro-giant|ebarbs elite-barbarian|egolem elixir-golem-big|elixirgolem elixir-golem-big|elixirgolemminiman elixir-golem-mid|elixirblob elixir-golem-small|espirit electro-spirit|ispirit ice-spirit|minipekka mini-pekka
log the-log|xbow x-bow|hog hog-rider|icewiz ice-wizard|mk mega-knight|archerer archer|archererqueeninvis archer-queen|archererqueenvisible archer-queen|queen archer-queen|marcher magic-archer|magicarcherer magic-archer|closedtesla tesla|opentesla tesla|teslahidden tesla|royalpigs royal-hog|motherwitchpiggies hog|pig hog
elixerpump elixir-collector|elixirpump elixir-collector|collector elixir-collector|pump elixir-collector|goldennight golden-knight|valkeyrie valkyrie|valkeryie valkyrie|valk valkyrie|cannoncarts2 cannon-cart|snowball giant-snowball|arrow arrows|rascalslinger rascal-girl|littleprinceguardian royal-guardian|guardian royal-guardian|deathbomb bomb|golemet golemite
royaleghost royal-ghost|royaleghostvisible royal-ghost|recruit royal-recruit|wallbraker wall-breaker|barbbarrel barbarian-barrel|pheonix phoenix-big|phoenix phoenix-big|pheonixegg phoenix-egg|skellyking skeleton-king|skellykingability skeleton-king-skill|lavahound lava-hound|princesstower queen-tower|elixericon0 elixir|elixericon05 elixir|elixericon1 elixir""".replace('\n','|').split('|'))
def name(n):
    """имя класса источника → (имя общей таблицы или None, сторона)"""
    s=re.sub(r'[^a-z0-9]+',' ',n.lower()).strip(); side=''; f=''
    m=re.match(r'(ally|own|friendly|blue|enemy|opponent|red) (.+)',s) or re.match(r'(.+) (ally|own|friendly|blue|enemy|opponent|red)$',s)
    if m:
        a,b=m.groups(); w,s=(a,b) if a in('ally','own','friendly','blue','enemy','opponent','red') else (b,a); side='own' if w in('ally','own','friendly','blue') else 'enemy'
    s=re.sub(r'^c ','',s)   # «-C-» у одного автора — копия от карты «Клон»
    for k,v in (('evolution','-evolution'),('evolved','-evolution'),('evo','-evolution'),('hero','-hero')):
        m=re.match(k+r' ?(.+)|(.+) '+k+'$',s)
        if m: f=v; s=m[1] or m[2]; break
    s=s.replace(' ',''); s=next((x for x in (ALIAS.get(s),FLAT.get(s),ALIAS.get(s.rstrip('s')),FLAT.get(s.rstrip('s')),FLAT.get(s[:-3]+'y' if s.endswith('ies') else '')) if x),s)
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
def main(zp,src,O,kind='real'):
    seen=set(); miss=Counter(); rows=[]; dup=0; img=0
    for part,f,w,h,L in read(zp):
        k=re.split(r'\.rf\.',f)[0]
        if k in seen: dup+=1; continue
        seen.add(k); img+=1
        for c,n,x0,y0,x1,y1 in L:
            u,s=name(n)
            if u is None: miss[n]+=1; continue
            rows.append((src,kind,k,part,f,c,n,BY[u]['id'],u,s,round(x0,5),round(y0,5),round(x1,5),round(y1,5)))
    os.makedirs(O,exist_ok=True); w=csv.writer(open('%s/%s.csv'%(O,src),'w',newline='',encoding='utf8')); w.writerow('source kind image split_src file orig_id orig_name cls name side x0 y0 x1 y1'.split()); w.writerows(rows); print(src,'картинок',img,'размноженных копий убрано',dup,'рамок',len(rows),'без пары в таблице',dict(miss.most_common(30))); return rows,miss,dup
if __name__=='__main__': main(*sys.argv[1:5])
