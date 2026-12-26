"""Reply to a genuine lab combat observation and check server-side damage."""
from physical_check import cmd, prep, queue
import json
import time

prep(-36)
cmd('time set night')
cmd('difficulty normal')
cmd('clear NPC_Alder')
cmd('give NPC_Alder stone_sword')
cmd('fill -37 241 -1 -37 243 1 stone')
cmd("fill -37 241 -1 -35 243 -1 stone")
cmd("fill -37 241 1 -35 243 1 stone")
time.sleep(1.3)
before=set(queue.glob('*.ask'))
try:
    cmd('summon zombie -34.5 241 0.5 {Tags:["lab_target"],NoAI:1b,Silent:1b,PersistenceRequired:1b}')
    cmd('mineions mine')
    for _ in range(50):
        for path in set(queue.glob('*.ask'))-before:
            if not path.exists():continue
            obs=json.loads(path.read_text())
            if obs['name']=='Alder' and obs.get('enemy')=='ZOMBIE':break
        else:
            time.sleep(.08)
            continue
        break
    else:raise AssertionError('No combat observation')
    time.sleep(.7)
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='attack',entity=obs['enemyId'],say='')))
    tmp.replace(path.with_suffix('.reply'))
    time.sleep(.65)
    health=cmd('data get entity @e[tag=lab_target,limit=1] Health')
    assert 'entity data:' in health and '20.0f' not in health,health
    print('Confirmed matching combat target took damage',health)
finally:
    cmd('mineions stop')
    cmd('kill @e[tag=lab_target]')
    cmd('difficulty peaceful')
    cmd('time set day')
