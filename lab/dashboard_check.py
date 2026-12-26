"""Verify real actor tracking in the isolated hill lab."""
from gear_check import cmd
from pathlib import Path
import time,json

path=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/dashboard.json'
def snapshot():
    time.sleep(1.4)
    return json.loads(path.read_text())

cmd('mineions stop')
cmd('difficulty normal')
cmd('time set midnight')
cmd('fill -9 240 -9 9 240 9 stone')
cmd('fill -9 241 -9 9 247 9 air')
cmd('tp NPC_Alder 0.5 241 0.5')
cmd('tp NPC_Willow 5.5 241 3.5')
cmd('kill @e[tag=displaytest]')
for i,m in enumerate(('cow','villager','zombie','pig','sheep')):
    cmd(f'summon {m} {i*3-6}.5 241 -7.5 {{Tags:["displaytest"],NoAI:1b}}')
a=snapshot()
assert {'Alder','Willow'}<={e.get('label') for e in a['actors']}
actors={e['type']:e for e in a['actors'] if e['y']==241}
assert actors['ZOMBIE']['kind']=='hostile' and actors['VILLAGER']['kind']=='villager'
assert actors['COW']['kind']=='wildlife'
cmd('tp @e[tag=displaytest,type=cow] 8.5 241 7.5')
b=snapshot()
assert any(e['id']==actors['COW']['id'] and e['x']==8.5 for e in b['actors'])
cmd('kill @e[tag=displaytest]')
assert not any(e['id']==actors['COW']['id'] for e in snapshot()['actors'])
print('Companions, livestock, villager, hostile mob, movement and removal OK')
