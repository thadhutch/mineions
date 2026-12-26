"""Exercise a lit staircase with a missing step on the isolated hill lab."""
from crew_check import cmd,queue,wait_job
import json,time,re

cmd('mineions stop')
cmd('mineions quiet')
cmd('time set day')
cmd('difficulty peaceful')
cmd('tick rate 70')
cmd('fill -4 188 -4 18 210 4 air')
cmd('fill -4 188 -4 18 199 4 stone')
cmd('fill -4 199 -4 18 199 4 grass_block')
for x in range(12):
    y=190+max(0,x-1)
    cmd(f'fill {x} {y} 0 {x} {y+2} 0 air')
cmd('setblock 0 190 0 torch')
cmd('setblock 2 190 0 air')
cmd('setblock 6 195 0 torch')
cmd('fill 14 203 -1 16 205 1 oak_leaves[persistent=true]')
cmd('fill 15 200 0 15 204 0 oak_log')
for n,x,y in [('Alder',0,190),('Willow',12,200)]:
    cmd(f'tp NPC_{n} {x}.5 {y} 0.5')
    cmd(f'clear NPC_{n}')
cmd('give NPC_Alder cobblestone 24')
cmd('give NPC_Alder coal 6')
cmd('give NPC_Alder stone_pickaxe')
time.sleep(.5)
cmd('mineions task Willow meet')
wait_job('Willow','meet',18)
assert 'passed' in cmd('execute at NPC_Alder if entity @a[name=NPC_Willow,distance=..3]')
print('Reached teammate via torch-lit descent',flush=True)
cmd('tp NPC_Willow 18.5 200 0.5')
before=set(queue.glob('*.ask'))
cmd('mineions alder mine')
path,=set(queue.glob('*.ask'))-before
path.unlink()
path.with_suffix('.reply').write_text(json.dumps(dict(action='mine',say='')))
deadline=time.time()+45
while time.time()<deadline:
    stat=cmd('mineions status')
    if re.search(r'Alder world -?\d+ 19[01] .*logs=[1-9]',stat):break
    time.sleep(.6)
else:raise AssertionError(stat)
assert 'passed' in cmd('execute if block 2 190 0 cobblestone')
assert 'Found' in cmd('clear NPC_Alder oak_planks 0')
cmd('mineions stop')
print('Repaired the step, gathered wood and returned underground')
