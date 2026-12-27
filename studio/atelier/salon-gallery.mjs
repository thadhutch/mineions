// Render all six concepts and the latest floor plans of the two finalists.
import {readFileSync,writeFileSync,existsSync,mkdirSync} from 'node:fs'
import {join} from 'node:path'
import {PNG} from 'pngjs'
import {fitModel} from './model-fit.js'
import {walkMap} from './walk.js'
import {renderer} from '../render.js'
import assert from 'node:assert/strict'
const root=process.argv[2],preview=process.argv.includes('--sketches')
const read=p=>readFileSync(p,'utf8')
const here=s=>new URL(s,import.meta.url)
const output=here('../../examples/woodland-salon/')
mkdirSync(output,{recursive:true})
const {order,authors,scores,ballots}=JSON.parse(read(join(root,'results.json')))
assert.equal(new Set(order).size,6)
function pack(cells){
 const groups=new Map()
 for(const {x,y,z,id,state,natural=false} of cells){
   const key=JSON.stringify([id,state,natural])
   if(!groups.has(key))groups.set(key,[id,state,natural,[]])
   groups.get(key)[3].push(x,y,z)
 }
 return [...groups.values()]
}
function render(cells,angle,name){
 let img
 const ctx={createImageData:(width,height)=>({width,height,data:new Uint8ClampedArray(width*height*4)}),putImageData:i=>img=i}
 globalThis.window={devicePixelRatio:2}
 const canvas={clientWidth:870,clientHeight:650,getContext:()=>ctx},scene=renderer(canvas)
 const fit=fitModel(cells,angle,.4,canvas)
 scene.load(cells);scene.draw(angle,.4,fit.zoom,false,false,fit.focus)
 for(let j=0;j<img.data.length;j+=4)if(!img.data[j+3])img.data.set([230,236,220,255],j)
 writeFileSync(new URL(name+'.png',output),PNG.sync.write({...img,data:Buffer.from(img.data)}))
}
const models=order.map((i,rank)=>{
 const dir=join(root,String(i)),json=s=>JSON.parse(read(join(dir,s+'.json')))
 const draft=json('draft.plot')
 const final=rank<2&&existsSync(join(dir,'finished.json'))?json('finished'):null
 if(!preview&&rank<2)assert(final,'Missing finalist '+i)
 const stage=final?'round-'+final.round:'draft'
 const model=json(stage+'.plot'),report=json(stage+'.report')
 const {cells,meta}=model
 const {access}=walkMap(cells)
 if(final)assert(!report.issues.length&&access.every(a=>a.reachable))
 const id=meta.name.toLowerCase().replace(/[^a-z0-9]+/g,'-').replace(/-$/,'')
 const annotations={author:authors[i],interiors:final?.designer,stage:final?'furnished':'sketch',score:scores[i],issues:report.issues,access}
 if(!preview){
   render(cells,meta.angle,id)
   writeFileSync(new URL(id+'.json',output),JSON.stringify({...model,annotations}))
 }
 console.log(meta.name,scores[i],report.count,annotations.stage,access.length,report.issues.length)
 return {...annotations,name:meta.name,angle:meta.angle,bounds:meta.bounds??[-9,-6,8,6],rows:pack(cells),
   draft:final?pack(draft.cells):null,count:report.count,changes:ballots.map(b=>b[i].change),
   details:final?meta.revision:null,idea:meta.idea}
})
const engine=['../render.js','model-fit.js','walk.js','eye.js'].map(p=>read(here(p)).replace(/^export /gm,'')).join('\n')
const html=read(here('salon-gallery.html')).replace('/* engine */',()=>engine).replace('/* models */',()=>JSON.stringify(models).replaceAll('<','\\u003c'))
writeFileSync(preview?'/tmp/salon-sketches.html':new URL('index.html',output),html)
