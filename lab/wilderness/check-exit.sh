#!/bin/bash
# Reconstruct the two-way seal from the seed 42 trial in a disposable Paper copy.
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ $1 =~ ^homes-[A-Za-z0-9]{6}$ ]]
source_dir="$PWD/runtime/$1"
[[ -f "$source_dir/workshop.lab" && ! -L "$source_dir" ]]
python3 - "$source_dir" <<'PY'
import json, sys
from pathlib import Path
result=json.loads((Path(sys.argv[1])/'plugins/Mineions/result.json').read_text())
assert str(result['seed'])=='42' and result['site']=='world -32 71 0'
PY
d=$(bash lab/homes/setup.sh | sed -n '1p')
echo "$d"
mkdir -p "$d/src" "$d/plugins/Mineions"
cp -R "$source_dir/world" "$d/"
cp bridge/*.java bridge/plugin.yml "$d/src/"
echo 'lab: true' >"$d/plugins/Mineions/config.yml"
python3 - "$d" <<'PY'
from pathlib import Path
import sys
folder=Path(sys.argv[1])
assert (folder/'workshop.lab').is_file()
path=folder/'src/Mineions.java'
s=path.read_text()
anchor='if (a.length==0) return false;'
assert anchor in s
path.write_text(s.replace(anchor,anchor+'''
        if(lab && !(s instanceof Player) && a[0].equals("checkexit")){
            var w=Bukkit.getWorlds().getFirst();
            for(int x=-3;x<=-1;x++)for(int z=0;z<=2;z++)w.getChunkAt(x,z).addPluginChunkTicket(this);
            var feet=w.getBlockAt(-20,16,19);
            for(int y=16;y<=17;y++)for(int z:new int[]{18,20}){
                var b=w.getBlockAt(-20,y,z);
                if(z==18?!b.getType().isAir():b.getType()!=Material.COBBLESTONE)
                    throw new IllegalStateException("Unexpected shelter, wrong replay world");
                b.setType(Material.COBBLESTONE);
                placed.add(coords(b.getLocation()));
                trackStation("Willow",b);
            }
            for(int z:new int[]{18,20})getLogger().info("Door "+z+" score "+Trail.exitScore(this,w.getBlockAt(-20,16,z),feet));
            var actions=new TerrainActions(this,"Willow");
            var plan=actions.exitSteps(feet,true);
            if(plan.size()!=2 || !new TerrainActions(this,"Alder").exitSteps(feet,true).isEmpty())
                throw new IllegalStateException("Wrong exit size or ownership");
            for(int i=0;i<2;i++){
                var pos=plan.get(i).getAsJsonArray("position");
                if(pos.get(0).getAsInt()!=-20 || pos.get(1).getAsInt()!=17-i || pos.get(2).getAsInt()!=20)
                    throw new IllegalStateException("Wrong door "+plan);
            }
            var site=w.getBlockAt(-20,240,19);
            var floor=site.getRelative(0,-1,0);
            floor.setType(Material.STONE);
            if(Gear.blocksOre(site,Material.CRAFTING_TABLE))throw new IllegalStateException("Plain stone");
            floor.setType(Material.IRON_ORE);
            for(var item:List.of(Material.CRAFTING_TABLE,Material.FURNACE,Material.TORCH))
                if(!Gear.blocksOre(site,item))throw new IllegalStateException("Covered iron with "+item);
            floor.setType(Material.STONE);
            site.getRelative(1,0,0).setType(Material.DEEPSLATE_IRON_ORE);
            if(!Gear.blocksOre(site,Material.CRAFTING_TABLE) || Gear.blocksOre(site,Material.TORCH))
                throw new IllegalStateException("Wall ore protection");
            s.sendMessage("PASS south exit, ownership and ore clearance "+plan);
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
trial cmd 'mineions checkexit' | grep 'PASS south exit'
