#!/bin/sh
# Нужен kotlinc. Запускать из папки MergeTacticsAI.
M=app/src/main/java/com/mergetacticsai/map
kotlinc $M/HexMap.kt $M/MapModel.kt $M/Pathing.kt $M/Combat.kt $M/Simulator.kt tools/sim/Trainer.kt -include-runtime -d /tmp/trainer.jar && java -jar /tmp/trainer.jar
