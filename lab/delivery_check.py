"""Ensure an unreachable teammate does not strand a courier or consume supplies."""
from crew_check import cmd, count, wait_job
import time
cmd('mineions stop')
cmd('mineions quiet')
cmd('fill -5 220 -5 5 220 5 grass_block')
cmd('tp NPC_Willow 0.5 221 0.5')
cmd('tp NPC_Alder 5.5 180 5.5')
cmd('clear NPC_Willow')
cmd('give NPC_Willow spruce_planks 4')
time.sleep(.5)
count('Willow','spruce_planks',4)
start=time.time()
print(cmd('mineions task Willow share spruce_planks 4'))
time.sleep(.5)
assert 'share looking for a safe route' in cmd('mineions status')
wait_job('Willow','share',9)
count('Willow','spruce_planks',4)
assert 'stay' in cmd('mineions status').split('Willow world')[-1]
print('Unreachable delivery cancelled after',round(time.time()-start,1),'seconds. Inventory unchanged.')
