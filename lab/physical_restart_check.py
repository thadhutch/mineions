"""Restart the isolated hill lab between 'start' and 'verify'."""
from physical_check import prep,ask,cmd,step,check
import sys
import json
import time

if sys.argv[1]=='start':
    prep(-60)
    path,_=ask()
    path.unlink()
    tmp=path.with_suffix('.tmp')
    steps=[step('drop_item',item='DIRT',count=2),step('walk_to',position=[-55,241,0]),
           step('place_block',position=[-54,241,1],material='DIRT')]
    tmp.write_text(json.dumps(dict(action='plan',goal='Test interrupt',mode='replace',steps=steps,say='')))
    tmp.replace(path.with_suffix('.reply'))
    for _ in range(16):
        time.sleep(.14)
        if 'Dropped 2 DIRT' in cmd('mineions plan'):break
    else:raise AssertionError('Expected a single drop')
    print('Interrupt now')
elif sys.argv[1]=='verify':
    status=cmd('mineions plan')
    assert 'walk_to' not in status and 'place_block' not in status,status
    inventory=cmd('clear NPC_Alder dirt 0')
    assert 'Found 22 ' in inventory,inventory
    check('air',-54,241,1)
    cmd('mineions stop')
    print('Interrupted batch cleared without another drop or placement')
