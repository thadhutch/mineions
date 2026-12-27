// Freeze the Survival model in a new lab before the world is generated.
import {readFileSync,writeFileSync,existsSync} from 'node:fs'
import assert from 'node:assert/strict'
import {survivalPlan} from '../../studio/atelier/survival-plan.js'
const lab=process.argv[2]
assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
const dir=new URL('../../runtime/'+lab+'/',import.meta.url)
assert(existsSync(new URL('workshop.lab',dir))&&!existsSync(new URL('world',dir)))
const source=readFileSync(new URL('../../examples/woodland-studio.html',import.meta.url),'utf8')
const raw=source.match(/const \{designs,jury\}=(.*)\n/)[1]
const gallery=JSON.parse(raw)
const model=gallery.designs[3]
const blocks=[]
for(const [id,state,natural,xyz] of model.rows){
 if(natural)continue
 for(let i=0;i<xyz.length;i+=3)blocks.push({x:xyz[i],y:xyz[i+1],z:xyz[i+2],id,state})
}
const {plan,changes}=survivalPlan(blocks)
assert.equal(plan.length,model.count)
model.rows=[...model.rows.filter(row=>row[2]),...plan.map(({id,state,x,y,z})=>[id,state,false,[x,y,z]])]
model.meta.survivalChanges=changes
writeFileSync(new URL('target.html',dir),source.replace(raw,()=>JSON.stringify(gallery).replaceAll('<','\\u003c')),{flag:'wx'})
writeFileSync(new URL('target.json',dir),JSON.stringify({plan,changes}),{flag:'wx'})
console.log(model.meta.name, plan.length, changes)
