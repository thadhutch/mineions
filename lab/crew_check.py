"""Run only on a fresh disposable hill lab with no prior home or plots."""
from gear_check import cmd
from pathlib import Path
import re, time,sys,json
root=Path(__file__).resolve().parents[1]
queue=root/'runtime/hill/plugins/Mineions/queue'

def wait_job(n,job,limit=75):
    deadline=time.time()+limit
    while time.time()<deadline:
        stat=cmd('mineions status')
        if not re.search(n+r' .*food=\d+ '+job+r' ',stat):return
        time.sleep(.45)
    raise AssertionError(stat)

def order(n,task):
    result=cmd('mineions task '+n+' '+task)
    assert 'starting' in result,result
    wait_job(n,task.split()[0])

def count(n,m,k):
    result=cmd(f'clear NPC_{n} {m} 0')
    assert f'Found {k} matching' in result or k==0 and 'No items' in result,result

def init():
    cmd('mineions stop')
    cmd('mineions quiet')
    cmd('time set day')
    cmd('weather clear')
    cmd('forceload add -24 -24 24 24')
    time.sleep(1)
    cmd('fill -24 178 -24 24 189 24 air')
    cmd('fill -24 179 -24 24 179 24 grass_block')
    cmd('setblock -7 179 5 water')
    for n,x in [('Alder',0),('Willow',9)]:
        cmd(f'tp NPC_{n} {x}.5 180 0.5')
        cmd(f'clear NPC_{n}')
    cmd('tick rate 65')
    time.sleep(1)
    cmd('give NPC_Willow cobblestone 10')
    order('Willow','share cobblestone 4')
    count('Alder','cobblestone',4)
    count('Willow','cobblestone',6)
    print('Rendezvous, transfer and resumption OK',flush=True)
    cmd('tp NPC_Willow 9.5 180 0.5')
    cmd('give NPC_Alder cobblestone 40')
    order('Alder','build')
    count('Alder','cobblestone',6)
    print('Shelter used 38 cobblestone',flush=True)
    cmd('give NPC_Willow oak_planks 28')
    cmd('give NPC_Willow cobblestone 32')
    order('Willow','store')
    count('Willow','cobblestone',24)
    order('Alder','store')
    count('Alder','cobblestone',20)
    print('Shared pantry and inventory conservation OK',flush=True)
    cmd('give NPC_Willow wheat_seeds 12')
    order('Willow','farm')
    print(cmd('mineions status'))
    result=cmd('clone -16 180 -16 16 180 16 -16 200 -16 filtered wheat')
    assert 'cloned 8 block' in result,result
    print('Eight planted plots verified')
    order('Alder','explore')

if __name__=='__main__':init()
