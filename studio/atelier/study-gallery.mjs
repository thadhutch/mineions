// Publish the approved team plots and the earlier, verified Survival saves.
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs'
import {join} from 'node:path'
import assert from 'node:assert/strict'
import {PNG} from 'pngjs'
import {renderer} from '../render.js'
import {fitModel} from './model-fit.js'
import {walkMap} from './walk.js'
const file=path=>new URL(path,import.meta.url)
const output=file('../../examples/biome-studies/')
mkdirSync(output,{recursive:true})
const read=p=>readFileSync(p,'utf8')
const woodland=JSON.parse(read(file('../../examples/woodland-studio.html')).match(/const \{designs,jury\}=(.*)\n/)[1]).designs
const starter=JSON.parse(read(file('../../examples/companion-homes.html')).match(/const artists=(.*)\n/)[1])[0].review
const references={taiga:woodland[3],desert:starter,cherry_grove:woodland[2]}
function coverage(rows){
 const columns=new Set()
 for(const [id,,natural,xyz] of rows){
   if(natural||!/_stairs$|_slab$/.test(id))continue
   for(let i=0;i<xyz.length;i+=3)if(xyz[i+1]>=4)columns.add(xyz[i]+','+xyz[i+2])
 }
 return Math.round(columns.size/841*100)
}
// A specific work-in-progress round can be displayed alongside approved
// designs, without changing its decision or importing it into a world.
const projects=process.argv.slice(2).map(arg=>{
 const [folder,round]=arg.split('@')
 const draft=round!==undefined
 if(draft)assert(/^round-[0-9]+$/.test(round))
 const load=name=>JSON.parse(read(join(folder,name+'.json')))
 const biome=read(join(folder,'biome.txt')).trim()
 assert(['taiga','desert','cherry_grove'].includes(biome))
 const stage=draft?round:'review'
 const review=load(stage+'.plot'),report=load(stage+'.report')
 const team=draft?{lead:load('original').agent,partner:load('partner').agent}:load('team')
 const {meta,cells}=review
 const {access}=walkMap(cells)
 assert((draft||team.decision.approve)&&report.issues.length===0&&access.every(f=>f.reachable))
 const prev=read(file('../../examples/biome-survival/'+biome+'.html'))
 const old=JSON.parse(prev.match(/const \{designs,jury\}=(.*)\n/)[1]).designs[1]
 const prior={name:old.meta.name.split(' (')[0],angle:old.meta.angle,rows:old.rows,count:old.count}
 const groups=new Map()
 for(const {id,state,natural=false,x,y,z} of cells){
   const key=JSON.stringify([id,state,natural])
   if(!groups.has(key))groups.set(key,[id,state,natural,[]])
   groups.get(key)[3].push(x,y,z)
 }
 const rows=[...groups.values()]
 const spec={taiga:['#dce6dd','Spruce · birch · stone'],desert:['#f2e4cc','Sandstone · acacia · terracotta'],cherry_grove:['#efe3e1','Cherry · spruce · stone']}[biome]
 const [bg,materials]=spec
 const reference='data:image/png;base64,'+readFileSync(join(folder,'reference.png')).toString('base64')
 const model={biome,draft,reference,coverage:[coverage(references[biome].rows),coverage(rows)],bg,materials,name:meta.name,angle:meta.angle,count:report.count,rows,lead:team.lead,partner:team.partner,prior}
 let image
 const ctx={createImageData:(width,height)=>({width,height,data:new Uint8ClampedArray(width*height*4)}),putImageData:img=>image=img}
 globalThis.window={devicePixelRatio:2}
 const canvas={clientWidth:960,clientHeight:720,getContext:()=>ctx}
 const scene=renderer(canvas)
 scene.load(cells)
 const {zoom,focus}=fitModel(cells,meta.angle,.42,canvas)
 scene.draw(meta.angle,.42,zoom,false,false,focus)
 const tint=parseInt(bg.slice(1),16)
 for(let j=0;j<image.data.length;j+=4)if(!image.data[j+3])image.data.set([tint>>16,(tint>>8)&255,tint&255,255],j)
 writeFileSync(new URL(biome+'.png',output),PNG.sync.write({...image,data:Buffer.from(image.data)}))
 writeFileSync(new URL(biome+'.json',output),JSON.stringify(review))
 return model
})
assert.equal(new Set(projects.map(p=>p.biome)).size,3)
const page=read(file('study-gallery.html'))
 .replace('/* engine */',()=>(read(file('../render.js'))+read(file('model-fit.js'))+read(file('eye.js'))).replace(/^export /gm,''))
 .replace('/* projects */',()=>JSON.stringify(projects).replaceAll('<','\\u003c'))
writeFileSync(new URL('index.html',output),page)
const tea=JSON.parse(read(new URL('cherry_grove.json',output)))
const facade=read(file('tea-facades.html')).replace('/* engine */',()=>read(file('../render.js')).replace(/^export /gm,''))
 .replace('/* cells */',()=>JSON.stringify(tea.cells).replaceAll('<','\\u003c'))
writeFileSync(new URL('facades.html',output),facade)
