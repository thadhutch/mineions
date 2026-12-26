"""Isolated Normal survival hunt, furnace and eating regression."""
from gear_check import cmd
from pathlib import Path
import json
import sys
import time

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'
cmd('mineions stop')
cmd('difficulty normal')
cmd('time set day')
cmd('weather clear')
cmd('kill @e[tag=mealtest]')
cmd('kill @e[type=item,y=249,dy=10,x=-25,dx=50,z=-25,dz=50]')
cmd('fill -24 250 -24 24 258 24 air')
cmd('fill -24 249 -24 24 249 24 grass_block')
cmd('tp NPC_Alder 0.5 250 0.5')
cmd('clear NPC_Alder')
for item in ('stone_sword','coal','cobblestone 8','crafting_table'):
    cmd('give NPC_Alder '+item)
cmd('fill -6 250 -1 -4 250 1 oak_fence outline')
cmd('setblock -5 250 0 air')
# Keep the second run outside the first run's remembered construction site.
wild=(0,10) if '--auto' in sys.argv else (10,0)
for x,z,tag in [(-5,0,'pen'),(*wild,'wild')]:
    print(cmd(f'summon cow {x+.5} 250 {z+.5} {{Tags:["mealtest","{tag}"],NoAI:1b}}'))
cmd('scoreboard objectives add hunted minecraft.killed:minecraft.cow')
cmd('scoreboard players reset NPC_Alder hunted')
cmd('effect give NPC_Alder saturation 1 2 true')
time.sleep(1.3)
cmd('effect give NPC_Alder hunger 4 255 true')
time.sleep(4.4)
level=int(cmd('data get entity NPC_Alder foodLevel').split()[-1])
assert 12<=level<=17,level
print(cmd('mineions status'))
before=set(queue.glob('*.ask'))
cmd('mineions alder get food')
path,=set(queue.glob('*.ask'))-before
path.unlink()
decision=dict(action='plan',mode='replace',goal='Get a meal',steps=[dict(action='food')],say='')
if '--auto' in sys.argv:
    decision=dict(action='mine',say='')
path.with_suffix('.reply').write_text(json.dumps(decision))
cooking=False
for _ in range(55):
    time.sleep(1)
    status=cmd('mineions status').splitlines()[0]
    print(status,flush=True)
    cooking|='cooking BEEF' in status
    if cooking and 'food=20' in status:
        break
else:
    raise AssertionError(cmd('mineions plan'))
assert 'has 1 ' in cmd('scoreboard players get NPC_Alder hunted')
assert '10.0f' in cmd('data get entity @e[tag=pen,limit=1] Health')
assert 'No items' in cmd('clear NPC_Alder coal 0')
cmd('mineions stop')
print('One wild kill, penned cow unharmed, real fuel spent and hunger restored')
