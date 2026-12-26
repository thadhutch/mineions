"""Exercise armored night travel and exposed dusk shelter in the offline hill lab."""
from night_check import cmd, time, queue, observation, reply, pos, wait_for


def platform(armed):
    for command in ['mineions stop','mineions quiet','difficulty peaceful',
                    'time set night' if armed else 'time set 11050',
                    'fill -9 284 -9 9 284 9 stone','fill -9 285 -9 9 291 9 air',
                    'tp NPC_Willow 0.5 285 0.5','clear NPC_Willow']:
        cmd(command)
    if armed:
        for slot,item in [('head','helmet'),('chest','chestplate'),('legs','leggings'),('feet','boots')]:
            cmd(f'item replace entity NPC_Willow armor.{slot} with iron_{item}')
        cmd('item replace entity NPC_Willow weapon.offhand with shield')
        cmd('give NPC_Willow stone_sword')
        cmd('give NPC_Willow bread 3')
    else:
        cmd('give NPC_Willow stone_pickaxe')
        cmd('give NPC_Willow cobblestone 20')
    time.sleep(1)
    before=set(queue.glob('*.ask'))
    cmd('mineions willow Cross this platform')
    path,obs=observation(before,False)
    assert obs['nightRisk']['level']==('travel' if armed else 'preparing'),obs['nightRisk']
    reply(path,'replace',[dict(action='walk_to',position=[5,285,0]),dict(action='inspect_inventory')])


try:
    platform(True)
    wait_for(lambda b:'nightShift' not in b and pos(b)==[5,285,0] and not b['steps'],15)
    print('Equipped traveler crossed the platform at night',flush=True)
    platform(False)
    bot=wait_for(lambda b:'Emergency shelter enclosed' in b.get('nightShift',{}).get('lastResult',''),30)
    assert bot['inventory']['COBBLESTONE']<20 and bot['steps'][0]['action']=='walk_to',bot
    cmd('time set day')
    wait_for(lambda b:'nightShift' not in b and pos(b)==[5,285,0] and not b['steps'],20)
    print('Unarmored traveler sheltered at dusk, opened a tracked exit at dawn and resumed the original plan')
finally:
    cmd('mineions stop')
    cmd('time set day')
