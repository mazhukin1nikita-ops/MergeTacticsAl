#!/bin/sh
# Самоигра и экзамены. Запускать из папки MergeTacticsAI, нужны kotlinc и org.json (json.jar). Примеры:
#   tools/arena/run.sh Evolve 34 500 1 out.txt      — 34 поколения стратегий, 500 каток на каждую
#   tools/arena/run.sh Exam 2500 8000009            — версии 0.12.0 и новая на катках, которых не было в обучении
#   tools/arena/run.sh Exploit 14 500               — поиск контр-стратегии против чемпиона
#   tools/arena/run.sh PowerFit 1000000 0 out.txt   — веса силы войск и свойств
#   tools/arena/run.sh Peek 7000 7700001 0 1:.25:.2 — чего стоит просмотр соперника (секунды:неточность:запас)
#   tools/arena/run.sh Real 3000 9960001 5 tools/arena/brain_c.txt — 0.15.0 против 0.16.0 с настоящей ценой ходов и лишним эликсиром (5 за раунд)
#   tools/arena/run.sh Fit 10 1 cv                  — подгонка правил боя по 76 настоящим боям с перекрёстной проверкой (Fit 0 — только сверка)
#   tools/arena/run.sh Whole 3000 9900017 1,4 tools/arena/brain_c.txt mods — 0.16.0 целиком против 0.17.0 (в один поток)
#   tools/arena/run.sh RealFights                   — сверка симулятора с 31 боем с записей
#   tools/arena/run.sh Whole22 4000 31 2 all        — 0.21.0 против 0.22.0 в каждом режиме
#   tools/arena/run.sh Rew 6000 11 2                — чего стоит каждая награда за слияния
#   tools/arena/run.sh Wear 4000                    — кому вешать метку
#   tools/arena/run.sh Tiles 2500 0.33              — кого ставить на особую клетку (0.33 — соперник поменял треть войск)
#   tools/arena/run.sh Train 24000 801 TRADE_TRAINING 0:0 1:0 — тренировочные режимы
#   tools/arena/run.sh Final25 2500 9501 0,2          — 0.24.0 против 0.25.0 в каждом режиме, запас 8/6/4
#   tools/arena/run.sh Gob 20000 12001 0,2 all 2:2:0:0 2:2:3:1 — гоблины и обмен без продажи: 0.25.0 против 0.26.0
#   tools/arena/run.sh Cal7                         — сверка симулятора с 60 боями с записей (truth.txt), подбор без проверочной катки
#   tools/arena/run.sh Final27 2500 27001 -9,1 poor rich all hold=1,edge=3,last=0.05,hole=1 — 0.26.0 против 0.27.0 в каждом режиме, у соперников разные правители
#   tools/arena/run.sh Human 6000 27101 hold=1,edge=3,last=0.05,hole=1 — поля бота против настоящих полей соперников с записей
#   tools/arena/run.sh Idea 5000 731 poor rich NONE "deny=0.2;aim=0.4@6;know=1;look=1" — проверка идей по одной
#   tools/arena/run.sh Cal8                         — прогноз на 10 каток с телефона, которые в настройке не участвовали
#   tools/arena/run.sh Pos 60 "e,m,f,mf,fn,c,s"      — где стоять стрелкам: настоящие поля против настоящих
#   tools/arena/run.sh Final28 2500 28001 -9 poor rich all hold=1,edge=3,last=0.05,hole=1 — 0.27.0 против 0.28.0
#   tools/arena/run.sh IdeaS 10000 29801 poor rich ECHO_BENCH "hold=1,last=0.05,hole=1,edge=6,eg=20,eh=0.5,eb=0.2" "hold=1,last=0.05,hole=1,edge=3" — идеи против таких же ботов, последний аргумент — прежняя версия и соперники
#   tools/arena/run.sh PosM 200 "e,f,mf,fn,mfn"     — прикрытие Хлопушки от мушкетёра
#   tools/arena/run.sh Final29 2500 29701 -9 poor rich all "hold=1,edge=6,eg=20,eh=0.5,eb=0.2,last=0.05,hole=1,axe=2@1@1" "hold=1,edge=3,last=0.05,hole=1" — 0.28.0 против 0.29.0
#   tools/arena/run.sh Cal11                        — какому войску не хватает силы: прогноз против исхода боёв с телефона, по одному войску
#   python3 tools/arena/fights.py                   — то же по таблице tools/arena/fights.csv (212 боёв): недооценены ли танки
#   tools/arena/run.sh Mini 60                      — Mini P.E.K.K.A и клетка невидимости
#   SELF=1 tools/arena/run.sh Final30 1500 30501 -9 poor rich all "hold=1,edge=6,eg=20,eh=0.5,eb=0.2,last=0.05,hole=1,axe=2@1@1,hv=20,hf=3,tk=1.25" — 0.29.0 против 0.30.0, соперники — боты 0.29.0; без SELF — обычные
#   tools/arena/run.sh Duch 3000 -501 "du=1;du=3;du=3,mask=p,vk=1@3;du=3,mask=v" — Герцогиня кинжалов: кому кинжал и какая сборка
#   tools/arena/run.sh DagF                         — один состав, кинжал у разных войск
set -e
S=app/src/main/java/com/mergetacticsai; M=$1; shift
kotlinc $S/map/HexMap.kt $S/map/Simulator.kt $S/map/MapModel.kt $S/strategy/Power.kt $S/strategy/Mod.kt $S/strategy/Rewards.kt $S/strategy/Hand.kt $S/strategy/Brain.kt $S/strategy/FoeBook.kt $S/strategy/Lookahead.kt \
  $S/strategy/SpinPlanner.kt $S/strategy/LineUp.kt $S/strategy/MetaAdvisor.kt tools/arena/*.kt -cp "${JSON:-json.jar}" -include-runtime -d /tmp/arena.jar
java -Xmx2g -cp "/tmp/arena.jar:${JSON:-json.jar}" "$M" "$@"
