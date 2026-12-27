import {test} from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {walkMap} from '../studio/atelier/walk.js'
import {runInNewContext} from 'node:vm'
const cell=(x,y,z,id)=>({x,y,z,id,state:{}})
test('walk model checks head clearance, small steps and ladder exits',()=>{
 const cells=[cell(0,-1,14,'grass_block'),cell(0,0,13,'oak_stairs'),cell(0,1,13,'ladder'),
   cell(0,2,13,'ladder'),cell(0,2,12,'oak_planks'),cell(0,3,11,'chest')]
 const walk=walkMap(cells)
 assert.deepEqual(walk.step([0,0,14],0,-1),[0,1,13])
 assert.equal(walk.access[0].reachable,true)
 assert.equal(walkMap([...cells,cell(0,2,14,'stone')]).access[0].reachable,false)
 assert.equal(walk.climb([0,0,14],1),null)
})

test('player-height camera sees the near face in front of a distant one',()=>{
 const read=f=>readFileSync(new URL('../studio/'+f,import.meta.url),'utf8')
 const code=read('render.js').replace(/^export /gm,'')+read('atelier/eye.js')
 const {eyeView,eyeScene}=runInNewContext(code+';({eyeView,eyeScene})')
 let pixels
 const ctx={createImageData(w,h){return {data:new Uint8ClampedArray(w*h*4)}},putImageData(img){pixels=img.data}}
 const canvas={clientWidth:80,clientHeight:60,getContext:()=>ctx}
 const blocks=[cell(0,1,-3,'stone'),cell(0,1,-1,'red_wool')]
 eyeView(canvas,eyeScene(blocks),[0,0,0],0,0,false,false)
 const k=(45*120+60)*4
 assert.ok(pixels[k]>pixels[k+1]*1.5)
 assert.equal(pixels[k+3],255)
})

test('published jury comparison preserves three proposals and a reachable revision',()=>{
 const html=readFileSync(new URL('../examples/woodland-studio.html',import.meta.url),'utf8')
 const {designs,jury}=JSON.parse(html.match(/const \{designs,jury\}=(.*)\n/)[1])
 assert.equal(designs.length,4)
 assert.equal(designs[jury.winner].meta.name,designs[3].meta.name)
 assert.equal(jury.totals[jury.winner],Math.max(...jury.totals))
 assert.notDeepEqual(designs[3].rows,designs[jury.winner].rows)
 assert.deepEqual(designs[3].issues,[])
 const cells=designs[3].rows.flatMap(([id,state,natural,coords])=>{
   const blocks=[]
   for(let n=0;n<coords.length;n+=3)blocks.push({id,state,natural,x:coords[n],y:coords[n+1],z:coords[n+2]})
   return blocks
 })
 const {levels,access}=walkMap(cells)
 assert.ok(levels.every(n=>n>0))
 assert.equal(access.filter(t=>t.id.endsWith('_bed')).length,2)
 assert.ok(access.every(t=>t.reachable))
 assert.doesNotMatch(html,/new Function\(|eval\(|https?:\/\//)
})
