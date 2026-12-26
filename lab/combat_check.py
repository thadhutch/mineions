"""Normal difficulty combat on the same isolated server as gear_check."""
from gear_check import cmd
from pathlib import Path
import time
import json
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from bridge import brain
queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'
cmd('mineions stop')
cmd('difficulty peaceful')
time.sleep(.6)
cmd('difficulty normal')
cmd('time set day')
cmd('kill @e[type=zombie]')
cmd('fill -9 135 -9 9 145 9 stone')
cmd('fill -6 139 -6 6 141 6 air')
cmd('setblock 0 142 0 sea_lantern')
cmd('tp NPC_Alder 0.5 139 0.5')
cmd('clear NPC_Alder')
cmd('give NPC_Alder stone_sword')
cmd('scoreboard objectives add mineKills minecraft.killed:minecraft.zombie')
cmd('scoreboard players reset NPC_Alder mineKills')
before=set(queue.glob('*.ask'))
cmd('mineions alder guard')
path,=set(queue.glob('*.ask'))-before
path.unlink()
path.with_suffix('.reply').write_text(json.dumps(dict(action='guard',say='')))
time.sleep(.6)
print(cmd('mineions status'),flush=True)
print(cmd('summon zombie 4.5 139 0.5 {PersistenceRequired:1b,Tags:["testzombie"]}'),flush=True)
for i in range(35):
    # Feed the same fight tactic used by the live Opus controller.
    for path in set(queue.glob('*.ask'))-before:
        obs=json.loads(path.read_text())
        if obs.get('enemy')=='ZOMBIE' and obs['name']=='Alder':
            path.unlink()
            reply=brain.decide(obs,False) if '--opus' in sys.argv else dict(action='fight',say='')
            path.with_suffix('.reply').write_text(json.dumps(reply))
    time.sleep(1)
    result=cmd('scoreboard players get NPC_Alder mineKills')
    if 'has 1 ' in result:
        print(result,cmd('mineions status'))
        print(cmd('data get entity NPC_Alder SelectedItem'))
        break
    if i%4==0:print(cmd('data get entity @e[tag=testzombie,limit=1] Health'),cmd('mineions status'),flush=True)
else:raise AssertionError(result)
