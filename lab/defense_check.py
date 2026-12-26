"""Exercise real ranged defense in an offline hill lab. No live worlds or Claude calls."""
from gear_check import cmd
import json
from pathlib import Path
import time
import sys

root=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions'

def state():
    return json.loads((root/'dashboard.json').read_text())['bots']['Alder']

def wait_for(predicate,timeout=6):
    end=time.monotonic()+timeout
    while time.monotonic()<end:
        if predicate():return
        time.sleep(.15)
    raise AssertionError((state(),cmd('mineions status')))

def setup(x):
    cmd('mineions stop')
    cmd('kill @e[tag=defense_lab]')
    cmd('difficulty peaceful')
    cmd('time set night')
    cmd(f'forceload add {x-6} -6 {x+10} 6')
    cmd(f'fill {x-6} 259 -6 {x+10} 259 6 stone')
    cmd(f'fill {x-6} 260 -6 {x+10} 265 6 air')
    cmd(f'tp NPC_Alder {x+.5} 260 0.5')
    cmd('clear NPC_Alder')
    cmd('give NPC_Alder cobblestone 8')
    time.sleep(.4)

def archer(x):
    # Enter the active job before spawning. A hit while still on hold can
    # trigger a retreat tick and shift the expected wall by a block.
    cmd('difficulty normal')
    cmd('mineions mine')
    cmd('summon skeleton '+str(x+6.5)+' 260 0.5 {Tags:["defense_lab"],NoAI:1b,Silent:1b,PersistenceRequired:1b,equipment:{mainhand:{id:"minecraft:bow",count:1}}}')

def wall(x,y):
    return 'passed' in cmd(f'execute if block {x} {y} 0 cobblestone').lower()

def teardown(x):
    cmd('mineions stop')
    cmd('kill @e[tag=defense_lab]')
    cmd('difficulty peaceful')
    cmd('time set day')
    cmd(f'forceload remove {x-6} -6 {x+10} 6')

def natural(x):
    setup(x)
    try:
        cmd(f'fill {x+1} 260 1 {x+1} 262 3 stone')
        archer(x)
        wait_for(lambda:state().get('pos',{}).get('z',0)>=1 and 'cover' in state().get('progress','').lower())
        assert 'Found 8 ' in cmd('clear NPC_Alder cobblestone 0')
        print('Used nearby cover without spending blocks',flush=True)
    finally:teardown(x)

def barrier(x):
    setup(x)
    try:
        cmd('effect give NPC_Alder instant_health 1 5')
        cmd('difficulty normal')
        cmd('effect give NPC_Alder hunger 4 255 true')
        wait_for(lambda:state().get('food',20)<=17)
        cmd('effect clear NPC_Alder hunger')
        cmd('damage NPC_Alder 8 minecraft:generic')
        archer(x)
        wait_for(lambda:wall(x+1,260) and wall(x+1,261))
        assert 'Found 6 ' in cmd('clear NPC_Alder cobblestone 0')
        cmd('give NPC_Alder cooked_beef 1')
        wait_for(lambda:state().get('inventory',{}).get('COOKED_BEEF')==1)
        before=state()['food']
        wait_for(lambda:state()['food']>before and not state()['inventory'].get('COOKED_BEEF'))
        row=state()
        assert row['pos']['x']==x and row['pos']['z']==0 and 'cover' in row['progress'].lower(),row
        cmd('kill @e[tag=defense_lab]')
        wait_for(lambda:'cover' not in state().get('progress','').lower())
        print('Built a two-block screen, ate while hidden, resumed after attacker gone',flush=True)
    finally:teardown(x)

def tactic(x):
    setup(x)
    try:
        cmd('effect give NPC_Alder instant_health 1 5')
        cmd('give NPC_Alder shield')
        cmd('difficulty normal')
        cmd('summon skeleton '+str(x+7.5)+' 260 0.5 {Tags:["defense_lab"],NoAI:1b,Silent:1b,PersistenceRequired:1b,equipment:{mainhand:{id:"minecraft:bow",count:1}}}')
        queue=root/'queue'
        before=set(queue.glob('*.ask'))
        cmd('mineions mine')
        for _ in range(40):
            for path in set(queue.glob('*.ask'))-before:
                if not path.exists():continue
                obs=json.loads(path.read_text())
                if obs['name']=='Alder' and obs.get('enemy')=='SKELETON':break
            else:
                time.sleep(.08)
                continue
            break
        else:raise AssertionError('No combat observation')
        assert 'Found 8 ' in cmd('clear NPC_Alder cobblestone 0')
        path.unlink()
        tmp=path.with_suffix('.tmp')
        tmp.write_text(json.dumps(dict(action='cover',say='')))
        tmp.replace(path.with_suffix('.reply'))
        wait_for(lambda:wall(x+1,260) and wall(x+1,261))
        assert 'Found 6 ' in cmd('clear NPC_Alder cobblestone 0')
        print('scripted cover command caused two-block screen')
    finally:teardown(x)


if __name__=='__main__':
    # Test the model-selected screen separately to respect the build cooldown.
    if '--tactic' in sys.argv:
        tactic(46)
    else:
        natural(4)
        barrier(25)
