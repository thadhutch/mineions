import {readFileSync,writeFileSync,mkdirSync} from 'node:fs'
import {PNG} from 'pngjs'
import {palette} from './palette.js'
import {renderer} from '../render.js'
import assert from 'node:assert/strict'
const read=name=>readFileSync(new URL('../../examples/'+name+'.html',import.meta.url),'utf8')
const woodland=JSON.parse(read('woodland-studio').match(/const \{designs,jury\}=(.*)\n/)[1]).designs
const houses=name=>JSON.parse(read(name).match(/const artists=(.*)\n/)[1]).map(a=>a.review)
const models=[woodland[3],woodland[2],...houses('companion-homes'),...houses('rootlight-renovated'),woodland[1]]
const looks=JSON.parse(readFileSync(new URL('./biome-looks.json',import.meta.url),'utf8'))
const dir=new URL('../../examples/biome-views/',import.meta.url)
mkdirSync(dir,{recursive:true})
const display=id=>id.replaceAll('_',' ').replace(/\b\w/g,l=>l.toUpperCase())
const cards=[]
for(const [i,[biome,other,roof,wall,frame,hex]] of looks.entries()){
 const {roles}=palette({biome,nearby:[{biome:other,distance:96}]})
 for(const [role,id] of [['roof',roof+'_stairs'],['walls',wall],['trim',frame]])
   assert(roles[role].some(m=>m.id===id),role+' '+id)
 const sw=hex.split(' '),[r,w,f,s,leaf,grass,bg]=sw.map(x=>parseInt(x,16))
 const colors={roof:r,wall:w,frame:f,masonry:s,foliage:leaf,turf:grass}
 const model=models[i],cells=[]
 for(const [id,state,natural,xyz] of model.rows)for(let j=0;j<xyz.length;j+=3){
   const [x,y,z]=xyz.slice(j,j+3)
   let crew
   if(/leaves/.test(id))crew='foliage'
   else if(id==='grass_block')crew='turf'
   else if(/deepslate|copper/.test(id)||y>=4&&/stairs|slab/.test(id))crew='roof'
   else if(/log|wood|fence|door|stairs|slab/.test(id))crew='frame'
   else if(/terracotta|planks|calcite/.test(id))crew='wall'
   else if(/stone|bricks/.test(id))crew='masonry'
   cells.push({x,y,z,id,state,natural,crew})
 }
 let output
 const ctx={createImageData:(width,height)=>({width,height,data:new Uint8ClampedArray(width*height*4)}),putImageData:img=>output=img}
 globalThis.window={devicePixelRatio:2}
 const view=renderer({clientWidth:650,clientHeight:474,getContext:()=>ctx},colors)
 view.load(cells)
 view.draw(model.meta.angle,.39,.88)
 for(let j=0;j<output.data.length;j+=4)if(!output.data[j+3])output.data.set([bg>>16,(bg>>8)&255,bg&255,255],j)
 const png=PNG.sync.write({...output,data:Buffer.from(output.data)})
 writeFileSync(new URL(biome+'.png',dir),png)
 cards.push({name:model.meta.name,biome:display(biome),near:display(other),sw:sw.slice(0,3),labels:[display(roof)+' roof',display(wall),display(frame)],src:'data:image/png;base64,'+png.toString('base64')})
}
writeFileSync(new URL('index.html',dir),readFileSync(new URL('./biome-views.html',import.meta.url),'utf8').replace('/*CARDS*/',()=>JSON.stringify(cards)))
