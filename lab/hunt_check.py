"""Normal-difficulty living mobs. Run only in the network-isolated hill lab."""
from physical_check import cmd,queue,ask
import json,time,sys

def arena():
    cmd('mineions stop')
    cmd('difficulty peaceful')
    cmd('time set night')
    cmd('forceload add -32 -16 32 16')
    time.sleep(.8)
    cmd('fill -30 269 -12 30 278 12 air')
    cmd('fill -30 269 -12 30 269 12 dirt')
    cmd('kill @e[type=item,y=270,x=-30,z=-12,dx=60,dy=8,dz=24]')
    cmd('tp NPC_Alder 0.5 270 0.5')
    cmd('clear NPC_Alder')
    cmd('effect give NPC_Alder instant_health 1 5')
    cmd('effect give NPC_Alder saturation 1 5')
    cmd('give NPC_Alder stone_sword')
    cmd('give NPC_Alder shield')
    time.sleep(.5)
    path,_=ask()
    path.unlink()
    path.with_suffix('.reply').write_text(json.dumps(dict(action='guard',say='')))
    time.sleep(.7)
    cmd('difficulty normal')

def state():
    return json.loads((queue.parent/'dashboard.json').read_text())['bots']['Alder']

def hunt():
    arena()
    print(cmd('summon creeper 6.5 270 0.5 {PersistenceRequired:1b,Tags:["hunt_test"]}'),flush=True)
    hurt=False
    log=queue.parents[2]/"logs/latest.log"
    old=log.stat().st_size
    for _ in range(64):
        time.sleep(.35)
        result=cmd('data get entity @e[tag=hunt_test,limit=1] Health')
        if 'No entity' in result or result.endswith(': 0.0f'):break
        if 'entity data' in result and not result.endswith('20.0f'):hurt=True
    else:raise AssertionError(cmd('mineions status'))
    assert hurt and state()['health']==20, state()['progress']
    with log.open() as stream:
        stream.seek(old)
        kills=[l for l in stream if 'Alder defeated creeper at' in l]
    assert len(kills)==1,kills
    print(kills[0].strip(),flush=True)
    assert 'no blocks were filled' in cmd('fill -30 269 -12 30 269 12 dirt replace air').lower(), 'Blast crater'
    drop=int(kills[0].split(' dropped ')[1].split()[0])
    if drop:
        for _ in range(55):
            time.sleep(.2)
            count=state()['inventory'].get('GUNPOWDER',0)
            if count==drop:
                print('Gunpowder collected:',count,flush=True)
                return count
        raise AssertionError((drop,state()['inventory'],state()['pos']))
    return 0


def skeleton():
    arena()
    cmd('summon skeleton 11.5 270 0.5 {PersistenceRequired:1b,Tags:["archer_test"],equipment:{mainhand:{id:"minecraft:bow",count:1}}}')
    for _ in range(45):
        time.sleep(.3)
        b=state()
        shield=[s for s in b['progression']['durability'] if s['item']=='SHIELD']
        if shield and shield[0]['usesLeft']<shield[0]['max']:
            print('Shield absorbed a skeleton shot',shield,b['health'],flush=True)
            assert b['health']==20
            return
    raise AssertionError((state()['progress'],state()['health'],shield))

def charged():
    arena()
    cmd('summon creeper 5.5 270 0.5 {powered:1b,PersistenceRequired:1b,Tags:["charged_test"]}')
    for _ in range(25):
        time.sleep(.25)
        if state()['pos']['x']<=-3:
            health=cmd('data get entity @e[tag=charged_test,limit=1] Health')
            assert health.endswith('20.0f'),health
            print('Kept distance from charged creeper without striking',flush=True)
            return
    raise AssertionError(state()['progress'])


if __name__=='__main__':
    try:
        if '--skeleton' in sys.argv:skeleton()
        elif '--charged' in sys.argv:charged()
        else:
            for i in range(6):
                if hunt():break
            else:raise AssertionError('No natural gunpowder collected')
    finally:
        cmd('mineions stop')
        cmd('difficulty peaceful')
