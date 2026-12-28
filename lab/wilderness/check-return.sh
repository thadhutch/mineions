#!/bin/bash
# Replay Alder's blocked daytime return in an isolated copy of the seed 42 save.
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ $1 =~ ^homes-[A-Za-z0-9]{6}$ ]]
source_dir="$PWD/runtime/$1"
[[ -f "$source_dir/workshop.lab" && ! -L "$source_dir" ]]
grep -q 'Alder blocked surface at world -42 64 25' "$source_dir/logs/latest.log"
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
mkdir "$d/plugins/Mineions" "$d/src"
cp -R "$source_dir/world" "$d/"
cp bridge/*.java bridge/plugin.yml "$d/src/"
printf 'lab: true\nquiet: true\nholding: {Alder: true, Willow: true}\n' > "$d/plugins/Mineions/config.yml"
python3 lab/gather/plan.py > "$d/plugins/Mineions/plan.json"
python3 - "$d" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1])
assert (root/'workshop.lab').is_file()
p=root/'src/Mineions.java'
anchor='if (a.length==0) return false;'
source=p.read_text()
assert anchor in source
p.write_text(source.replace(anchor,anchor+'''
        if(lab && !(s instanceof Player) && a[0].equals("checkreturn")){
            var actor=bot("Alder");
            var world=actor.getWorld();
            var start=world.getBlockAt(-42,64,25);
            // Undo only the last two scaffold blocks placed after the stall.
            for(int i=0;i<2;i++)if(start.getRelative(0,i,0).getType()!=Material.COBBLESTONE)
                throw new IllegalStateException("Unexpected scaffold");
            for(int i=0;i<2;i++)start.getRelative(0,i,0).setType(Material.AIR);
            if(!Work.safe(start) || Work.openGround(start))throw new IllegalStateException("Wrong starting cell");
            actor.teleport(start.getLocation().add(.5,0,.5));
            var work=new Work(this,"Alder");
            work.blockedMining(actor);work.blockedMining(actor);
            Bukkit.getScheduler().runTaskTimer(this,task->{
                if(work.recover(actor))return;
                task.cancel();
                var at=actor.getLocation();
                boolean ok=actor.isOnGround() && at.getBlockY()>=68 && Work.openGround(at.getBlock());
                getLogger().info((ok?"PASS":"FAIL")+" return replay "+coords(at)+" "+work.status());
            },10,5);
            return true;
        }'''))
PY
docker run --rm --network none --tmpfs /tmp -v "$d:/lab:ro" -v "$d/plugins:/out" --entrypoint sh eclipse-temurin:25-jdk -ec '
mkdir /tmp/classes
javac -proc:none -cp "$(find /lab/libraries /lab/versions -name "*.jar" | paste -sd :)" -d /tmp/classes /lab/src/*.java
jar cf /out/Mineions.jar -C /tmp/classes . -C /lab/src plugin.yml'
trial(){ bash lab/homes/server.sh "${d##*/}" "$@"; }
trial start
trap 'trial stop' EXIT
trial cmd 'difficulty peaceful' 'time set day' 'fp spawn Alder minecraft:overworld -41.5 66 25.5'
sleep 2
# The fake-player plugin starts without the original player's tools.
trial cmd 'mineions stop' 'clear NPC_Alder' 'give NPC_Alder stone_pickaxe 2' \
  'give NPC_Alder stone_shovel' 'give NPC_Alder cobblestone 15' 'mineions checkreturn'
for i in {1..45}; do
  if grep -q 'return replay' "$d/logs/latest.log"; then
    grep 'return replay' "$d/logs/latest.log"; grep -q 'PASS return replay' "$d/logs/latest.log"
    exit 0
  fi
  sleep 1
done
tail -20 "$d/logs/latest.log"
exit 1
