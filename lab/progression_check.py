"""Verify actual automatic crafting, upgrading and replacement on an isolated hill server."""
from gear_check import cmd
import time


def wait_for(command,match,seconds=16):
    until=time.monotonic()+seconds
    while time.monotonic()<until:
        reply=cmd(command)
        if match in reply:return
        time.sleep(.3)
    raise AssertionError((command,reply,cmd('mineions status'),cmd('data get entity NPC_Alder Inventory')))


def count(item,number):
    wait_for('clear NPC_Alder '+item+' 0','Found '+str(number)+' matching')


def equipped(slot,item):
    wait_for('execute if items entity NPC_Alder '+slot+' '+item,'passed')


def give(stack):
    cmd('give NPC_Alder '+stack)


cmd('mineions stop')
cmd('time set day')
cmd('difficulty peaceful')
cmd('forceload add -8 -8 8 8')
cmd('fill -8 278 -8 8 278 8 stone')
cmd('fill -8 279 -8 8 284 8 air')
cmd('setblock 1 279 0 crafting_table')
cmd('tp NPC_Alder 0.5 279 0.5')
cmd('clear NPC_Alder')
try:
    for item in ['stone_pickaxe','stone_sword','iron_ingot 33','oak_planks 20','stick 30',
                 'cobblestone 20','arrow','string 3','bread','torch 20']:
        give(item)
    cmd('mineions mine')
    count('iron_pickaxe',1)
    count('iron_sword',1)
    equipped('weapon.offhand','shield')
    equipped('armor.head','iron_helmet')
    equipped('armor.chest','iron_chestplate')
    equipped('armor.legs','iron_leggings')
    equipped('armor.feet','iron_boots')
    count('bucket',1)
    count('stone_shovel',1)
    count('stone_axe',1)
    count('bow',1)
    print('Iron weapons, shield, armor, bucket and utility tools verified',flush=True)
    cmd('mineions stop')
    cmd('tp NPC_Alder 0.5 279 0.5')
    cmd('clear NPC_Alder iron_pickaxe')
    give('iron_pickaxe[damage=249]')
    cmd('item replace entity NPC_Alder weapon.offhand with shield[damage=335]')
    give('iron_ingot 7')
    cmd('mineions mine')
    count('iron_pickaxe',2)
    count('iron_ingot',3)
    equipped('weapon.offhand','shield[damage=0]')
    print('Low durability triggered exactly one replacement',flush=True)
    give('diamond 29')
    count('diamond_pickaxe',1)
    count('diamond_sword',1)
    equipped('armor.head','diamond_helmet')
    equipped('armor.chest','diamond_chestplate')
    equipped('armor.legs','diamond_leggings')
    equipped('armor.feet','diamond_boots')
    count('iron_ingot',3)
    print('Diamond weapons and armor verified, no extra iron spent',flush=True)
    cmd('mineions stop')
    cmd('tp NPC_Alder 0.5 279 0.5')
    for item in ['diamond 4','book 2','obsidian 8','netherite_upgrade_smithing_template',
                 'netherite_scrap 4','gold_ingot 4']:
        give(item)
    cmd('mineions mine')
    count('enchanting_table',1)
    count('netherite_ingot',1)
    count('smithing_table',1)
    count('diamond',2)
    cmd('mineions stop')
    cmd('clear NPC_Alder enchanting_table')
    cmd('setblock -1 279 0 enchanting_table')
    cmd('mineions mine')
    time.sleep(1)
    count('diamond',2)
    print('Enchanting and smithing prepared without duplicating placed table',flush=True)
finally:
    cmd('mineions stop')
