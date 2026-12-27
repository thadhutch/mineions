#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
sandbox=$(mktemp -d "$PWD/runtime/check-mission-XXXXXX")
trap 'rm -rf "$sandbox"' EXIT
mkdir "$sandbox/src"
touch "$sandbox/workshop.lab"
cp bridge/*.java lab/wilderness/{Expedition,MissionRun,Project,Scout}.java "$sandbox/src/"
python3 lab/wilderness/instrument.py "$sandbox/src/Mineions.java"
docker run --rm --network none --tmpfs /tmp -v "$PWD/data/libraries:/libmc:ro" -v "$sandbox/src:/src:ro" -v "$PWD/lab:/lab:ro" --entrypoint sh eclipse-temurin:25-jdk -ec '
cp=$(find /libmc -name "*.jar" | paste -sd :)
mkdir /tmp/classes
javac -proc:none -cp "$cp" -d /tmp/classes /src/*.java /lab/SettlementCheck.java /lab/FarmGrowthCheck.java /lab/ChatPolicyCheck.java /lab/NavigationGraphCheck.java /lab/OreProgressCheck.java /lab/SpatialMemoryCheck.java /lab/NightShiftCheck.java /lab/IronSurveyCheck.java
for check in SettlementCheck FarmGrowthCheck ChatPolicyCheck NavigationGraphCheck OreProgressCheck SpatialMemoryCheck NightShiftCheck IronSurveyCheck; do
  java -ea -cp "/tmp/classes:$cp" "world.mineions.$check"
done'
