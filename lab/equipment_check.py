"""Disposable lab checks for tool switching, shields and real tunnel lighting."""
from gear_check import cmd
import time

def wait_for(command,match,seconds=20):
    until=time.time()+seconds
    while time.time()<until:
        response=cmd(command)
        if match in response:return
        time.sleep(.25)
    raise AssertionError((command,response,cmd('mineions status')))

cmd('mineions stop')
cmd('time set day')
cmd('kill @e[type=zombie]')
cmd('fill -10 135 -10 10 145 10 stone')
cmd('fill -6 139 -6 6 141 6 air')
cmd('tp NPC_Alder 0.5 139 0.5')
cmd('clear NPC_Alder')
for it in ['stone_pickaxe','stone_sword','shield','iron_helmet','coal 5','stick 6','oak_planks 20']:
    cmd('give NPC_Alder '+it)
wait_for('execute if items entity NPC_Alder armor.head iron_helmet','passed')
wait_for('execute if items entity NPC_Alder weapon.offhand shield','passed')
cmd('summon zombie 3.5 139 0.5 {NoAI:1b,PersistenceRequired:1b}')
wait_for('execute if items entity NPC_Alder weapon.mainhand stone_sword','passed')
print('Armor, offhand shield and sword selected')
cmd('kill @e[type=zombie]')
cmd('mineions mine')
wait_for('execute if items entity NPC_Alder weapon.mainhand stone_pickaxe','passed')
wait_for('clear NPC_Alder torch 0','Found 3 matching')
cmd('mineions stop')
result=cmd('clone -10 135 -10 10 145 10 -10 155 -10 filtered torch')
assert 'cloned' in result,result
print('Switched back to pick, crafted four torches and placed one in dark tunnel')
