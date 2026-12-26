"""Run against the offline, disposable mineions-hill container only."""
import json
import subprocess
import sys
import time


def docker(*args):
    return subprocess.check_output(['docker',*args],text=True).strip()


lab='mineions-hill'
info=json.loads(docker('inspect',lab))[0]
if info['HostConfig']['NetworkMode']!='none' or not any(
    m['Destination']=='/data' and m['Source'].endswith('/runtime/hill')
    for m in info['Mounts']):
    sys.exit('Expected network-isolated disposable hillside server')


def cmd(command):
    return docker('exec',lab,'rcon-cli','--password','lab-only',command)


def start(floor=False):
    cmd('mineions stop')
    cmd('time set day')
    cmd('weather clear')
    cmd('forceload add -12 -12 44 12')
    time.sleep(2)
    cmd('kill @e[type=item,x=-12,y=117,z=-12,dx=56,dy=20,dz=24]')
    # Two identical work sites. The natural resources are blocks, never inventory grants.
    for name,x in [('Alder',0),('Willow',32)]:
        cmd(f'fill {x-12} 119 -12 {x+12} 134 12 air')
        cmd(f'fill {x-12} 122 -12 {x+12} 122 12 grass_block')
        cmd(f'fill {x-12} 121 -12 {x+12} 121 12 stone')
        if floor:
            cmd(f'fill {x-12} 119 1 {x+12} 122 12 stone')
        else:
            cmd(f'fill {x-12} 123 7 {x+12} 125 10 stone')
        if not floor:
            result=cmd(f'fill {x-11} 123 7 {x-5} 124 9 iron_ore')
            if '42' not in result: raise RuntimeError(result)
            cmd(f'fill {x+6} 123 7 {x+9} 124 8 coal_ore')
        for dx in [-7,-3,3,7]:
            a=x+dx
            cmd(f'fill {a-1} 126 -4 {a+1} 128 -2 oak_leaves[persistent=true]')
            cmd(f'fill {a} 123 -3 {a} 127 -3 oak_log')
        if 'No entity' in cmd(f'data get entity NPC_{name} Pos'):
            cmd(f'fp spawn {name} minecraft:overworld {x+.5} 123 0.5')
            time.sleep(1)
        cmd(f'tp NPC_{name} {x+.5} 123 0.5')
        cmd(f'clear NPC_{name}')
        inventory=cmd(f'data get entity NPC_{name} Inventory')
        if not inventory.endswith('[]'): raise RuntimeError(inventory)
        print(name,inventory,flush=True)
    cmd('mineions mine')


def armor():
    for name in ['Alder','Willow']:
        for slot,item in [('head','helmet'),('chest','chestplate'),('legs','leggings'),('feet','boots')]:
            result=cmd(f'execute if items entity NPC_{name} armor.{slot} minecraft:iron_{item}')
            if 'passed' not in result.lower(): raise AssertionError((name,slot,result))
        print(name, 'full iron armor verified')


if __name__=='__main__':
    if sys.argv[1]=='start': start()
    elif sys.argv[1]=='floor': start(floor=True)
    elif sys.argv[1]=='verify-floor':
        for name in ['Alder','Willow']:
            result=cmd(f'clear NPC_{name} minecraft:stone_pickaxe 0')
            if 'Found 1 matching' not in result: raise AssertionError((name,result))
            print(name, 'crafted a stone pick from floor stone')
    elif sys.argv[1]=='verify': armor()
    elif sys.argv[1]=='status':
        print(cmd('mineions status'))
        for n in ['Alder','Willow']:
            print(cmd('data get entity NPC_'+n+' equipment'))
