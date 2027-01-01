import io,zipfile,tempfile,json,roboflow as R
def z(files): b=io.BytesIO(); q=zipfile.ZipFile(b,'w'); [q.writestr(k,v) for k,v in files.items()]; q.close(); f=tempfile.NamedTemporaryFile(suffix='.zip',delete=False); f.write(b.getvalue()); f.close(); return f.name
Y="train: ../train/images\nnc: 5\nnames: ['Enemy Zappy', 'Ally Bomber', 'Ewiz', 'Evo Knight', 'Непонятно']\n"
r,m,d=R.main(z({'data.yaml':Y,'train/labels/a_png.rf.111.txt':'0 0.5 0.5 0.1 0.2\n2 0.2 0.2 0.1 0.1\n','train/labels/a_png.rf.222.txt':'0 0.5 0.5 0.1 0.2\n','valid/labels/b_png.rf.333.txt':'1 0.5 0.5 0.1 0.1\n3 0.1 0.1 0.1 0.1 0.3 0.1 0.3 0.4\n4 0.5 0.5 0.1 0.1\n'}),'проба',tempfile.mkdtemp())
assert [x[8] for x in r]==['zappy','electro-wizard','bomber','knight-evolution'] and [x[9] for x in r]==['enemy','','own',''] and d==1 and m=={'Непонятно':1}; assert r[3][10:]==(.1,.1,.3,.4),r[3]
c={'categories':[{'id':1,'name':'mini_pekka'}],'images':[{'id':7,'file_name':'q.jpg','width':200,'height':100}],'annotations':[{'image_id':7,'category_id':1,'bbox':[20,10,40,30]}]}
r,m,d=R.main(z({'train/_annotations.coco.json':json.dumps(c)}),'проба2',tempfile.mkdtemp()); assert r[0][8]=='mini-pekka' and r[0][10:]==(.1,.1,.3,.4),r; print('загрузчик Roboflow: проверки прошли')
