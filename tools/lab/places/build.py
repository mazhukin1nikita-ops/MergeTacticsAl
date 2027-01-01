from mk import *
RU=dict(royal_giant='Королевский гигант',mega_knight='Мегарыцарь',royal_hogs='Королевские кабаны',giant_skeleton='Гигантский скелет',valkyrie='Валькирия',mini_pekka='Мини П.Е.К.К.А.',barbarian_king='Король варваров',firecracker='Огненная лучница',wizard='Колдун',witch='Ведьма',knight='Рыцарь',princess='Принцесса',xbow='Арбалет',goblin_gang='Банда гоблинов',skeleton_army='Армия скелетов',archers='Лучницы',bats='Летучие мыши',goblin_giant='Гоблин-гигант',sparky='Спарки',dark_prince='Тёмный принц',elite_barbarians='Элитные варвары',electro_wizard='Электромаг',hog='Всадник на кабане',balloon='Воздушный шар',pekka='П.Е.К.К.А.',goblin_barrel='Бочка с гоблинами')
SC=[5,1,1,2,20,20]   # шаг: капли·5, %·1, %·1, %·2, капли·20
rows=[]
for nm,c,M in out:
    M=M.copy(); M[4]=M[4]+COST[c]   # сколько капель карта вернула: убила и сохранила
    b=bytearray()
    for m in range(6):
        for v in M[m].ravel(): b.append(128 if v!=v else int(np.clip(round(v*SC[m]),-127,127))&255)
    rows.append(json.dumps(dict(a=nm,c=c,m=base64.b64encode(bytes(b)).decode())))
open('data.json','w').write('[\n'+',\n'.join(rows)+'\n]'); import os
print(len(rows),os.path.getsize('data.json')); json.dump([[t,RU[t]] for t in sorted(T,key=lambda t:RU[t])],open('names.json','w'),ensure_ascii=False)
