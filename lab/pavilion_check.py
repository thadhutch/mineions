"""Exercise a fresh network-isolated Paper lab with no brain process or saved project."""
import json
from pathlib import Path
import subprocess
import sys
import time

root = Path(__file__).resolve().parents[1]
container = sys.argv[1]
def docker(*args):
    return subprocess.check_output(['docker', *args], text=True).strip()

info = json.loads(docker('inspect', container))[0]
folder = root/'runtime'/container.removeprefix('mineions-')
if (not container.startswith('mineions-pavilion-') or info['HostConfig']['NetworkMode'] != 'none'
        or not any(m['Destination']=='/data' and Path(m['Source'])==folder for m in info['Mounts'])
        or 'lab: true' not in (folder/'plugins/Mineions/config.yml').read_text()):
    sys.exit('Expected disposable pavilion lab')
queue = folder/'plugins/Mineions/queue'
example = json.loads((root/'examples'/('sunburst.json' if '--birch' in sys.argv else 'pavilion.json')).read_text())
design = example['steps'][0]
wood = design['wood']
stone = design['roof'].count('S')
planks = 25-stone
bill = {wood.upper()+'_LOG':8,wood.upper()+'_PLANKS':planks,'COBBLESTONE':stone}

def cmd(line):
    return docker('exec', container, 'rcon-cli', '--password', 'lab-only', line)

def order(name, reply):
    before = set(queue.glob('*.ask'))
    result = cmd(f'mineions {name} Build the pavilion')
    path, = set(queue.glob('*.ask'))-before or [None]
    assert path, result
    obs = json.loads(path.read_text())
    assert obs['name']==name and not obs['autonomous']
    path.unlink()
    temp = path.with_suffix('.tmp')
    temp.write_text(json.dumps(reply))
    temp.replace(path.with_suffix('.reply'))
    return obs.get('pavilion')

def wait_for(fragment):
    for _ in range(180):
        text = cmd('mineions plan')
        if fragment in text:
            return
        time.sleep(.25)
    raise AssertionError(text+' '+cmd('mineions status'))

def verify(site):
    checks=[]
    def check(x,y,z,material):
        for _ in range(site['turns']):
            x,z=-z,x
        checks.append(f"if block {site['x']+x} {site['y']+y} {site['z']+z} {material}")
    for x in (-1,1):
        check(x,0,-2,'cobblestone')
        for z in (-1,1):
            check(x,0,z,'cobblestone')
            for y in (1,2):
                check(x,y,z,wood+'_log')
    for z,row in enumerate(example['steps'][0]['roof'].split('/')):
        for x,code in enumerate(row):
            check(x-2,3,z-2,'cobblestone' if code=='S' else wood+'_planks')
    for z in range(-2,4):
        for y in range(2):
            check(0,y,z,'air')
    for i in range(0,len(checks),10):
        result=cmd('execute '+' '.join(checks[i:i+10]))
        assert 'passed' in result,result

saved='pavilion:' in (folder/'plugins/Mineions/config.yml').read_text()
if saved and '--recheck' not in sys.argv:
    sys.exit('Use a fresh lab or --recheck after restart')
cmd('mineions stop')
cmd('time set day')
cmd('difficulty peaceful')
cmd('weather clear')
cmd('forceload add -16 -16 16 16')
time.sleep(1)
if saved:
    cmd('fp spawn Alder minecraft:overworld 0.5 180 0.5')
    time.sleep(1)
    again=order('Alder',example)
    assert again['remaining']=={},again
    verify(again)
    wait_for('Verified pavilion')
    cmd('mineions stop')
    print('Restart verification passed')
    sys.exit(0)
cmd('fill -12 179 -12 12 188 12 air')
cmd('fill -12 179 -12 12 179 12 grass_block')
cmd('setblock 0 179 2 water')
for name,x in [('Alder',0),('Willow',3)]:
    cmd(f'fp spawn {name} minecraft:overworld {x}.5 180 0.5')
    time.sleep(.6)
    cmd(f'tp NPC_{name} {x}.5 180 0.5')
    cmd(f'clear NPC_{name}')
cmd('give NPC_Alder cobblestone 6')
assert order('Alder',example) is None
wait_for('Need supplies')
cmd('mineions stop')
# A foreign block must stop the build without consuming a log or clearing it.
survey=order('Alder',dict(action='report',say=''))
obstacle=f"{survey['x']} {survey['y']+3} {survey['z']}"
cmd(f'setblock {obstacle} gold_block')
order('Willow',example)
wait_for('Protected or changed block')
assert 'passed' in cmd(f'execute if block {obstacle} gold_block')
cmd('mineions stop')
cmd(f'setblock {obstacle} air')
cmd(f'give NPC_Willow {wood}_log 8')
cmd(f'give NPC_Alder cobblestone {stone}')
cmd(f'give NPC_Willow {wood}_planks {planks}')
site=order('Willow',example)
print(site,flush=True)
assert site['remaining']==bill
assert site['design']==example['steps'][0]
order('Alder',example)
wait_for('Verified pavilion')
cmd('mineions stop')
again=order('Alder',example)
assert again['remaining']=={} and again['total']==dict(bill,COBBLESTONE=stone+6)
wait_for('Verified pavilion')
cmd('mineions stop')
for name,material in [('Alder','cobblestone'),('Willow',wood+'_planks'),('Willow',wood+'_log')]:
    result=cmd(f'clear NPC_{name} {material} 0')
    assert 'No items' in result,result
verify(again)
assert 'passed' in cmd('execute if block 0 179 2 water')
print('Verified survey, interruption, shared stock, construction, recheck and conservation')
