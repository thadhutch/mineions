"""Six independent sketch submissions, blind visual review and two developed designs."""
from pathlib import Path
import json, tempfile, sys, shutil
from concurrent.futures import ThreadPoolExecutor
from team import ask, render, HERE, ROOT, NAMES

directions=[
 ('Alder','Stepped hillside-inspired Tudor cottage, large glazed projecting upper oriel and small attached greenhouse.'),
 ('Willow','Orchard bakehouse wrapping a working courtyard. Arched shopfront, set-back illuminated sleeping wing.'),
 ('Alder','Woodland watchkeeper home with a squat corner tower, lean-to carpenter shop and low porch.'),
 ('Willow','Garden artist house with a tall northlight studio, a low bedroom and lantern pergola.'),
 ('Alder','Alpine inn with an offset cross gable, deep balcony, patterned railings and masonry hearth.'),
 ('Willow','Library home built around a garden tree, tall book window and roofed breezeway connecting two wings.')]
commission="""Design a memorable, intimate woodland home for two with the charm and proportion of the attached mockup. The owner dislikes blank upper walls and enormous empty roofs. Use dark beams against pale infill, warm visible windows on every inhabited level, legible entry, contrasting roof edges, human-scale garden and a carefully designed focal point. Reserve roughly half the plot or more for garden and breathing space. Aim at about 13-17 wide by 10-14 deep. Do not make one giant solid mass. No basement. South front +z. Leave (0,0,14) clear. Make it a real buildable shell with floors, hollow rooms, windows, doors, usable access, roof and composition. Ground floor y=0. Upper floor if any y=5 with an accessible stair or ladder opening. Include bounds:[minX,minZ,maxX,maxZ] of house only in metadata. Use actual wood, stone, plaster, glass_pane and lanterns. Approximate costs are fine. All resources supplied. Choose the design details yourself."""
def sketch(i):
    name,lens=directions[i]
    d=folder/str(i)
    d.mkdir(exist_ok=True)
    (d/'biome.txt').write_text('woodland')
    shutil.copy(folder/'reference.png',d/'reference.png')
    prompt=commission+'\nYour independent direction: '+lens+'\n'+(HERE/'brief.txt').read_text()+"""
This is the silhouette round. Override the furnishing request until the finalist round. Reserve rooms and explain intended interior details in a short plan metadata field. Build the complete exterior, major windows, a path and landscape. Efficient loops, aim under 2200 tokens. Return only the metadata line and a single fenced js block, no prose."""
    raw=ask(d,name,'original',prompt)
    src,report=render(d,'draft',name,raw)
    print('Sketch',i,report['count'],report['issues'][:3],flush=True)

if __name__=='__main__':
    folder=Path(sys.argv[1]) if len(sys.argv)>1 else Path(tempfile.mkdtemp(dir=ROOT/'runtime',prefix='salon-'))
    print(folder,flush=True)
    if not (folder/'reference.png').exists():
        shutil.copy(ROOT/'examples/biome-views/taiga.png',folder/'reference.png')
    with ThreadPoolExecutor(6) as pool:
        list(pool.map(sketch,range(6)))
