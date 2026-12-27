import {test} from 'node:test'
import assert from 'node:assert/strict'
import {access,roomAccess} from '../studio/atelier/access.js'

const block=(x,y,z,id,state={})=>({x,y,z,id,state})
test('shared studio tests standing room through a door with two clear cells',()=>{
  const cells=[14,13,12].map(z=>({...block(0,-1,z,'stone'),natural:true}))
  cells.push(block(0,0,13,'spruce_door'),block(0,1,13,'spruce_door'),block(0,0,11,'smoker'))
  assert.equal(access(cells).stations[0].adjacent,true)
  cells.push(block(0,1,12,'stone'))
  assert.equal(access(cells).stations[0].adjacent,false)
})

test('studio measures the plot margin and nearby irrigation independently',()=>{
  const cells=[block(14,1,0,'spruce_leaves'),block(0,1,0,'water'),
    block(4,0,4,'farmland'),block(-5,0,0,'farmland'),block(0,2,1,'farmland')]
  const report=access(cells)
  assert.equal(report.outerRingCells,1)
  assert.equal(report.farmlandWithoutNearbyWater,2)
})

import {renderer} from '../studio/render.js'
test('room cutaway keeps the floor and far walls and hides the garden',()=>{
  const {cutaway}=renderer({getContext:()=>({})})
  const room=cutaway([-5,-9,5,-1,-1])
  assert.equal(room.visible(block(-5,-1,-1,'stone')),true)
  assert.equal(room.visible(block(-5,0,-5,'stone')),false)
  assert.equal(room.visible(block(0,0,-1,'stone')),false)
  assert.equal(room.visible(block(5,0,-9,'stone')),true)
  assert.equal(room.visible(block(1,0,5,'stone')),false)
  assert.equal(room.visible(block(0,-2,-3,'dirt')),false)
  assert.ok(room.zoom>1)
})

test('indoor routes cannot jump a counter or walk around the hall',()=>{
  const cells=[0,1,2,3,4].map(z=>block(0,-1,z,'stone'))
  cells.push(block(0,0,0,'spruce_door'),block(0,0,4,'spruce_door'),block(0,0,2,'green_carpet'))
  const room=[-1,0,1,4,-1]
  assert.equal(roomAccess(cells,room).connectedDoors,2)
  cells.push(block(0,0,2,'barrel'),block(1,0,1,'chest'))
  const report=roomAccess(cells,room)
  assert.equal(report.connectedDoors,1)
  assert.deepEqual(report.withoutStandingRoom,[['chest',1,1]])
})
