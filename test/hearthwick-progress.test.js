import test from 'node:test'
import assert from 'node:assert/strict'
import {checkRun} from '../lab/homes/progress.mjs'
const plan=[{id:'stone',x:0,y:0,z:0,state:{}}]
const start={tick:400,total:1,stage:'FRAME',matched:0,counts:{missing:1},assignments:{Alder:'0,0,0',Willow:'1,0,0'},supports:[],blocked:[]}
const end={...start,tick:520,stage:'DONE',matched:1,counts:{},assignments:{Alder:'-',Willow:'-'}}
const trial={
 log:['5 Alder EXCAVATE matched=0/1 temp=0 actions={}','520 Alder DONE jobs=0'],
 history:[start,end],plan,target:{plan},diff:{...end,differences:[]},missing:[]
}
test('live comparison verifies both builders, whole-project counts and a single continuous run',()=>{
 assert.equal(checkRun(trial).length,2)
 for(const change of [
   {log:[...trial.log,'530 Alder PATCH resumed_inspection']},
   {history:[start,{...end,tick:900}]},
   {history:[{...start,total:4},end]},
   {target:{plan:[]}},
   {missing:[[0,0,0,'stone','minecraft:air']]},
   {history:[{...start,assignments:end.assignments},end]}
 ])assert.throws(()=>checkRun({...trial,...change}))
})

test('a stalled run retains its evidence without reporting DONE',()=>{
 const stalled={...end,stage:'STALLED',supports:['5,8,7']}
 const record={...trial,log:[trial.log[0],'520 Alder STALLED jobs=0'],
   history:[start,stalled],diff:{...stalled,differences:[]}}
 assert.deepEqual(checkRun(record).at(-1).slice(0,4),[520,'STALLED',1,1])
 assert.throws(()=>checkRun({...record,log:trial.log}))
 assert.throws(()=>checkRun({...record,log:[...record.log,trial.log[1]]}))
 assert.throws(()=>checkRun({...record,log:[trial.log[0],'530 Alder STALLED jobs=0']}))
})

test('only planned untouched grass at the prepared surface may match at startup',()=>{
 const grass=[{id:'grass_block',x:1,z:2,y:-1,state:{}}]
 const record={...trial,plan:grass,target:{plan:grass,biome:'taiga'},
   log:['5 Alder EXCAVATE matched=1/1 temp=0 actions={}',trial.log[1]]}
 assert.equal(checkRun(record).length,2)
 for(const b of [{y:1},{id:'spruce_planks'},{state:{snowy:true}}]){
   const changed=[{...grass[0],...b}]
   assert.throws(()=>checkRun({...record,plan:changed,target:{plan:changed,biome:'taiga'}}))
 }
 assert.throws(()=>checkRun({...record,target:{plan:grass,biome:'desert'}}))
})
