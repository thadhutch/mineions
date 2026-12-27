import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {inspectLodge} from '../lab/homes/inspection.mjs'

const gallery=readFileSync(new URL('../examples/woodland-studio.html',import.meta.url),'utf8')
const {rows}=JSON.parse(gallery.match(/const \{designs,jury\}=(.*)\n/)[1]).designs[3]
const cells=[]
for(const [id,state,natural,xyz] of rows)
  for(let i=0;i<xyz.length;i+=3)cells.push({id,state,natural,x:xyz[i],y:xyz[i+1],z:xyz[i+2]})
const plan=cells.filter(b=>!b.natural)
const inspect=changes=>inspectLodge({plan,cells,missing:[],temporary:[],blocked:[],extras:[],...changes})

test('lodge inspection requires matching blocks, clear excavation and no leftover supports or extras',()=>{
  assert.equal(inspect({}).complete,true)
  for(const field of ['blocked','missing','extras','temporary'])
    assert.equal(inspect({[field]:[[1,180,1]]}).complete,false)
})
test('a missing station stays in the access denominator',()=>{
  const chest=plan.find(b=>b.id==='chest')
  const result=inspect({cells:cells.filter(b=>b!==chest)})
  assert.equal(result.complete,false)
  assert.equal(result.access.length,14)
  assert.equal(result.access.filter(a=>a.reachable).length,13)
})
test('a stairwell support cuts off six fixtures and removal restores access in the model',()=>{
  const dirt=Array.from({length:6},(_,i)=>({id:'dirt',state:{},x:1,y:i+3,z:-4}))
  const result=inspect({cells:cells.concat(dirt),temporary:dirt.map(b=>[b.x,b.y+180,b.z])})
  assert.equal(result.complete,false)
  assert.equal(result.levels[2],0)
  assert.equal(result.restored.length,6)
})

import {survivalPlan} from '../studio/atelier/survival-plan.js'
test('the studio identifies the one covered path without reading a scan or modifying the source',()=>{
  const proposed=survivalPlan(plan)
  assert.deepEqual(proposed.changes,[{x:2,y:-1,z:7,from:'dirt_path',to:'dirt',above:'spruce_stairs'}])
  assert.equal(proposed.plan.length,2019)
  assert.equal(plan.filter((b,i)=>b.id!==proposed.plan[i].id).length,1)
  assert.deepEqual(survivalPlan(proposed.plan).changes,[])
})
test('single-floor biome homes need accessible furniture and a clear ground floor',()=>{
  const house=[{x:0,y:0,z:1,id:'oak_planks',state:{}},{x:0,y:1,z:1,id:'chest',state:{}}]
  const path=Array.from({length:13},(_,i)=>({x:0,y:-1,z:i+2,id:'sand',state:{}}))
  const next={x:0,y:0,z:2,id:'oak_planks',state:{}}
  const site={plan:house,cells:[...house,...path,next],singleFloor:true}
  assert.equal(inspect(site).complete,true)
  assert.equal(inspect({...site,singleFloor:false}).complete,false)
  assert.equal(inspect({...site,cells:[...house,...path]}).complete,false)
})
