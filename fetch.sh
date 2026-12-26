#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p runtime/plugins
tmp=$(mktemp -d runtime/download.XXXXXXXX)
trap 'rm -rf "$tmp"' EXIT

fetch() {
  name=$1 url=$2 sha=$3
  if [ -f "runtime/$name" ] && echo "$sha  runtime/$name" | shasum -a 256 -c - >/dev/null; then
    return
  fi
  curl -fsSL --retry 3 -A 'Mineions/0.1 (github.com/thadhutch/mineions)' "$url" -o "$tmp/file"
  echo "$sha  $tmp/file" | shasum -a 256 -c -
  mv "$tmp/file" "runtime/$name"
}

paper=4fe63c65668d856c61fb827bdeaaad4388b3ef42a5ee7be0b49bf7aebe0dc52d
fetch paper.jar "https://fill-data.papermc.io/v1/objects/$paper/paper-26.4.1-90.jar" "$paper"
base=https://download.geysermc.org/v2/projects
fetch plugins/Geyser-Spigot.jar "$base/geyser/versions/2.13.0/builds/1355/downloads/spigot" cec7c1b19adc60ccae09cf2c049e6062fb0f8a94e21e218da447a07a404fcb1e
fetch plugins/floodgate-spigot.jar "$base/floodgate/versions/2.2.5/builds/143/downloads/spigot" 139e2cf7fbe5cc58f2533c1fc560395cbf1b7cd304667c6b19537e1486c628f1
