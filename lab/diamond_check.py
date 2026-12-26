"""Collect exposed diamonds with mixed pickaxe tiers in the isolated hill lab."""
from physical_check import cmd,prep,run,step

prep(120)
cmd('give NPC_Alder iron_pickaxe')
cmd('give NPC_Alder bread 2')
cmd('give NPC_Alder oak_planks 16')
cmd('give NPC_Alder stick 4')
cmd('setblock 122 241 0 diamond_ore')
try:
    run([step('diamond',count=1),step('inspect_inventory')])
    assert 'Found 1 ' in cmd('clear NPC_Alder diamond 0')
    print('Successfully mined and collected an exposed diamond with stone and iron picks in pack.')
finally:
    cmd('mineions stop')
