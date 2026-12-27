#!/bin/bash
set -eu
cd "$(dirname "$0")/../.."
[[ "$1" =~ ^homes-[A-Za-z0-9]{6}$ ]]
d="$PWD/runtime/$1"
[[ -f "$d/workshop.lab" && ! -L "$d" ]]
n="mineions-$1"
case "$2" in
build)
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$PWD/lab/homes:/src:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /src/Workshop.java /src/RoofTrial.java
jar cf /out/Workshop.jar -C /tmp/classes . -C /src plugin.yml'
;;
start)
# Avoid exhausting Docker memory while another isolated housing trial runs.
running=$(docker ps --format '{{.Names}}')
if grep -Eq '^mineions-homes-[A-Za-z0-9]{6}$' <<< "$running"; then
 echo "A housing trial is already running. Finish it before starting another." >&2
 exit 1
fi
jvm=(-Xmx1050M)
if [[ -s "$d/plugins/Workshop/biome.txt" ]] || [[ -s "$d/plugins/Workshop/excavate.json" && $(wc -c < "$d/plugins/Workshop/excavate.json") -gt 2 ]]; then
  jvm=(-Xmx720M -XX:+UseSerialGC -XX:ReservedCodeCacheSize=96m)
fi
docker run -di --name "$n" --network none --tmpfs /tmp:exec --memory 1700m --cpus 2 --user 1000:1000 --cap-drop ALL --security-opt no-new-privileges -v "$d:/data" -w /data --entrypoint java itzg/minecraft-server:java25 "${jvm[@]}" -XX:ActiveProcessorCount=2 -jar paper.jar --nogui
docker exec "$n" mc-monitor status -retry-limit 45 -retry-interval 1s
;;
cmd|stop)
[[ $(docker inspect -f '{{.HostConfig.NetworkMode}}' "$n") == none ]]
[[ $(docker inspect -f '{{range .Mounts}}{{if eq .Destination "/data"}}{{.Source}}{{end}}{{end}}' "$n") == "$d" ]]
if [[ "$2" == stop ]]; then
 docker exec "$n" rcon-cli --password lab-only stop
 docker wait "$n"; docker rm "$n"
else
 shift 2
 for command in "$@"; do docker exec "$n" rcon-cli --password lab-only "$command"; done
fi
;;
esac
