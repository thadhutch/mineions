"""Real AI-free creeper contact, tested only in a disposable hill lab."""
from physical_check import cmd,prep,queue
import json,time

def run(shield):
    x=96 if shield else 82
    prep(x)
    cmd('give NPC_Alder stone_sword')
    if shield:cmd('give NPC_Alder shield')
    cmd('difficulty normal')
    cmd('time set night')
    cmd('mineions mine')
    time.sleep(.6)
    # An extended fuse allows observation before removing this fixture.
    cmd(f'summon creeper {x+3.5} 241 0.5 {{Tags:["blast_lab"],NoAI:1b,ignited:1b,Fuse:200s}}')
    try:
        until=time.monotonic()+5
        seen=False
        while time.monotonic()<until:
            bot=json.loads((queue.parent/'dashboard.json').read_text())['bots']['Alder']
            if 'creeper' in bot['progress'].lower():
                seen=True
                if shield:assert bot['equipment'].get('OFF_HAND')=='SHIELD',bot
            if seen and bot['pos']['x']<=x-2:break
            time.sleep(.1)
        else:raise AssertionError((seen,bot['pos'],bot['progress']))
        print('Creeper interrupted work, safe retreat',shield,bot['pos'],bot['progress'])
    finally:
        cmd('kill @e[tag=blast_lab]')
        cmd('mineions stop')
        cmd('difficulty peaceful')
        cmd('time set day')

def detonation(x):
    prep(x)
    cmd(f'fill {x-12} 240 -5 {x+8} 240 5 stone')
    cmd(f'fill {x-12} 241 -5 {x+8} 246 5 air')
    cmd(f'setblock {x+2} 240 0 dirt')
    cmd('difficulty normal')
    cmd('time set night')
    cmd('mineions mine')
    time.sleep(.5)
    try:
        result=cmd(f'summon creeper {x+2.5} 241 0.5 {{Tags:["blast_lab"],NoAI:1b,ignited:1b,Fuse:30s}}')
        assert 'creeper' in result.lower(),result
        time.sleep(2.5)
        assert 'failed' in cmd('execute if entity @e[tag=blast_lab]').lower()
        assert 'failed' in cmd(f'execute if block {x+2} 240 0 dirt').lower()
        b=json.loads((queue.parent/'dashboard.json').read_text())['bots']['Alder']
        assert b['online'] and b['pos']['x']<=x-3 and b['health']>=14,b
        print('Survived actual normal-fuse explosion:',b['pos'],b['health'])
    finally:
        cmd('kill @e[tag=blast_lab]')
        cmd('mineions stop')
        cmd('difficulty peaceful')
        cmd('time set day')


if __name__=='__main__':
    run(False)
    run(True)
    detonation(150)
