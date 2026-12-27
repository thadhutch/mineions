"""Strict JSON contract for Opus's physical plan steps. Java verifies the world."""
import re

FIELDS = {
    'enchant':'item position', 'smith':'item position',
    'walk_to':'position', 'approach_block':'position', 'jump':'', 'sneak':'enabled',
    'look_at':'position', 'climb':'vertical height', 'use_item':'item position',
    'interact':'position', 'attack':'entity', 'mine_block':'position',
    'place_block':'material position', 'place_torch':'position', 'bridge_to':'position',
    'scaffold_up':'height', 'dig_staircase':'direction length vertical',
    'dig_tunnel':'direction length', 'seal_entrance':'position', 'emergency_shelter':'',
    'equip':'item', 'drop_item':'item count', 'withdraw':'position item count',
    'deposit':'position item count', 'smelt':'item count', 'cook':'item count',
    'inspect_container':'position', 'scan_area':'radius', 'inspect_direction':'direction',
    'find_blocks':'material', 'find_entities':'type', 'inspect_route':'position',
    'inspect_inventory':'', 'inspect_block':'position',
}

LIMITS={'height':6,'radius':8,'length':8,'count':16}


def validate(step):
    action=step['action']
    fields=FIELDS[action].split()
    if set(step)!={'action',*fields}:
        raise ValueError('Incorrect physical step fields')
    for key in fields:
        v=step[key]
        if key=='position':
            valid=(isinstance(v,list) and len(v)==3 and all(type(n) is int for n in v)
                   and -2048<=v[1]<=2047 and max(abs(v[0]),abs(v[2]))<=30000000)
        elif key in LIMITS:
            valid=type(v) is int and 1<=v<=LIMITS[key]
        elif key=='enabled':
            valid=type(v) is bool
        elif key=='direction':
            valid=v in ('north','east','south','west') or action=='inspect_direction' and v in ('up','down')
        elif key=='vertical':
            valid=v in ('up','down')
        elif key=='entity':
            valid=isinstance(v,str) and re.fullmatch('[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}',v)
        else:
            valid=isinstance(v,str) and re.fullmatch('[A-Z][A-Z0-9_]{0,63}',v)
        if not valid:
            raise ValueError(f'Invalid {key} for {action}')


PROMPT = """
For local problems compose these extra plan.steps using exactly the fields shown.
""" + ', '.join(f"{a}({fields.replace(' ', ',')})" for a,fields in FIELDS.items()) + """
Use JSON objects, e.g. {"action":"place_block","material":"DIRT","position":[7,15,-66]}.
position is absolute integer [x,y,z], feet for walk_to/bridge_to/inspect_route,
lower opening for seal_entrance, exact cell otherwise. Local walking range 40.
Compute target minus current position before digging. East increases X, west
decreases X, south increases Z and north decreases Z, including at negative Z.
Check the endpoint of a short tunnel before committing to more excavation.
Use UPPERCASE Minecraft material/item/type. count 1..16, height 1..6, length
and radius 1..8, enabled true/false, vertical up/down, direction north/east/south/west
(also up/down for inspect_direction). find_entities type ALL, HOSTILE or mob name.
End a short plan with an inspection to see inspections before deciding what to do.
Scans sample visible blocks. A missing hit does not establish absence. After a
failure, inspect the actual state. Dependent physical work may have been canceled.
Prefer existing skills for routine goals. Use approach_block to get within reach.
Walk only on solid safe ground. place_block uses plain dirt, cobblestone, cobbled
deepslate, stone, andesite, diorite, granite, tuff, planks, SMITHING_TABLE or ENCHANTING_TABLE. bridge_to is level
and straight, at most 8 blocks. Climb dry ladders, sneak lasts up to 10 seconds.
emergency_shelter digs into a safe bank or encloses you with spare blocks. Use
mine_block to reopen your own temporary seal. Never damage player work.
Use interact for unprotected wooden doors/gates. use_item supports BONE_MEAL on
crops, BUCKET on contained water or WATER_BUCKET at an empty contained basin.
Only inspect/deposit/withdraw at the marked shared pantry. Drop ordinary spare
supplies only. For cook/smelt specify raw input and batch size, counting pending
matching furnace work. enchant uses the highest affordable offer at a nearby
enchanting table with lapis and XP. smith upgrades diamond equipment at a smithing
table using one netherite ingot and upgrade template. Supply the current item's ID.
Use these only for your own gear. Carry fuel and a furnace or approach your own furnace.
"""
