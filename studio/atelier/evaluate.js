import {spawnSync} from 'node:child_process'
import {readFileSync,writeFileSync} from 'node:fs'
import {PNG} from 'pngjs'
import mcData from 'minecraft-data'
import {renderer} from '../render.js'
import {join} from 'node:path'

const [dir,label='draft']=process.argv.slice(2)
const read=file=>readFileSync(join(dir,file),'utf8')
const save=(file,obj)=>writeFileSync(join(dir,file),JSON.stringify(obj))
const text=read(label+'.txt')
const meta=JSON.parse(text.match(/^\s*(\{[^\n]*\})\s*$/m)[1])
const code=text.match(/```(?:javascript|js)?\s*\n([\s\S]*?)```/i)[1]
const runner=readFileSync(new URL('plot.cjs',import.meta.url),'utf8')
const proc=spawnSync('docker',['run','--rm','-i','--network','none','--read-only','--user','65534:65534',
 '--cap-drop','ALL','--security-opt','no-new-privileges','--pids-limit','32','--memory','160m','--cpus','1',
 'node:22.24.0-bookworm-slim','timeout','6','node','-e',runner],{input:code,encoding:'utf8',maxBuffer:3e6,timeout:18000})
if(proc.status!==0){
  const message=proc.stderr.match(/Error: Outside plot: [^\n]+/)?.[0]
  if(message)save(label+'.report.json',{issues:[message]})
  throw Error(proc.stderr.slice(0,900)||String(proc.error))
}
const cells=JSON.parse(proc.stdout)
const mc=mcData('1.21.4'),map=new Map()
for(const b of cells){
 const k=[b.x,b.y,b.z].join()
 if(![b.x,b.y,b.z].every(Number.isInteger)||Math.abs(b.x)>14||Math.abs(b.z)>14||b.y< -3||b.y>19||
   map.has(k)||!mc.blocksByName[b.id]||typeof b.state!=='object'||!b.state)throw Error('Invalid cell '+JSON.stringify(b))
 map.set(k,b)
}
const blocks=cells.filter(c=>!c.natural)
if(!blocks.length||blocks.length>5200)throw Error('Invalid design size')
const get=(...xyz)=>map.get(xyz.join())
const issues=[],items={},slices=[]
for(const {x,y,z,id,state:s} of blocks){
 const warn=note=>issues.push([x,y,z,id,note])
 if(['lantern','lightning_rod','potted_poppy'].includes(id)){
   const support=get(x,y+(s.hanging?1:-1),z)
   if(!support||support.id==='lantern'||support.state.type===(s.hanging?'top':'bottom'))
     warn('check '+(s.hanging?'overhead':'underlying')+' support')
 }
 if(id.endsWith('_door')&&!get(x,y+(s.half==='upper'?-1:1),z)?.id.endsWith('_door'))warn('missing other half')
 if(id.endsWith('_bed')&&![[1,0],[-1,0],[0,1],[0,-1]].some(([a,b])=>get(x+a,y,z+b)?.id===id))warn('missing other half')
 if(![[0,1,0],[0,-1,0],[1,0,0],[-1,0,0],[0,0,1],[0,0,-1]].some(([a,b,c])=>get(x+a,y+b,z+c)))warn('isolated cell')
 for(const [name,value] of Object.entries(s)){
   const prop=mc.blocksByName[id].states.find(p=>p.name===name)
   if(!prop||prop.values&&!prop.values.includes(String(value)))warn('check '+name+'='+value)
 }
 if(s.half==='upper'||s.part==='head')continue
 items[id]=(items[id]??0)+1
}
for(const y of [1,2,3,5]){
 const rows=[]
 for(let z=-12;z<=12;z++){
  let row=''
  for(let x=-12;x<=12;x++){
    const b=get(x,y,z)
    row+=!b?'.':b.id.endsWith('_door')?'D':b.id==='glass_pane'?'w':b.id.endsWith('_stairs')?'s':b.id.endsWith('_bed')?'B':b.id==='lantern'?'*':'#'
  }
  rows.push(row)
 }
 slices.push({y,rows})
}
const report={count:blocks.length,issues:issues.slice(0,90),items,legend:'x,z from -12..12; .=air D=door w=pane s=stair B=bed *=lantern #=other',slices}
save(label+'.plot.json',{meta,cells,items})
save(label+'.report.json',report)
if(label==='draft')save('report.json',report)
console.log(meta,blocks.length,issues.slice(0,8))
for(const [name,pitch,angle,top,zoom] of [['front',.42,meta.angle,19,.95],['floor',1.25,0,3,.95],['back',.54,meta.angle+Math.PI,19,.94]]){
 let output
 const ctx={createImageData(w,h){return {width:w,height:h,data:new Uint8ClampedArray(w*h*4)}},putImageData(img){output=img}}
 const canvas={clientWidth:520,clientHeight:398,getContext:()=>ctx}
 globalThis.window={devicePixelRatio:1.6}
 const view=renderer(canvas)
 view.load(cells.filter(b=>b.y<=top));view.draw(angle,pitch,zoom)
 for(let i=0;i<output.data.length;i+=4)if(!output.data[i+3])output.data.set([237,238,219,255],i)
 writeFileSync(join(dir,(label==='draft'?'view':'final')+'-'+name+'.png'),PNG.sync.write({...output,data:Buffer.from(output.data)}))
}
