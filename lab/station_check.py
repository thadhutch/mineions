"""Check station telemetry and Opus observations in a fresh, isolated hill lab only."""
from gear_check import cmd
from pathlib import Path
import json
import time

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'
dashboard=queue.parent/'dashboard.json'


def ask():
    before=set(queue.glob('*.ask'))
    message=cmd('mineions alder Check furnace work')
    for _ in range(25):
        for path in set(queue.glob('*.ask'))-before:
            obs=json.loads(path.read_text())
            if obs['name']=='Alder' and not obs.get('autonomous'):
                return path,obs
        time.sleep(.1)
    raise AssertionError(message)


def wait_for(check,seconds=12):
    deadline=time.monotonic()+seconds
    while time.monotonic()<deadline:
        bot=json.loads(dashboard.read_text())['bots']['Alder']
        if check(bot):
            return bot
        time.sleep(.25)
    raise AssertionError((bot.get('progress'),bot.get('stations'),cmd('mineions plan')))


def reply(path,**data):
    path.unlink()
    temp=path.with_suffix('.tmp')
    temp.write_text(json.dumps(dict(say='',**data)))
    temp.replace(path.with_suffix('.reply'))


def active(bot,role):
    return bot.get('stations',{}).get(role,{}).get('state')=='working'


def verify(bot,role,item):
    station=bot['stations'][role]
    assert station['accessible'] and station['burnTicks']>0,station
    assert station['input']['item']==item and station['input']['count']==1,station
    assert not bot['inventory'].get(item),bot['inventory']
    assert 0<=station['progressPercent']<=100,station


for command in ['mineions stop','mineions quiet','difficulty peaceful','time set day',
                'fill -9 258 -9 9 258 9 stone','fill -9 259 -9 9 263 9 air',
                'tp NPC_Alder 0.5 259 0.5','clear NPC_Alder']:
    cmd(command)
try:
    for item in ['stone_pickaxe','raw_iron','beef','coal 2','furnace 2']:
        cmd('give NPC_Alder '+item)
    time.sleep(1)
    path,_=ask()
    reply(path,action='plan',mode='replace',goal='Check furnace accounting',steps=[
        dict(action='smelt',item='RAW_IRON',count=1),dict(action='cook',item='BEEF',count=1),dict(action='inspect_inventory')])
    for role,item,label in [('smith','RAW_IRON','smelt'),('kitchen','BEEF','cook')]:
        bot=wait_for(lambda b:active(b,role),20)
        verify(bot,role,item)
        assert label in bot['progress'].lower(),bot['progress']
        path,obs=ask()
        verify(obs,role,item)
        reply(path,action='report')
        time.sleep(.5)
    bot=wait_for(lambda b:b['inventory'].get('COOKED_BEEF')==1,15)
    assert bot['inventory'].get('IRON_INGOT')==1
    for station in bot['stations'].values():
        assert 'input' not in station and 'output' not in station,station

    # A replacement at the same coordinate has no companion ownership tag.
    cmd('mineions stop')
    loc=' '.join(map(str,bot['stations']['smith']['position']))
    cmd('setblock '+loc+' air')
    cmd('setblock '+loc+' furnace')
    cmd('item replace block '+loc+' container.0 with minecraft:gold_ore 3')
    bot=wait_for(lambda b:b['stations']['smith']['state']=='unverified')
    assert not bot['stations']['smith']['accessible'] and 'input' not in bot['stations']['smith']
    path,obs=ask()
    assert 'input' not in obs['stations']['smith']
    reply(path,action='report')
    print('Verified live smith and kitchen accounting, collection and replacement protection')
finally:
    cmd('mineions stop')
