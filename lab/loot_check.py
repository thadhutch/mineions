"""Check multi-item recovery while guarding in the isolated hillside sandbox."""
from hunt_check import arena, cmd, state
import time


def drops(mob, first, second, x=5):
    # Force both equipment drops so the test doesn't depend on random loot rolls.
    equipment = ('equipment:{mainhand:{id:"minecraft:%s",count:1},'
                 'offhand:{id:"minecraft:%s",count:1}},'
                 'drop_chances:{mainhand:1.0f,offhand:1.0f}' % (first, second))
    print(cmd(f'summon {mob} {x}.5 270 0.5 {{NoAI:1b,Tags:["loot_test"],{equipment}}}'))
    print(cmd('damage @e[tag=loot_test,limit=1] 100 minecraft:player_attack by NPC_Alder'))


def expect(*items):
    for _ in range(45):
        time.sleep(.25)
        bot=state()
        if all(bot['inventory'].get(k,0)>0 for k in items):
            print('Retrieved',bot['inventory'],bot['pos'])
            return
    raise AssertionError((bot['inventory'],bot['pos'],cmd('data get entity @e[type=item,limit=1] Item')))


if __name__=='__main__':
    try:
        arena()
        cmd('summon item 5.5 270 0.5 {Item:{id:"minecraft:ender_pearl",count:1}}')
        time.sleep(.6)
        drops('skeleton','bone','arrow')
        expect('BONE','ARROW')
        time.sleep(1)
        assert 'ENDER_PEARL' not in state()['inventory']
        drops('zombie','rotten_flesh','spider_eye',0)
        expect('ROTTEN_FLESH','SPIDER_EYE')
        arena()
        cmd('give NPC_Alder dirt 2112')
        drops('zombie','rotten_flesh','bone')
        expect('BONE')
        time.sleep(1)
        assert 'ROTTEN_FLESH' not in state()['inventory']
        print('Kept the last slots for useful loot')
    finally:
        cmd('mineions stop')
        cmd('difficulty peaceful')
