"""Night work and sunrise resumption in a disposable, network-isolated hill lab."""
from gear_check import cmd
from pathlib import Path
import json
import time

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'
dashboard=queue.parent/'dashboard.json'


def wait_for(check,seconds=10):
    deadline=time.monotonic()+seconds
    while time.monotonic()<deadline:
        bot=json.loads(dashboard.read_text())['bots']['Willow']
        if check(bot):return bot
        time.sleep(.2)
    raise AssertionError((bot.get('progress'),bot.get('nightShift'),cmd('mineions plan')))


def observation(before,auto):
    for _ in range(60):
        for path in set(queue.glob('*.ask'))-before:
            try:obs=json.loads(path.read_text())
            except FileNotFoundError:continue
            if obs['name']=='Willow' and obs['autonomous']==auto and not obs.get('social'):
                return path,obs
        time.sleep(.1)
    raise AssertionError(('Missing request',auto,cmd('mineions plan')))


def reply(path,mode,steps):
    path.unlink()
    temp=path.with_suffix('.tmp')
    temp.write_text(json.dumps(dict(action='plan',mode=mode,goal='Walk the platform',say='',steps=steps)))
    temp.replace(path.with_suffix('.reply'))


def pos(bot):
    return [bot['pos'][k] for k in ('x','y','z')]


if __name__=='__main__':
    for command in ['mineions stop','mineions quiet','difficulty peaceful','time set night',
                    'fill -9 274 -9 9 274 9 stone','fill -9 275 -9 9 281 9 air',
                    'tp NPC_Willow 0.5 275 0.5','clear NPC_Willow']:
        cmd(command)
    try:
        for item in ['oak_planks 2','furnace','raw_iron','coal']:
            cmd('give NPC_Willow '+item)
        time.sleep(.8)
        before=set(queue.glob('*.ask'))
        cmd('mineions willow Cross the platform')
        path,_=observation(before,False)
        daytime=[dict(action='walk_to',position=[5,275,0]),dict(action='inspect_inventory')]
        reply(path,'replace',daytime)
        path,obs=observation(before,True)
        planner=obs['planner']
        shift=planner['nightShift']
        assert planner['steps']==daytime and planner['canPlan'] and shift['pausedAction']=='walk_to',planner
        assert obs['nightRisk']['level']=='restrict' and 'craft' in shift['allowed'],shift
        assert ('walk_to' in shift['allowed'])==bool(obs['nightRisk']['escapeOptions']),shift
        reply(path,'insert',[dict(action='craft',recipe='stick'),dict(action='smelt',item='RAW_IRON',count=1),
                             dict(action='inspect_inventory')])
        bot=wait_for(lambda b:b.get('stations',{}).get('smith',{}).get('state')=='working')
        assert pos(bot)==[0,275,0] and bot['steps']==daytime and bot['nightShift']['running'],bot
        assert bot['inventory'].get('STICK')==4 and not bot['inventory'].get('RAW_IRON'),bot
        bot=wait_for(lambda b:b['inventory'].get('IRON_INGOT')==1 and not b['nightShift']['running'],18)
        assert pos(bot)==[0,275,0] and bot['steps']==daytime and not bot['inventory'].get('COAL'),bot
        assert 'inspect_inventory' in bot['nightShift']['lastResult'],bot
        cmd('time set day')
        bot=wait_for(lambda b:'nightShift' not in b and pos(b)==[5,275,0] and not b['steps'],15)
        assert bot['inventory'].get('IRON_INGOT')==1 and bot['inventory'].get('STICK')==4,bot
        print('Verified autonomous night craft and smelt, preserved walking goal and daylight resumption')
    finally:
        cmd('mineions stop')
        cmd('time set day')
