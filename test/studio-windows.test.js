import test from 'node:test'
import assert from 'node:assert/strict'
import {geometry,paneConnects} from '../studio/render.js'
import {windowReview} from '../studio/atelier/windows.js'
const cell=(x,z,id='glass_pane',y=2,state={})=>({x,y,z,id,state})
const frame=[cell(-1,0,'stone'),cell(1,0,'oak_log')]
const glass=cell(0,0)
const shapes=cells=>geometry(cells).boxes.filter(b=>b[7]===128)
test('pane arms meet the actual neighbours, including corners and crosses',()=>{
 const center=shapes([glass])
 assert.equal(center.length,1)
 assert.deepEqual(center[0].slice(3,6),[.125,1,.125])
 const corner=shapes([glass,cell(1,0),cell(0,-1)])
 assert.equal(corner.length,3)
 assert.ok(corner.some(([x,,,w])=>x+w===1))
 assert.ok(corner.some(([,,z])=>z===0))
 assert.equal(shapes([glass,...frame,cell(0,1),cell(0,-1)]).length,5)
 assert.equal(shapes([glass,cell(1,0,'oak_door'),cell(0,-1,'lantern')]).length,1)
})
test('stairs attach only at a full face, thin trim does not extend glazing',()=>{
 const stair=cell(1,0,'oak_stairs',2,{facing:'west'})
 assert.ok(paneConnects(stair,1,0))
 assert.ok(!paneConnects(stair,-1,0))
 assert.ok(!paneConnects(cell(0,1,'oak_trapdoor'),0,1))
})
test('framed glass is clear, blocked views are distinct from missing panes',()=>{
 assert.deepEqual(windowReview([glass,...frame]),{issues:[],views:[]})
 for(const id of ['cobblestone','loom','chest']){
   const r=windowReview([glass,...frame,cell(0,1,id)])
   assert.equal(r.issues.length,0)
   assert.ok(r.views.some(v=>v[4].includes(id)))
 }
})
test('offset glazing and gaps report their locations',()=>{
 const warnings=cells=>windowReview(cells).issues.map(i=>i[4]).join(' ')
 assert.match(warnings([...frame,cell(0,1)]),/offset.*0,2,0/)
 assert.match(warnings([glass,cell(2,0)]),/gap.*1,2,0/)
 assert.match(warnings([glass,cell(0,0,'glass_pane',4)]),/vertical gap.*0,3,0/)
})

test('woodland finalists retain glazing, seal the tower and workshop, and pass review',async()=>{
 const {readFileSync}=await import('node:fs')
 const {walkMap}=await import('../studio/atelier/walk.js')
 const read=f=>JSON.parse(readFileSync(new URL('../examples/'+f+'.json',import.meta.url),'utf8')).cells
 for(const [agent,house] of [['alder','lanternwatch-croft'],['willow','the-hearthwatch-inn']]){
   const original=read('woodland-salon/'+house),fixed=read('window-trial/'+agent)
   assert.ok(windowReview(original).issues.length>0)
   assert.ok(windowReview(original).views.length>0)
   assert.deepEqual(windowReview(fixed),{issues:[],views:[]})
   const fixtures=cells=>walkMap(cells).access.map(b=>[b.id,b.reachable]).sort()
   assert.deepEqual(fixtures(fixed),fixtures(original))
   const panes=cells=>cells.filter(b=>b.id==='glass_pane')
   assert.ok(panes(fixed).length>=.9*panes(original).length)
   if(agent==='alder'){
     const glass=new Set(panes(fixed).map(b=>[b.x,b.y,b.z].join()))
     for(const y of [2,3])assert.ok(glass.has([-6,y,4].join()))
     for(const y of [7,8]){
       for(const x of [-7,-6,-5])assert.ok(glass.has([x,y,4].join()))
       assert.ok(glass.has([-8,y,2].join()))
     }
     for(const z of [-2,-1])assert.ok(glass.has([8,2,z].join()))
   }
 }
})
