// Inspect Minecraft's pane arms as well as the blueprint positions.
import {readFileSync} from 'node:fs'
import assert from 'node:assert/strict'
import {paneConnects} from '../../studio/render.js'
const lab=process.argv[2]
assert(/^homes-[a-zA-Z0-9]{6}$/.test(lab))
const read=ext=>JSON.parse(readFileSync(new URL('../../runtime/'+lab+'/plugins/Workshop/Alder.'+ext,import.meta.url)))
const cells=read('json'),panes=cells.filter(b=>b.id==='glass_pane')
const plan=new Map(cells.map(b=>[[b.x,b.y,b.z].join(),b]))
const scan=new Map(read('scan').map(([x,y,z,s])=>[[x,y,z].join(),s]))
const missing=[],mismatch=[],isolated=[]
for(const {x,y,z} of panes){
 const pos=[x,y,z].join(),s=scan.get(pos)
 if(!s?.startsWith('minecraft:glass_pane[')){missing.push(pos);continue}
 let arms=0
 for(const [side,dx,dz] of [['north',0,-1],['south',0,1],['west',-1,0],['east',1,0]]){
   const neighbour=plan.get([x+dx,y,z+dz].join())
   const built=s.includes(side+'=true')
   arms+=Number(built)
   if(built!==paneConnects(neighbour,dx,dz))mismatch.push([pos,side,neighbour?.id,built])
 }
 if(!arms)isolated.push(pos)
}
console.log({total:panes.length,missing,isolated,mismatch})
if(missing.length||isolated.length||mismatch.length)process.exitCode=1
