#!/usr/bin/env bash
# Инструменты режима 1 на 1. Запуск из корня проекта: tools/duel/run.sh КЛАСС аргументы
#   Facts                                   — знакомые ситуации: сколько урона получит башня
#   Fuzz 200                                — все карты вразнобой: нет ли застрявших и вылетевших за поле
#   Gen 6000 21 g.bin net.txt               — бои для обучения сети; затем: python3 tools/duel/train.py net.txt g.bin
#   Tune 6 800 net.txt 0                    — подбор чисел оценки
#   Vs 400 51 "h=5.5,net=net.txt" "h=4"     — кто сильнее
#   Lv 200 net.txt                          — лестница уровней сложности
#   Valid 360 12 net.txt 6 12                  — прав ли тренер: доигрываем бой после хода игрока и после хода тренера
#   Serve 8123                              — то же окно в браузере компьютера: http://127.0.0.1:8123
#   Acc 24 net.txt                          — шкала точности
set -e
M=$1; shift
kotlinc $(ls app/src/main/java/com/mergetacticsai/duel/*.kt) tools/duel/*.kt -include-runtime -d /tmp/duel.jar
java -Xmx2g -cp /tmp/duel.jar "$M" "$@"
