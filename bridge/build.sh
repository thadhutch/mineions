#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p runtime/build
docker run --rm --network none --tmpfs /tmp --user 1000:1000 -v "$PWD/data/libraries:/libmc:ro" -v "$PWD/bridge:/src:ro" -v "$PWD/runtime/build:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir -p /tmp/classes
javac -proc:none -cp "$(find /libmc -name "*.jar" | paste -sd :)" -d /tmp/classes /src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /src plugin.yml'
