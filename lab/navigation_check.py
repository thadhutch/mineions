"""Run 'learn', restart the isolated lab, then run 'return' with NPC_Alder online."""
from gear_check import cmd
from pathlib import Path
import json
import sys
import time

queue=Path(__file__).resolve().parents[1]/'runtime/hill/plugins/Mineions/queue'

def request():
    before=set(queue.glob('*.ask'))
    msg=cmd('mineions alder Return to the remembered furnace')
    for _ in range(35):
        for path in set(queue.glob('*.ask'))-before:
            obs=json.loads(path.read_text())
            if obs['name']=='Alder' and not obs.get('autonomous'):
                targets=[s for s in obs['landmarks'] if s['kind']=='furnace' and s['y']==231]
                assert targets and targets[0].get('walkSteps')==48,obs['landmarks']
                return path,targets[0]['id']
        time.sleep(.1)
    raise AssertionError(msg)

cmd('mineions stop')
cmd('difficulty peaceful')
cmd('time set day')
if sys.argv[1]=='learn':
    cmd('fill -4 230 -4 52 230 4 stone')
    cmd('fill -4 231 -4 52 235 4 air')
    cmd('setblock -2 231 0 furnace')
    cmd('tp NPC_Alder 0.5 231 0.5')
    time.sleep(2)
    # Controlled samples along a verified corridor. Only the return is autonomous.
    for x in range(3,49,3):
        cmd(f'tp NPC_Alder {x}.5 231 0.5')
        time.sleep(.65)
    path,site=request()
    (queue.parent/'navigation-test-id').write_text(site)
    cmd('mineions stop')
    print('48 verified links. Restart the lab now.')
elif sys.argv[1]=='return':
    cmd('tp NPC_Alder 48.5 231 0.5')
    time.sleep(1)
    path,site=request()
    assert site==(queue.parent/'navigation-test-id').read_text()
    cmd('fill 41 231 0 41 233 0 stone')
    path.unlink()
    tmp=path.with_suffix('.tmp')
    tmp.write_text(json.dumps(dict(action='plan',goal='Return to furnace',say='',mode='replace',
                                   steps=[dict(action='visit',site=site)])))
    tmp.replace(path.with_suffix('.reply'))
    for _ in range(95):
        plan=cmd('mineions plan')
        if 'Reached furnace at world 0 231 0' in plan:break
        if 'blocked: visit' in plan:raise AssertionError(plan)
        time.sleep(.8)
    else:raise AssertionError(plan)
    cmd('mineions stop')
    print('Returned to the original furnace across restart and changed terrain')
else:raise ValueError('Specify learn or return')
