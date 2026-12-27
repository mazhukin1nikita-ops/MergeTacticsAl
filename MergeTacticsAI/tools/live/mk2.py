from mk import *
os.makedirs('seq',exist_ok=True); ep=sys.argv[1]; F=sorted(glob.glob(D+ep+'/*.jpg')); a,b=int(sys.argv[2]),int(sys.argv[3]); out=[]
for i,f in enumerate(F[a:b]):
    save(phone(load(f[:-3]+'json'),['cannon','knight','musketeer','archers','minipekka'],7 if i%6<5 else 3,'timer_2_29'),'seq/%03d'%i); out.append(' '.join('%s:%d:%.1f:%.1f'%(l[0],l[1],tile(l)[0],tile(l)[1]-.65) for l in labels(f[:-3]+'json')) or '-')
open('seq/info.txt','w').write('\n'.join(out)); print(len(out),F[a],F[a+1])
