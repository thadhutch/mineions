import test from 'node:test'
import assert from 'node:assert/strict'
import {fitModel} from '../studio/atelier/model-fit.js'

test('study camera keeps the far tower and near plot corners in frame',()=>{
 const cells=[{x:-14,y:19,z:-14},{x:14,y:-3,z:14},{x:-14,y:-3,z:14},{x:14,y:0,z:-14}]
 for(const [clientWidth,clientHeight] of [[360,400],[960,720],[480,230]]){
   for(const a of [-.6,.46,2.75]){
     const p=.42
     const {focus:[cx,cy,cz],zoom}=fitModel(cells,a,p,{clientWidth,clientHeight})
     const k=Math.min(clientWidth/37,clientHeight/27)*zoom
     assert(k>0)
     for(const b of cells)for(let i=0;i<8;i++){
       const x=b.x+(i&1)-cx,y=b.y+((i>>1)&1)-cy,z=b.z+(i>>2)-cz
       const dx=x*Math.cos(a)-z*Math.sin(a)
       const dy=(x*Math.sin(a)+z*Math.cos(a))*Math.sin(p)-y*Math.cos(p)
       assert(Math.abs(k*dx)<clientWidth/2)
       assert(Math.abs(k*dy)<clientHeight/2)
     }
   }
 }
})
