"""Набор Roboflow → маленький zip: одна картинка из каждой «размноженной» тройки, ширина до 400, высота до 880, WebP. Рамки не меняются: они в долях кадра.
Запуск в Codespaces: shrink.py — спросит ссылки и откроет страницу с готовыми файлами. Ссылка с ключом никуда не пишется. shrink.py файл.zip … — ужать готовые файлы."""
import sys,os,re,io,json,zipfile,subprocess as P,functools,http.server as H
from multiprocessing import Pool
from PIL import Image
W=os.environ.get('RF','/tmp/rf'); OUT=W+'/out'; PART=200<<20
def one(a):
    z,n=a; b=io.BytesIO(); i=Image.open(io.BytesIO(zipfile.ZipFile(z).read(n))).convert('RGB'); s=i.size; i.resize((min(s[0],400),min(s[1],880)),Image.LANCZOS).save(b,'WEBP',quality=82); return n,s,b.getvalue()
def shrink(z,k):
    Z=zipfile.ZipFile(z); N=Z.namelist(); S=set(N); T=Z.read(next(n for n in N if n.endswith('data.yaml'))).decode(); m=re.search(r'project:\s*([\w-]+)',T); name='%d-%s'%(k,m[1] if m else 'nabor'); G={}; cp={}
    for n in N:
        if re.search(r'/images/[^/]+\.(jpe?g|png|webp)$','/'+n,re.I): g=os.path.basename(n).split('.rf.')[0]; G.setdefault(g,n); cp[g]=cp.get(g,0)+1
    info={'images':len(G),'files':sum(cp.values()),'size':{},'copies':{}}; p=0; w=None; R=[]
    def new():
        nonlocal p,w
        if w: w.close()
        p+=1; f='%s/%s-%d.zip'%(OUT,name,p); R.append(f); w=zipfile.ZipFile(f,'w',zipfile.ZIP_DEFLATED); [w.writestr(os.path.basename(n),Z.read(n)) for n in N if n.endswith(('data.yaml','.txt')) and '/labels/' not in '/'+n]
    new(); bad=0
    with Pool() as q:
        for j,(n,s,b) in enumerate(q.imap(one,[(z,n) for n in G.values()],8),1):
            l=re.sub(r'(^|/)images/',r'\1labels/',n); l=os.path.splitext(l)[0]+'.txt'
            if l not in S: bad+=1
            if w.fp.tell()>PART: new()
            w.writestr(os.path.splitext(n)[0]+'.webp',b,zipfile.ZIP_STORED); w.writestr(l,Z.read(l) if l in S else b''); g=os.path.basename(n).split('.rf.')[0]; info['size'][g]=s; info['copies'][g]=cp[g]
            if j%200==0 or j==len(G): print('\r  ужато %d из %d'%(j,len(G)),end='',flush=True)
    w.writestr('info.json',json.dumps(info)); w.close(); print('\n  готово:',', '.join('%s (%.0f МБ)'%(os.path.basename(f),os.path.getsize(f)/2**20) for f in R),'| копий убрано',info['files']-len(G),'| без разметки',bad)
def ask():
    k=1
    while k<=3:
        t=input('\nНабор %d из 3. Вставь ссылку из Roboflow и нажми Enter (пусто — закончить): '%k).strip()
        if not t: break
        m=re.search(r'https://(?:universe|app)\.roboflow\.com/ds/[^\s"\'<>;]+',t)
        if not m: print('  Тут нет ссылки вида universe.roboflow.com/ds/… Открой вкладку Raw URL и скопируй оттуда.'); continue
        f=W+'/in.zip'; r=P.run(['curl','-fL','-#','-o',f,m[0]]).returncode
        if r or not zipfile.is_zipfile(f): print('  Не скачалось (код %d). Возьми на сайте новую ссылку и вставь ещё раз.'%r); continue
        try: shrink(f,k); k+=1
        except Exception as e: print('\n  Ошибка:',type(e).__name__,e)
        os.remove(f)
if __name__=='__main__':
    os.makedirs(OUT,exist_ok=True)
    if sys.argv[1:]: [shrink(f,i) for i,f in enumerate(sys.argv[1:],1)]; sys.exit()
    ask(); F=sorted(os.listdir(OUT))
    if F:
        c=os.environ.get('CODESPACE_NAME'); print('\nОткрой страницу и скачай файлы (%d шт.):\n\n  %s\n\n(порт: http://localhost:8000 · не закрывай терминал, пока качаешь; остановить — Ctrl+C)'%(len(F),'https://%s-8000.%s/'%(c,os.environ.get('GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN','app.github.dev')) if c else 'http://localhost:8000/'),flush=True)
        class Q(H.SimpleHTTPRequestHandler):
            def log_message(s,*a): pass
        H.ThreadingHTTPServer(('127.0.0.1',8000),functools.partial(Q,directory=OUT)).serve_forever()
