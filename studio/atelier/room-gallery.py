"""Export the same camera positions used in the room competition."""
from pathlib import Path
import json,sys,base64
root=Path(sys.argv[1])
dest=Path(__file__).resolve().parents[2]/'examples'/'room-studies'
dest.mkdir(exist_ok=True,parents=True)
data=[]
for i in [2,4]:
    d=root/str(i)
    model=json.loads((d/'final.json').read_text())
    stage='round-'+str(model['summary']['round'])
    winning=json.loads((d/'winners.json').read_text())
    def shots(s):
        return ['data:image/png;base64,'+base64.b64encode((d/f'{s}-eye{j}.png').read_bytes()).decode() for j in range(4)]
    data.append(dict(name=model['meta']['name'],original=shots('base'),new=shots(stage),winners=winning,finisher=model['summary']['finisher']))
    (dest/('croft.json' if i==2 else 'inn.json')).write_text(json.dumps(model,separators=(',',':')))
html="""<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>Woodland interiors</title>
<style>
body{margin:0;background:#f9f6ed;color:#26392e;font:14px system-ui}main{max-width:1040px;margin:auto;padding:15px}header,nav,footer{display:flex;align-items:center;flex-wrap:wrap;gap:8px}header{justify-content:space-between;border-bottom:1px solid #adae97;padding-bottom:9px;letter-spacing:.1em;font:12px monospace}h2{font:26px Georgia;margin:15px 0 9px}button{background:#fffdf7;border:1px solid #bbbba8;border-radius:7px;padding:6px 10px;font:inherit;color:inherit;cursor:pointer}button[aria-pressed=true]{background:#224439;color:white}section{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin:10px 0}img{width:100%;border-radius:8px}footer{font-size:13px;color:#486453}article{border-bottom:1px solid #d4d2c8;padding-bottom:13px}span{display:block;margin-bottom:5px}
</style><main><header>ALDER &amp; WILLOW　/　ROOM STUDIES<small>Studio · Player height</small></header></main>
<script>
const houses=DATA
houses.forEach((h,j)=>{
 const a=document.createElement('article')
 a.innerHTML='<h2></h2><nav></nav><section><div><span>Before</span><img></div><div><span>After</span><img></div></section><footer></footer>'
 document.querySelector('main').append(a);a.querySelector('h2').textContent=h.name
 const names=j?['Common room','Kitchen','Bedroom','Reading nook']:['Hearth','Dining','Bedroom','Tower study']
 names.forEach((label,k)=>{
 const b=document.createElement('button');b.textContent=label;a.querySelector('nav').append(b)
 b.onclick=()=>{for(const t of a.querySelectorAll('button'))t.setAttribute('aria-pressed',t===b)
 const [before,after]=a.querySelectorAll('img');before.src=h.original[k];after.src=h.new[k]
 a.querySelector('footer').textContent=(k<2?'Ground floor':'Upper floor')+' by '+h.winners[k<2?'ground':'upper'].name+' · Final pass by '+h.finisher}
 })
 a.querySelectorAll('button')[j?2:0].click()
})
</script>"""
(dest/'index.html').write_text(html.replace('DATA',json.dumps(data).replace('<',r'\u003c')))
