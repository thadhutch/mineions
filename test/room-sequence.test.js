import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {walkMap} from '../studio/atelier/walk.js'
import {windowReview} from '../studio/atelier/windows.js'

const read=(d,id)=>JSON.parse(readFileSync(new URL('../examples/'+d+'/'+id+'.json',import.meta.url)))
const index=m=>new Map(m.cells.map(b=>[[b.x,b.y,b.z].join(),b]))
for(const id of ['croft','inn']){
 test(id+' preserves the original materials, geometry, windows and fixture access',()=>{
   const original=read('room-studies',id),trial=read('room-sequence',id)
   const a=index(original),b=index(trial)
   assert.equal(a.size,b.size)
   assert.deepEqual(trial.items,original.items)
   const edits={}
   for(const [p,c] of a){
     const next=b.get(p)
     assert.equal(c.id,next.id,p)
     if(JSON.stringify(c.state)!==JSON.stringify(next.state))edits[p]=next.state
   }
   assert.deepEqual(edits,id==='croft'?{'2,7,-4':{hanging:true},'2,8,-4':{type:'bottom'}}:{})
   assert.deepEqual(windowReview(trial.cells),{issues:[],views:[]})
   assert.deepEqual(walkMap(trial.cells).access,walkMap(original.cells).access)
 })
}
