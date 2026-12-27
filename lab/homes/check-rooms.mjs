// Compare the selected interiors with the repaired originals before any world is created.
import {readFileSync} from 'node:fs'
import assert from 'node:assert/strict'
import {walkMap} from '../../studio/atelier/walk.js'
import {windowReview} from '../../studio/atelier/windows.js'
const read=f=>JSON.parse(readFileSync(new URL('../../examples/'+f+'.json',import.meta.url)))
const key=b=>[b.x,b.y,b.z].join()
for(const [before,after] of [['alder','croft'],['willow','inn']]){
 const base=read('window-trial/'+before),final=read('room-studies/'+after)
 assert(final.summary.finisher)
 const index=new Map(final.cells.map(b=>[key(b),b]))
 const glass=cells=>cells.filter(b=>b.id.endsWith('_pane')).map(key).sort()
 assert.deepEqual(glass(base.cells),glass(final.cells))
 const fixtures=walkMap(final.cells).access
 for(const f of walkMap(base.cells).access)
   assert(fixtures.some(b=>key(b)===key(f)&&b.id===f.id&&b.reachable),key(f))
 assert(fixtures.every(b=>b.reachable))
 assert.deepEqual(windowReview(final.cells),{issues:[],views:[]})
 const changes=[]
 for(const b of base.cells){
   const v=index.get(key(b))
   index.delete(key(b))
   if(b.id===v?.id&&JSON.stringify(b.state)===JSON.stringify(v.state))continue
   changes.push(b)
 }
 changes.push(...index.values())
 assert(changes.every(b=>[1,2,3,4,6,7,8].includes(b.y)), 'Unexpected structural edits')
 console.log(after,changes.length,'changes,',glass(final.cells).length,'panes,',fixtures.length,'reachable fixtures')
}
