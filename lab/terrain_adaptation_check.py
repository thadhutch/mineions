"""Reproduce the full hotbar and uneven slope failures in an offline hill lab."""
from physical_check import ask,check,cmd,prep,run,step


def scenario(x,case):
    prep(x)
    try:
        if case=='slope':
            cmd(f'setblock {x+1} 240 0 air')
            cmd(f'setblock {x+1} 239 0 stone')
            _,obs=ask()
            sites=obs['placementOptions']
            assert sites['shelterPossible'] and sites['torchCells'],sites
            assert [x,241,0] not in sites['torchCells']
            assert [x+1,241,0] not in sites['torchCells']
            cmd('mineions stop')
            run([step('emergency_shelter'),step('inspect_inventory')])
            check('dirt',x+1,240,0)
            check('dirt',x+1,241,0)
            check('dirt',x,243,0)
            assert ask()[1]['placementOptions']['enclosed']
        if case=='soil':
            for i in range(1,9):
                cmd(f'item replace entity NPC_Alder hotbar.{i} with cobblestone 2')
            cmd(f'setblock {x+1} 241 0 grass_block')
            run([step('equip',item='STONE_PICKAXE'),step('mine_block',position=[x+1,241,0]),step('inspect_inventory')])
            check('air',x+1,241,0)
            assert ask()[1]['inventory']['STONE_PICKAXE']==1
        if case=='return':
            cmd(f'forceload add {x+7} -1 {x+14} 1')
            cmd(f'fill {x+5} 240 -1 {x+14} 240 1 stone')
            cmd(f'setblock {x+12} 241 0 dirt')
            run([step('mine_block',position=[x+12,241,0]),step('inspect_inventory')])
            check('air',x+12,241,0)
        if case=='tables':
            for name in ['smithing_table','enchanting_table']:cmd('give NPC_Alder '+name)
            run([step('place_block',material='SMITHING_TABLE',position=[x+2,241,0]),
                 step('place_block',material='ENCHANTING_TABLE',position=[x-2,241,0]),
                 step('inspect_inventory')])
            check('smithing_table',x+2,241,0)
            check('enchanting_table',x-2,241,0)
            items=ask()[1]['inventory']
            assert 'SMITHING_TABLE' not in items and 'ENCHANTING_TABLE' not in items
        if case=='downhill':
            cmd(f'fill {x+1} 239 -1 {x+2} 241 1 stone')
            run([step('emergency_shelter'),step('inspect_inventory')])
            assert ask()[1]['placementOptions']['enclosed']
            check('dirt',x,241,0)
            check('dirt',x+1,242,0)
    finally:
        cmd('mineions stop')
        if case=='return':cmd(f'forceload remove {x+7} -1 {x+14} 1')
        cmd(f'forceload remove {x-4} -4 {x+6} 4')


if __name__=='__main__':
    for i,case in enumerate(['soil','slope','return','downhill','tables']):
        scenario(64+20*i,case)
