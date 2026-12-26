"""Test the real Paper enchanting and smithing menus in the guarded hill lab."""
from physical_check import cmd,prep,step,run
import re

def has(material,n):
    result=cmd('clear NPC_Alder '+material+' 0')
    assert (('Found '+str(n)+' ') in result if n else 'No items' in result),result

def upgrade():
    prep(70)
    cmd('clear NPC_Alder')
    cmd('give NPC_Alder diamond_sword')
    cmd('setblock 72 241 0 enchanting_table')
    cmd('setblock 70 241 2 smithing_table')
    cmd('experience set NPC_Alder 20 levels')
    cmd('give NPC_Alder lapis_lazuli 3')
    cmd('give NPC_Alder netherite_upgrade_smithing_template')
    cmd('give NPC_Alder netherite_ingot')
    run([step('enchant',item='DIAMOND_SWORD',position=[72,241,0]),
         step('smith',item='DIAMOND_SWORD',position=[70,241,2])])
    cmd('mineions stop')
    has('netherite_sword',1)
    for item in ['diamond_sword','netherite_upgrade_smithing_template','netherite_ingot']:
        has(item,0)
    level=cmd('experience query NPC_Alder levels')
    # The seed and bookshelves determine which slots have valid offers.
    spent=20-int(re.search(r'(\d+) experience levels',level)[1])
    assert 1<=spent<=3,level
    has('lapis_lazuli',3-spent)
    gear=cmd('data get entity NPC_Alder Inventory')
    assert 'enchantments' in gear,gear
    print('Verified enchanted netherite sword and all input/XP costs')

if __name__=='__main__':
    upgrade()
