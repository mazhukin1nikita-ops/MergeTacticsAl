"""Три набора Roboflow → таблица рядом с общим индексом. Первые 14 столбцов те же, дальше — исходные номер и имя класса, сторона, часть (учёба/проверка/тест) и размер картинки.
Рамки — в точках исходной картинки: раскладка экрана у авторов разная, точного перевода в поле нет. rf_index.py выход набор=разметка.csv:ширина:высота[:деление.json] …"""
import sys,csv,json,pyarrow as pa,pyarrow.parquet as pq
def main(O,*A):
    K='source kind video match frame t track cls how best x0 y0 x1 y1 orig_id orig_name side split w h'.split(); C={k:[] for k in K}
    for a in A:
        src,z=a.split('=',1); z=z.split(':'); w,h=int(z[1]),int(z[2]); S=json.load(open(z[3])).get(src,{}) if len(z)>3 else {}
        for r in csv.DictReader(open(z[0],encoding='utf8')):
            m,p=S.get(r['image'],(-1,'')); v=(src,r['kind'],src,'%s_m%02d'%(src,m) if m>=0 else '',r['image'],-1.,-1,int(r['cls']),'user' if r['kind']=='real' else 'synthetic',True,float(r['x0'])*w,float(r['y0'])*h,float(r['x1'])*w,float(r['y1'])*h,int(r['orig_id']),r['orig_name'],r['side'],p,w,h)
            for k,q in zip(K,v): C[k].append(q)
    t=pa.table(C); pq.write_table(t,O); print(O,t.num_rows)
if __name__=='__main__': main(*sys.argv[1:])
