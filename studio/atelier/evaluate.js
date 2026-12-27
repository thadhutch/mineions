import {windowReview} from './windows.js'
import {survivalPlan} from './survival-plan.js'
import {fitModel} from './model-fit.js'
import {walkMap} from './walk.js'
import {spawnSync} from 'node:child_process'
import {existsSync,readFileSync,writeFileSync} from 'node:fs'
import {access,roomAccess} from './access.js'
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
const study=existsSync(join(dir,'biome.txt'))?read('biome.txt').trim():null
if(study==='desert')for(const b of cells)if(b.natural&&b.id==='grass_block')b.id='sand'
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
for(const {x,y,z,from} of survivalPlan(cells).changes)
  issues.push([x,y,z,from,'covered path reverts to dirt under stairs'])
for(const {x,y,z,id,state:s} of blocks){
 const warn=note=>issues.push([x,y,z,id,note])
 if(['lantern','lightning_rod','potted_poppy'].includes(id)){
   const support=get(x,y+(s.hanging?1:-1),z)
   if(!support||support.id==='lantern'||support.state.type===(s.hanging?'top':'bottom')||
      (id==='lantern'&&['chest','trapped_chest','ender_chest'].includes(support.id)))
     warn('check '+(s.hanging?'overhead':'underlying')+' support')
 }
 if(id==='chest'){
   const above=get(x,y+1,z)
   const type=above&&mc.blocksByName[above.id]
   if(type?.boundingBox==='block'&&!type.transparent)warn('solid block above chest prevents opening')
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
if(study&&label.startsWith('round-')){
 const {access:fixtures}=walkMap(cells)
 for(const {x,y,z,id,reachable} of fixtures)if(!reachable)issues.push([x,y,z,id,'no adjacent walking route from 0,0,14'])
 for(const id of ['crafting_table','chest','furnace'])if(!items[id])issues.push([id,'missing requested station'])
 if(blocks.filter(b=>b.id.endsWith('_bed')&&b.state.part==='foot').length<2)issues.push(['two accessible beds needed'])
 for(const b of blocks)if(b.id.endsWith('_bed')){
   const [dx,dz]=({north:[0,-1],south:[0,1],east:[1,0],west:[-1,0]})[b.state.facing]??[0,0]
   const dir=b.state.part==='foot'?1:-1
   const mate=get(b.x+dx*dir,b.y,b.z+dz*dir)
   if(mate?.id!==b.id||mate.state.part===b.state.part||mate.state.facing!==b.state.facing)
     issues.push([b.x,b.y,b.z,b.id,'check bed direction and paired halves'])
 }
}
const windows=windowReview(cells)
issues.push(...windows.issues)
const report={windows,count:blocks.length,issues:issues.slice(0,90),items,legend:'x,z from -12..12; .=air D=door w=pane s=stair B=bed *=lantern #=other',slices}
if(meta.bounds){
  const {access,levels}=walkMap(cells)
  report.walk={levels,access,note:'Walkable cells at cellar, ground, upper from south plot edge. Open doors, ladders, full-block steps. Approximation only. Inspect failures.'}
}
if(label.startsWith('round-')||label==='intermediate')report.access=access(cells)
if(existsSync(join(dir,'room.json'))){
  report.room=roomAccess(cells,JSON.parse(read('room.json')))
  report.room.note='Level indoor walk from south door. WithoutStandingRoom means no adjacent clear side, diagonal use may still work.'
}
save(label+'.plot.json',{meta,cells,items})
save(label+'.report.json',report)
if(label==='draft')save('report.json',report)
console.log(meta,blocks.length,issues.slice(0,8))
const views=[['front',.42,meta.angle,19,.95],['floor',1.25,0,3,.95],['back',.54,meta.angle+Math.PI,19,.94]]
if(study)views.push(['street',.055,0,19,1])
if(meta.bounds||study==='woodland')views.push(['upper',1.26,0,8,1],['cellar',1.38,0,-1,1])
for(const [name,pitch,angle,top,zoom] of views){
 let output
 const ctx={createImageData(w,h){return {width:w,height:h,data:new Uint8ClampedArray(w*h*4)}},putImageData(img){output=img}}
 const canvas={clientWidth:520,clientHeight:398,getContext:()=>ctx}
 globalThis.window={devicePixelRatio:1.6}
 const view=renderer(canvas)
 if(study&&['front','back','street'].includes(name)){
   const fit=fitModel(cells,angle,pitch,canvas)
   view.load(cells);view.draw(angle,pitch,fit.zoom,false,false,fit.focus)
 }else if(name==='floor'&&existsSync(join(dir,'room.json'))){
   const room=JSON.parse(read('room.json')),interior=view.cutaway(room)
   view.load(cells.filter(b=>b.y<=room[4]+4&&interior.visible(b)))
   view.draw(-.46,.74,interior.zoom,false,false,interior.center)
 }else if(Array.isArray(meta.bounds)&&meta.bounds.length===4&&['floor','upper','cellar'].includes(name)){
   const [x,z,X,Z]=meta.bounds
   const low=name==='upper'?5:name==='floor'?0:-3
   view.load(cells.filter(b=>b.y>=low&&b.y<=top&&b.x>=x&&b.x<=X&&b.z>=z&&b.z<=Z))
   view.draw(angle,pitch,Math.min(31/(X-x+1),23/(Z-z+1)),false,false,[(x+X+1)/2,low+1,(z+Z+1)/2])
 }else{
   view.load(cells.filter(b=>b.y<=top));view.draw(angle,pitch,zoom)
 }
 for(let i=0;i<output.data.length;i+=4)if(!output.data[i+3])output.data.set([237,238,219,255],i)
 writeFileSync(join(dir,(label==='draft'?'view':'final')+'-'+name+'.png'),PNG.sync.write({...output,data:Buffer.from(output.data)}))
}
