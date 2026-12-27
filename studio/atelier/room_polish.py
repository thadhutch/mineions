"""Final player-view critique, retaining the team's floor-level selection."""
from rooms import *
def polish(d,i):
    name='Willow' if i==4 else 'Alder'
    original=read(d,'round-0.plot')
    source=(d/'round-0.txt').read_text()
    feedback=read(d,'winners')
    theme=("Warm watchkeeper lodge. Make the fireplace the focal point, use an intentional cohesive rug, improve visual depth around the hearth and bookcase. Remove both multi-candle clusters as our Survival controller cannot light them. Avoid blocking the close camera with lanterns or low beams. Keep Willow's upper room strengths." if i==2 else "The tavern needs more work. Both floors tied and the ground only scored 9/20. Work on your partner's selected teal room. Remove the floating cyan headboard cubes and low distracting beams. Design elegant, coherent runners, deliberate wooden detailing, calm bedside lighting and a cozy library. Add real detail to the bedroom's bare side walls without crowding the bed or interrupting windows. Use the views.")
    issues=[]
    for n in range(3):
        prev='round-'+str(n)
        prompt="""You are the finishing interior designer. Use the selected room designs and feedback from both agents to make a final improvement for the owner before Survival. Images show ground, ground, upstairs, upstairs. Critiques refer to BOTH candidates; act only on feedback relevant to this selection. """+theme+""" Keep the shell, windows, doors, stairways, all existing workstations, beds, storage, and access intact. Inside rooms only y1..4 and 6..8, no new candles, wiring or entities. No blocks touching windows. Preserve open views. Support all details. No more than 35 changed positions. Reply only JSON object with revision and append (JS string using put(x,y,z,id,state={}),clear(x,y,z),get(x,y,z),fill(x1,y1,z1,x2,y2,z2,id,state={}) after the existing source). Under 1100 tokens.\n"""+json.dumps(feedback)+'\n'+source
        if n:prompt='Only fix these outstanding issues, no more restyling. '+json.dumps(issues)+'\n'+prompt
        source=combine(source,turn(d,name,'polish-'+str(n),prompt,photos(d,prev)))
        stage='round-'+str(n+1)
        source,r=render(d,stage,name,source)
        view(d,stage,i)
        def indexed(m):return {(b['x'],b['y'],b['z']):b for b in m['cells']}
        m=read(d,stage+'.plot')
        old,a=indexed(original),indexed(m)
        issues=r['issues']+r['windows']['views']
        for pos in old.keys()|a.keys():
            x,y,z=pos
            b=old.get(pos,{});new=a.get(pos,{})
            if b!=new and (y not in [1,2,3,4,6,7,8] or b.get('id','').endswith(('_pane','_door','_bed','chest','crafting_table','furnace','smoker'))):issues.append(['restore',pos,b])
            if new.get('id')=='candle':issues.append(['remove candle',pos])
            if new.get('id','').endswith('_carpet') and not a.get((x,y-1,z)):issues.append(['unsupported carpet',pos])
        print(i,stage,r['count'],issues[:5],flush=True)
        if not issues:
            m['summary']=read(d,'final')['summary']
            m['summary'].update(round=n+1,finisher=name)
            (d/'final.json').write_text(json.dumps(m))
            return
    raise RuntimeError(issues)
if __name__=='__main__':
    with ThreadPoolExecutor(2) as pool:list(pool.map(lambda i:polish(Path(sys.argv[1])/str(i),i),(2,4)))
