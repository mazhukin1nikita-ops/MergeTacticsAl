#!/bin/sh
# Обновить составы: запускать из папки MergeTacticsAI, нужен kotlinc. Первый аргумент — миллионы боёв на прогон.
set -e
M=app/src/main/java/com/mergetacticsai/map
kotlinc $M/HexMap.kt $M/Simulator.kt tools/sim/Trainer.kt tools/sim/Final.kt -include-runtime -d /tmp/sim.jar
java -cp /tmp/sim.jar TrainerKt "${1:-5}" 0 /tmp/m1.json
java -cp /tmp/sim.jar TrainerKt "${1:-5}" 500000 /tmp/m2.json
java -cp /tmp/sim.jar Final app/src/main/assets/meta_s12.json /tmp/m1.json /tmp/m2.json
