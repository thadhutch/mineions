// Pack a checked competition trial with the floor and eye-level studio viewer.
import {readFileSync,writeFileSync} from 'node:fs'
import {walkMap} from '../../studio/atelier/walk.js'
import {checkRun} from './progress.mjs'
import {survivalPlan} from '../../studio/atelier/survival-plan.js'
import {inspectLodge} from './inspection.mjs'
import assert from 'node:assert/strict'
const lab=process.argv[2]
assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
const read=f=>readFileSync(new URL(f,import.meta.url),'utf8')
const data=f=>read('../../runtime/'+lab+'/plugins/Workshop/'+f)
const terminal=data('trial.log').trimEnd().match(/Alder (DONE|STALLED) jobs=0$/)?.[1]
assert(terminal)
const load=ext=>JSON.parse(data('Alder.'+ext))
const source=data('studio.html')
const competition=source.match(/const \{designs,jury\}=(.*)\n/)
const blueprint=competition?JSON.parse(competition[1]).designs[3]:JSON.parse(source.match(/const artists=(.*)\n/)[1])[0].review
const singleFloor=!competition
const plan=load('json'),missing=load('missing'),ledger=load('ledger')
if(singleFloor){
 const biome=data('biome.txt').trim()
 assert.equal(JSON.parse(read('../../runtime/'+lab+'/target.json')).biome,biome)
 const planned=[]
 for(const row of blueprint.rows){
   if(row[2]&&biome==='desert'&&row[0]==='grass_block')row[0]='sand'
   const [id,state,natural,xyz]=row
   for(let i=0;i<xyz.length;i+=3)planned.push({id,state,natural,x:xyz[i],y:xyz[i+1],z:xyz[i+2]})
 }
 const {levels,access}=walkMap(planned)
 blueprint.walk={levels,access}
 blueprint.count=plan.length
 const xs=plan.map(b=>b.x),zs=plan.map(b=>b.z)
 Object.assign(blueprint.meta,{biome,survivalChanges:[],plan:blueprint.meta.idea,
    bounds:[Math.min(...xs),Math.min(...zs),Math.max(...xs),Math.max(...zs)]})
}
const key=(x,y,z)=>[x,y,z].join()
const sites=new Set(plan.map(b=>key(b.x,b.y,b.z)))
const gaps=new Set(missing.map(p=>key(...p)))
const groups=new Map(),cells=[],extras=[]
for(const [x,y,z,block] of load('scan')){
 const id=block.slice(10).split('[')[0]
 const state=Object.fromEntries([...block.matchAll(/(\w+)=([\w-]+)/g)].map(([,k,v])=>[k,v==='true'?true:v==='false'?false:v]))
 const natural=!sites.has(key(x,y,z))&&y<=(z<=-12?0:-1)
 if(!natural&&!sites.has(key(x,y,z)))extras.push([x,y,z,id])
 if(Math.abs(x)>14||Math.abs(z)>14)continue
 cells.push({x,y,z,id,state,natural})
 const tag=JSON.stringify([id,state,natural])
 if(!groups.has(tag))groups.set(tag,[id,state,natural,[]])
 groups.get(tag)[3].push(x,y,z)
}
const occupied=new Set(cells.map(b=>key(b.x,b.y,b.z)))
const holes=JSON.parse(data('excavate.json'))
const blocked=holes.filter(p=>occupied.has(key(...p)))
const zone=list=>[list.filter(b=>!gaps.has(key(b.x,b.y,b.z))).length,list.length].join('/')
const inspection=inspectLodge({plan,cells,missing,temporary:ledger.temporary,blocked,extras,singleFloor})
const {access,levels,restored}=inspection
const complete=terminal==='DONE'&&inspection.complete
// Keep strict scoring against the original. Compare a separate, proposed
// Survival blueprint against every cell of the same scan.
const proposal=survivalPlan(plan)
const seen=new Map(cells.map(b=>[key(b.x,b.y,b.z),b]))
const differences=proposal.plan.filter(b=>{
 const actual=seen.get(key(b.x,b.y,b.z))
 return actual?.id!==b.id||Object.entries(b.state).some(([k,v])=>k!=='lit'&&String(actual.state[k])!==String(v))
})
const corrected=inspectLodge({plan:proposal.plan,cells,missing:differences,temporary:ledger.temporary,blocked,extras,singleFloor})
writeFileSync(new URL('../../runtime/'+lab+'/survival-plan.json',import.meta.url),JSON.stringify(proposal,null,2))
console.log('Proposed changes',proposal.changes,'remaining mismatches',differences.length,'passes inspection',corrected.complete)
writeFileSync(new URL('../../runtime/'+lab+'/inspection.json',import.meta.url),JSON.stringify({
 ...inspection,terminal,complete,proposed:{changes:proposal.changes,complete:corrected.complete,differences},missing,temporary:ledger.temporary,blocked,extras
},null,2))
const floor=zone(plan.filter(b=>b.y>=5&&b.y<=8&&b.x>-9&&b.x<5&&b.z>-5&&b.z<4))
let series
if(blueprint.meta.survivalChanges){
 const target=JSON.parse(read('../../runtime/'+lab+'/target.json'))
 assert.deepEqual(target.changes,blueprint.meta.survivalChanges)
 series=checkRun({log:data('trial.log').trim().split('\n'),history:data('progress.jsonl').trim().split('\n').map(row=>JSON.parse(row)),
   target,plan,diff:JSON.parse(data('diff.json')),missing})
 console.log('Verified',series.length,'live comparisons, single run from prepared terrain')
}
const trial={
 series,
 gaps:[
   ...missing.map(([x,y,z,id,block])=>[x,y,z,id,block.split('[')[0].slice(10)]),
   ...extras.map(([x,y,z,id])=>[x,y,z,'air',id]),
   ...blocked.map(([x,y,z])=>[x,y,z,'air',cells.find(b=>b.x===x&&b.y===y&&b.z===z).id])
 ],
 score:(plan.length-missing.length).toLocaleString()+' / '+plan.length.toLocaleString()+' matched',
 summary:(complete?'Complete':'Incomplete')+' · Estimated access '+access.filter(a=>a.reachable).length+'/'+access.length+' · Upper stairs and slabs '+zone(load('roof'))+(singleFloor?'':' · Upstairs interior '+floor+' · Excavated '+(holes.length-blocked.length)+'/'+holes.length)+' · Temporary supports '+ledger.temporary.length,
 notes:(series?'Survival target fixed before construction. '+series.length+' comparisons recorded.\n'+blueprint.meta.survivalChanges.map(c=>[c.x,c.y,c.z].join(', ')+'   '+c.from+' → '+c.to+' beneath '+c.above).join('\n')+'\n\n':'')+(proposal.changes.length?'Original blueprint retained for scoring. Proposed Survival plan · '+(proposal.plan.length-differences.length)+' / '+proposal.plan.length+' matched.\n'+proposal.changes.map(c=>[c.x,c.y,c.z].join(', ')+'   '+c.from+' → '+c.to+' beneath '+c.above).join('\n')+'\n\n':'')+Object.entries(ledger.placed).map(([name,n])=>name+' · '+n+' placements including repairs').join('\n')+
 '\nExtra above-ground blocks · '+extras.length+'\n\nUnmatched positions (x, y, z in the studio)\n'+missing.map(([x,y,z,id,b])=>[x,y,z].join(', ')+'   '+id+' → '+b.split('[')[0].slice(10)).join('\n')
}
console.log({complete,restored:restored.length},trial.score,trial.summary,{extras,blocked,levels,unreachable:access.filter(a=>!a.reachable),stations:access.length})
const designs=[blueprint,{meta:blueprint.meta,count:plan.length-missing.length,rows:[...groups.values()],walk:{access,levels},trial}]
const code=['../render.js','walk.js','eye.js'].map(f=>read('../../studio/atelier/'+f).replace(/^export /gm,'')).join('\n')
const html=read('../../studio/atelier/showcase.html').replace('/* ENGINE */',()=>code)
 .replace('/* MODELS */',()=>JSON.stringify({designs}).replaceAll('<','\\u003c'))
writeFileSync(new URL('../../runtime/'+lab+'/trial.html',import.meta.url),html)
// An exhausted work queue can still leave a partial build. CI can require
// strict completion while retaining the report and viewer for diagnosis.
if(process.argv.includes('--require-complete')&&!complete)process.exitCode=1
